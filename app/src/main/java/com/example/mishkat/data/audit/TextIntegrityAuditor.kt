package com.example.mishkat.data.audit

import com.example.mishkat.data.model.CatalogItem
import com.example.mishkat.data.search.ArabicNormalizer
import kotlin.math.min

/**
 * Pure, read-only text integrity and 3-level duplicate detection engine for all hadith records.
 * Performs all 15 required integrity checks without ever modifying source records.
 */
object TextIntegrityAuditor {

    private val htmlTagRegex = Regex("""<[a-zA-Z/][^>]*>""")
    private val controlCharRegex = Regex("""[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]""")
    private val bidiOrZeroWidthRegex = Regex("""[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF]""")
    private val tashkeelChars = setOf(
        '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652',
        '\u0653', '\u0654', '\u0655', '\u0656', '\u0657', '\u0658', '\u0659', '\u065A',
        '\u065B', '\u065C', '\u065D', '\u065E', '\u065F', '\u0670'
    )
    private val stackedDuplicateTashkeelRegex = Regex("""([\u064B-\u0650\u0652])\1""")
    private val repeatedWord3xRegex = Regex("""(?<![\u0621-\u064A])([\u0621-\u064A]{3,})\s+\1\s+\1(?![\u0621-\u064A])""")
    private val ocrNoiseRegex = Regex("""(?:[\u0621-\u064A][|~\\^`]{1,2}[\u0621-\u064A]|_{3,}|\*{3,}|[؟]{3,}|[.]{5,})""")
    private val footnoteMarkerRegex = Regex("""(?:\[\d{1,3}\]|\(\s*حاشية|\(\s*تعليق|قال المحقق|انتهى كلام|انظر\s*:)""")
    private val takhrijInTextRegex = Regex("""(?:رواه\s+(?:البخاري|مسلم|الترمذي|أبو داود|النسائي|ابن ماجه|أحمد|مالك|الدارمي)|أخرجه\s+(?:البخاري|مسلم))""")
    private val truncatedStartRegex = Regex("""^(?:،|؛|\.|»|\)|\])""")
    // Tighter dangling-end check: genuine incomplete transmission cue or dangling connector at end
    private val truncatedEndRegex = Regex("""(?:قال\s*:|حدثنا\s*:|أخبرنا\s*:|عن\s*$|إلى\s*$|من\s+غير\s*$|و\s+$)""")
    private val garbledLatinInArabicRegex = Regex("""[A-Za-z]{4,}""")

    data class TextAuditOutcome(
        val summary: TextIntegritySummary,
        val issues: List<AuditIssueRecord>,
        val drilldowns: Map<String, List<String>>,
        val duplicateClusters: List<DuplicateCluster>,
        val uniqueExactTexts: Int,
        val uniqueNormalizedTexts: Int,
        val uniqueNormalizedMatns: Int
    )

    fun auditTextsAndDuplicates(
        items: List<CatalogItem>,
        sourceMismatchUids: Set<String> = emptySet(),
        maxIssuesPerCategory: Int = 250,
        maxDuplicateClusters: Int = 180
    ): TextAuditOutcome {
        var emptyCount = 0
        var whitespaceCount = 0
        var shortCount = 0
        var garbledCount = 0
        var unicodeCount = 0
        var ocrCount = 0
        var tashkeelCount = 0
        var punctCount = 0
        var repeatCount = 0
        var truncStartCount = 0
        var truncEndCount = 0
        var takhrijOverlapCount = 0
        var footnoteOverlapCount = 0
        var chapterOverlapCount = 0
        val sourceMismatchCount = sourceMismatchUids.size

        val drilldowns = LinkedHashMap<String, MutableList<String>>()
        val issues = ArrayList<AuditIssueRecord>(512)
        val issuesPerCat = HashMap<String, Int>()

        fun record(
            catKey: String,
            catLabel: String,
            severity: AuditSeverity,
            item: CatalogItem,
            summary: String,
            detail: String = "",
            confidence: IssueConfidenceLevel = when (severity) {
                AuditSeverity.CRITICAL -> IssueConfidenceLevel.CONFIRMED_ERROR
                AuditSeverity.HIGH -> IssueConfidenceLevel.STRONG_SUSPICION
                AuditSeverity.MEDIUM -> IssueConfidenceLevel.MEDIUM_SUSPICION
                AuditSeverity.LOW -> IssueConfidenceLevel.FORMATTING_NOTE
                AuditSeverity.SCHOLARLY_REVIEW -> IssueConfidenceLevel.HUMAN_REVIEW
            }
        ) {
            drilldowns.getOrPut(catKey) { ArrayList() }.add(item.safeUid)
            val seen = issuesPerCat[catKey] ?: 0
            if (seen < maxIssuesPerCategory) {
                issuesPerCat[catKey] = seen + 1
                issues.add(
                    AuditIssueRecord(
                        issueId = "txt:$catKey:${item.safeUid}",
                        section = AuditSection.TEXTS,
                        severity = severity,
                        categoryKey = catKey,
                        categoryLabelAr = catLabel,
                        hadithUid = item.safeUid,
                        collectionId = item.cid,
                        bookName = item.bname,
                        summaryAr = summary,
                        detailAr = detail,
                        confidenceLevel = confidence,
                        evidenceAr = detail.ifBlank { summary }
                    )
                )
            }
        }

        val exactTextMap = HashMap<String, MutableList<CatalogItem>>(items.size)
        val normTextMap = HashMap<String, MutableList<CatalogItem>>(items.size)
        val normMatnMap = HashMap<String, MutableList<CatalogItem>>(items.size)

        for (item in items) {
            val raw = item.txt
            val trimmed = raw.trim()
            val normTxt = ArabicNormalizer.normalize(raw)
            val rawMatn = item.matn.ifBlank { raw }
            val normMatn = ArabicNormalizer.normalize(rawMatn)

            if (raw.isEmpty()) {
                emptyCount++
                record("txt_empty", "نص فارغ", AuditSeverity.CRITICAL, item, "السجل لا يحتوي على أي نص للحديث.")
                continue
            }
            if (trimmed.isEmpty()) {
                whitespaceCount++
                record("txt_whitespace", "نص يحتوي مسافات فقط", AuditSeverity.CRITICAL, item, "السجل يحتوي على فراغات بيضاء فقط.")
                continue
            }

            // Duplicate grouping maps (strictly read-only)
            exactTextMap.getOrPut(trimmed) { ArrayList(1) }.add(item)
            if (normTxt.isNotBlank()) {
                normTextMap.getOrPut(normTxt) { ArrayList(1) }.add(item)
            }
            if (normMatn.length >= 16) {
                normMatnMap.getOrPut(normMatn) { ArrayList(1) }.add(item)
            }

            // 3. Truncated / short
            if (trimmed.length < 20) {
                shortCount++
                record(
                    "txt_short",
                    "نص ناقص أو شديد القصر",
                    AuditSeverity.HIGH,
                    item,
                    "طول النص أقل من 20 حرفاً (${trimmed.length} حرفاً).",
                    trimmed.take(80)
                )
            }

            // 4. Garbled Arabic / replacement character
            if ('\uFFFD' in raw || htmlTagRegex.containsMatchIn(raw) || garbledLatinInArabicRegex.containsMatchIn(raw)) {
                garbledCount++
                record(
                    "txt_garbled",
                    "أحرف مشوهة أو وسوم غير عربية",
                    AuditSeverity.HIGH,
                    item,
                    "يحتوي النص على محرف استبدال أو وسوم HTML أو مقاطع لاتينية غير معتادة.",
                    trimmed.take(120)
                )
            }

            // 5. Unicode / control / bidi
            if (controlCharRegex.containsMatchIn(raw) || bidiOrZeroWidthRegex.containsMatchIn(raw)) {
                unicodeCount++
                record(
                    "txt_unicode",
                    "مشكلات Unicode أو محارف تحكم مخفية",
                    AuditSeverity.LOW,
                    item,
                    "النص يتضمن محارف تحكم أو اتجاه خفية قد تؤثر على البحث أو المطابقة."
                )
            }

            // 6. OCR noise
            if (ocrNoiseRegex.containsMatchIn(raw)) {
                ocrCount++
                record(
                    "txt_ocr",
                    "أخطاء OCR محتملة",
                    AuditSeverity.MEDIUM,
                    item,
                    "تم رصد أنماط رموز غير طبيعية تشير إلى احتمال خطأ مسح ضوئي (OCR).",
                    trimmed.take(120)
                )
            }

            // 7. Tashkeel anomalies (leading diacritic or stacked duplicate vowel marks)
            val startsWithDiacritic = trimmed.first() in tashkeelChars
            if (startsWithDiacritic || stackedDuplicateTashkeelRegex.containsMatchIn(raw)) {
                tashkeelCount++
                record(
                    "txt_tashkeel",
                    "اضطراب في التشكيل",
                    AuditSeverity.LOW,
                    item,
                    if (startsWithDiacritic) "يبدأ النص بحركة تشكيل منفصلة دون حرف." else "وجود حركتي تشكيل متتاليتين متماثلتين على الحرف نفسه."
                )
            }

            // 8. Abnormal punctuation (unbalanced quotes/parens)
            val quoteCount = raw.count { it == '"' }
            val guillemetDelta = raw.count { it == '«' } - raw.count { it == '»' }
            val parenDelta = raw.count { it == '(' } - raw.count { it == ')' }
            if (quoteCount % 2 != 0 || guillemetDelta != 0 || parenDelta != 0) {
                punctCount++
                record(
                    "txt_punctuation",
                    "علامات ترقيم غير متوازنة",
                    AuditSeverity.LOW,
                    item,
                    "عدم توازن علامات الاقتباس أو الأقواس في النص (\"=$quoteCount, «»=$guillemetDelta, ()=$parenDelta)."
                )
            }

            // 9. Repeated words 3x consecutively
            if (repeatedWord3xRegex.containsMatchIn(normTxt)) {
                repeatCount++
                record(
                    "txt_repeated_words",
                    "تكرار غير طبيعي للكلمات",
                    AuditSeverity.MEDIUM,
                    item,
                    "تم رصد كلمة متكررة ثلاث مرات متتالية أو أكثر في النص.",
                    trimmed.take(120)
                )
            }

            // 10. Truncated start
            if (truncatedStartRegex.containsMatchIn(trimmed)) {
                truncStartCount++
                record(
                    "txt_trunc_start",
                    "بداية حديث قد تكون مبتورة",
                    AuditSeverity.MEDIUM,
                    item,
                    "يبدأ النص بعلامة ترقيم أو إغلاق قوس يوحي ببتر في بدايته.",
                    trimmed.take(90)
                )
            }

            // 11. Truncated end
            if (truncatedEndRegex.containsMatchIn(trimmed)) {
                truncEndCount++
                record(
                    "txt_trunc_end",
                    "نهاية حديث قد تكون مبتورة",
                    AuditSeverity.MEDIUM,
                    item,
                    "ينتهي النص بحرف جر أو رابط إسناد يوحي بانقطاع في نهايته.",
                    trimmed.takeLast(90)
                )
            }

            // 12. Takhrij overlap inside matn
            val closeTrim = item.close.trim()
            val hasCloseInMatn = closeTrim.length >= 6 && item.matn.isNotBlank() && item.matn.contains(closeTrim)
            if (hasCloseInMatn || (item.matn.isNotBlank() && takhrijInTextRegex.containsMatchIn(item.matn))) {
                takhrijOverlapCount++
                record(
                    "txt_takhrij_overlap",
                    "تداخل التخريج مع المتن",
                    AuditSeverity.MEDIUM,
                    item,
                    "يحتوي المتن على عبارة تخريج أو نص مطابق لحقل التخريج/الذيل.",
                    item.matn.take(120)
                )
            }

            // 13. Scholar/footnote overlap
            if (footnoteMarkerRegex.containsMatchIn(raw)) {
                footnoteOverlapCount++
                record(
                    "txt_footnote_overlap",
                    "تداخل حاشية أو تعليق محقق",
                    AuditSeverity.MEDIUM,
                    item,
                    "تم رصد علامة حاشية أو عبارة تعليق محقّق داخل نص الحديث.",
                    trimmed.take(120)
                )
            }

            // 14. Chapter title / book name overlap
            val normBook = ArabicNormalizer.normalize(item.bname)
            val isChapterLike = item.isnad.isBlank() && normTxt.startsWith("باب ") && raw.length < 100
            if (isChapterLike || (normBook.length >= 10 && normTxt.startsWith(normBook))) {
                chapterOverlapCount++
                record(
                    "txt_chapter_overlap",
                    "تداخل عنوان الباب أو الكتاب مع النص",
                    AuditSeverity.MEDIUM,
                    item,
                    "يبدو النص مطابقاً لعنوان باب أو يبدأ بعنوان الكتاب نفسه.",
                    trimmed.take(100)
                )
            }

            // 15. Source mismatch recorded from index/page vs catalog comparison
            if (item.safeUid in sourceMismatchUids) {
                record(
                    "txt_source_mismatch",
                    "اختلاف النص عن ملف المصدر المحلي",
                    AuditSeverity.HIGH,
                    item,
                    "يختلف نص الحديث في الفهرس (catalog) عن النسخة المخزنة في ملف الصفحة داخل assets/data/collections."
                )
            }
        }

        // Build rich multi-level duplicate clusters (never auto-deleting any record)
        val clusters = ArrayList<DuplicateCluster>()

        // Level A: Exact text match (distinguishing import suspects vs cross-collection duplicates)
        exactTextMap.entries
            .asSequence()
            .filter { it.value.size > 1 }
            .sortedByDescending { it.value.size }
            .take(maxDuplicateClusters / 3)
            .forEachIndexed { idx, (key, list) ->
                val refs = list.map { it.toDupRef() }
                val distinctCols = refs.map { it.collectionId }.toSet().size
                val sameNumInSameCol = refs.groupBy { "${it.collectionId}:${it.hadithNumber}" }.any { it.value.size > 1 }
                val level = when {
                    sameNumInSameCol -> DuplicateLevel.IMPORT_SUSPECT_DUPLICATE
                    distinctCols > 1 -> DuplicateLevel.CROSS_COLLECTION_DUPLICATE
                    else -> DuplicateLevel.EXACT_TEXT
                }
                clusters.add(
                    DuplicateCluster(
                        clusterId = "dup_exact_$idx",
                        level = level,
                        signatureKey = key.take(80),
                        records = refs,
                        similarityPercent = 100
                    )
                )
            }

        // Level B: Normalized text match (excluding exact duplicates already captured identically)
        normTextMap.entries
            .asSequence()
            .filter { (_, list) ->
                list.size > 1 && list.map { it.txt.trim() }.toSet().size > 1
            }
            .sortedByDescending { it.value.size }
            .take(maxDuplicateClusters / 3)
            .forEachIndexed { idx, (key, list) ->
                val refs = list.map { it.toDupRef() }
                val (diffA, diffB) = computeTokenDiff(refs[0].text, refs[1].text)
                clusters.add(
                    DuplicateCluster(
                        clusterId = "dup_norm_$idx",
                        level = DuplicateLevel.NORMALIZED_TEXT,
                        signatureKey = key.take(80),
                        records = refs,
                        diffTokensA = diffA,
                        diffTokensB = diffB,
                        similarityPercent = 98
                    )
                )
            }

        // Level C: Identical normalized matn across distinct isnads / narrations
        normMatnMap.entries
            .asSequence()
            .filter { (_, list) ->
                list.size > 1 && list.map { ArabicNormalizer.normalize(it.txt) }.toSet().size > 1
            }
            .sortedByDescending { it.value.size }
            .take(maxDuplicateClusters / 3)
            .forEachIndexed { idx, (key, list) ->
                val refs = list.map { it.toDupRef() }
                val (diffA, diffB) = computeTokenDiff(refs[0].text, refs[1].text)
                val distinctIsnads = list.map { ArabicNormalizer.normalize(it.isnad) }.filter { it.isNotBlank() }.toSet().size
                val level = if (distinctIsnads >= 2) {
                    DuplicateLevel.IDENTICAL_MATN_DIFF_ISNAD
                } else {
                    DuplicateLevel.SIMILAR_MATN
                }
                clusters.add(
                    DuplicateCluster(
                        clusterId = "dup_matn_$idx",
                        level = level,
                        signatureKey = key.take(80),
                        records = refs,
                        diffTokensA = diffA,
                        diffTokensB = diffB,
                        similarityPercent = computeJaccardPercent(refs[0].text, refs[1].text)
                    )
                )
            }

        val summary = TextIntegritySummary(
            emptyTextCount = emptyCount,
            whitespaceOnlyCount = whitespaceCount,
            truncatedOrShortCount = shortCount,
            garbledArabicCount = garbledCount,
            unicodeEncodingIssuesCount = unicodeCount,
            ocrSuspectedCount = ocrCount,
            tashkeelAnomalyCount = tashkeelCount,
            abnormalPunctuationCount = punctCount,
            repeatedWordsCount = repeatCount,
            truncatedStartCount = truncStartCount,
            truncatedEndCount = truncEndCount,
            takhrijOverlapCount = takhrijOverlapCount,
            footnoteOrEditorOverlapCount = footnoteOverlapCount,
            chapterTitleOverlapCount = chapterOverlapCount,
            sourceMismatchCount = sourceMismatchCount
        )

        return TextAuditOutcome(
            summary = summary,
            issues = issues,
            drilldowns = drilldowns,
            duplicateClusters = clusters,
            uniqueExactTexts = exactTextMap.size,
            uniqueNormalizedTexts = normTextMap.size,
            uniqueNormalizedMatns = normMatnMap.size
        )
    }

    internal fun computeTokenDiff(textA: String, textB: String): Pair<List<String>, List<String>> {
        val tokA = textA.split(Regex("\\s+")).filter { it.isNotBlank() }
        val tokB = textB.split(Regex("\\s+")).filter { it.isNotBlank() }
        val setA = tokA.map { ArabicNormalizer.normalize(it) }.filter { it.isNotBlank() }.toSet()
        val setB = tokB.map { ArabicNormalizer.normalize(it) }.filter { it.isNotBlank() }.toSet()
        val onlyA = tokA.filter { ArabicNormalizer.normalize(it) !in setB }.distinct().take(12)
        val onlyB = tokB.filter { ArabicNormalizer.normalize(it) !in setA }.distinct().take(12)
        return onlyA to onlyB
    }

    internal fun computeJaccardPercent(textA: String, textB: String): Int {
        val a = ArabicNormalizer.extractContentTokens(ArabicNormalizer.normalize(textA)).toSet()
        val b = ArabicNormalizer.extractContentTokens(ArabicNormalizer.normalize(textB)).toSet()
        if (a.isEmpty() || b.isEmpty()) return 0
        val inter = a.count { it in b }
        val union = a.size + b.size - inter
        return if (union == 0) 0 else min(100, (inter * 100) / union)
    }

    private fun CatalogItem.toDupRef() = DuplicateRecordRef(
        uid = safeUid,
        externalId = id,
        collectionId = cid,
        collectionName = cname,
        bookName = bname,
        hadithNumber = num,
        narrator = nar,
        text = txt,
        matn = matn.ifBlank { txt },
        grade = grd
    )
}
