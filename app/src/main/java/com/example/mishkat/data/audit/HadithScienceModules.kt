package com.example.mishkat.data.audit

import androidx.compose.runtime.Immutable
import com.example.mishkat.data.model.CatalogItem
import com.example.mishkat.data.search.ArabicNormalizer
import java.security.MessageDigest

/**
 * 5-tier confidence classification for text/data integrity findings so formatting notes
 * or heuristic suspicions are never conflated with confirmed errors.
 */
enum class IssueConfidenceLevel(val labelAr: String) {
    CONFIRMED_ERROR("خطأ مؤكد"),
    STRONG_SUSPICION("اشتباه قوي"),
    MEDIUM_SUSPICION("اشتباه متوسط"),
    FORMATTING_NOTE("ملاحظة تنسيقية"),
    HUMAN_REVIEW("يحتاج مراجعة بشرية")
}

/**
 * Structured logical separation of the `close` field (all 7,132 populated records)
 * WITHOUT modifying or deleting any original text.
 */
enum class CloseContentKind(val labelAr: String) {
    EMPTY("فارغ"),
    TAKHRIJ("تخريج / مرجع"),
    MATN_CONTINUATION("تتمة متن / رواية"),
    EDITORIAL_COMMENT("تعليق / فائدة"),
    ENGLISH_REFERENCE("إشارة مصدرية بالإنجليزية"),
    MIXED("محتوى مختلط (متداخل)"),
    UNCLASSIFIED("غير مصنّف بعد")
}

@Immutable
data class ParsedCloseEntry(
    val hadithUid: String,
    val collectionId: String,
    val bookName: String,
    val rawClose: String,
    val kind: CloseContentKind,
    val takhrijRefs: List<String>,
    val matnContinuation: String?,
    val editorialComment: String?,
    val isCompleteTakhrij: Boolean,
    val overlappingSignals: List<String> = emptyList(),
    val reasonAr: String
)

@Immutable
data class CloseAuditSummary(
    val totalPopulated: Int = 0,
    val totalEmpty: Int = 0,
    // Mutually exclusive primary classification (sum strictly equals totalPopulated)
    val takhrijOnlyCount: Int = 0,
    val continuationCount: Int = 0,
    val commentCount: Int = 0,
    val englishRefCount: Int = 0,
    val mixedCount: Int = 0,
    val unclassifiedCount: Int = 0,
    /** NON-EXCLUSIVE SUBSET: count of populated entries referencing >=2 known sources across all primary kinds. */
    val multiSourceTakhrijCount: Int = 0,
    // Non-exclusive overlapping signal counts (a single entry may match >1 signal)
    val overlapTakhrijCount: Int = 0,
    val overlapContinuationCount: Int = 0,
    val overlapCommentCount: Int = 0,
    val overlapEnglishRefCount: Int = 0,
    val overlapMultiSignalCount: Int = 0,
    val sampleEntries: List<ParsedCloseEntry> = emptyList()
) {
    val primaryExclusiveSum: Int
        get() = takhrijOnlyCount + continuationCount + commentCount + englishRefCount + mixedCount + unclassifiedCount
}

object TakhrijCloseParser {
    // Match against normalized Arabic so tashkeel, hamza variants, and alif maqsura (ى/ي) are never missed.
    private val takhrijCueRegex = Regex(
        """(?:رواه|اخرجه|متفق\s+عليه|صحيح|حسن|ضعيف|موضوع|سنن|مسند|موطا|البخاري|مسلم|الترمذي|ابو\s*داود|النسايي|النسائي|ابن\s*ماجه|احمد|الدارمي|الحاكم|البيهقي|الطبراني|الدارقطني|ابن\s*خزيمه|ابن\s*حبان|باسناد\s+صحيح|بسند\s+صحيح|اسناده\s+صحيح|اسناده\s+حسن|اسناده\s+ضعيف)"""
    )
    private val englishTakhrijRegex = Regex(
        """(?i)(?:al-bukhari|bukhari|muslim|abu\s+dawud|tirmidhi|nasa'?i|ibn\s+majah|ahmad|malik|albani|darimi|sahih|hasan|da'?if|\b\d+/\d+\b|hisn\s+al-muslim)"""
    )
    private val continuationCueRegex = Regex(
        """(?:^\s*[.،؛:«"(\[]*\s*(?:قال|قالت|حدثنا|حدثني|اخبرنا|اخبرني|عن|فقال|فقالت|ثم|واذا|وفي\s+روايه|وزاد|تابعه|ورواه|قال\s+سالم|قال\s+عمران))"""
    )
    private val commentCueRegex = Regex(
        """(?:يعني|المراد|قوله|قال\s+ابو\s+عيسي|قال\s+المصنف|قال\s+الترمذي|قال\s+الخطابي|قال\s+النووي|قلت|وهذا\s+حديث|في\s+الباب|شرح|بمعني|وسبق\s+بيان|غريب|معني|بكسر|بفتح|بضم)"""
    )

    private val knownSources = listOf(
        "البخاري" to Regex("""البخاري"""),
        "مسلم" to Regex("""مسلم"""),
        "أبو داود" to Regex("""ابو\s*داود|ابي\s*داود"""),
        "الترمذي" to Regex("""الترمذي"""),
        "النسائي" to Regex("""النسائي|النسايي"""),
        "ابن ماجه" to Regex("""ابن\s*ماجه"""),
        "أحمد" to Regex("""\bاحمد\b"""),
        "مالك" to Regex("""\bمالك\b"""),
        "الدارمي" to Regex("""الدارمي"""),
        "الحاكم" to Regex("""الحاكم"""),
        "البيهقي" to Regex("""البيهقي"""),
        "الطبراني" to Regex("""الطبراني"""),
        "الدارقطني" to Regex("""الدارقطني"""),
        "ابن حبان" to Regex("""ابن\s*حبان"""),
        "ابن خزيمة" to Regex("""ابن\s*خزيمه"""),
        "Bukhari" to Regex("""(?i)bukhari"""),
        "Muslim" to Regex("""(?i)muslim"""),
        "Abu Dawud" to Regex("""(?i)abu\s+dawud"""),
        "Tirmidhi" to Regex("""(?i)tirmidhi"""),
        "Nasa'i" to Regex("""(?i)nasa'?i"""),
        "Ibn Majah" to Regex("""(?i)ibn\s+majah"""),
        "Ahmad" to Regex("""(?i)\bahmad\b"""),
        "Malik" to Regex("""(?i)\bmalik\b"""),
        "Albani" to Regex("""(?i)albani""")
    )

    fun parse(item: CatalogItem): ParsedCloseEntry? {
        val raw = item.close.trim()
        if (raw.isEmpty()) return null

        val norm = ArabicNormalizer.normalize(raw)
        val hasTakhrij = takhrijCueRegex.containsMatchIn(norm)
        val hasEnglishRef = englishTakhrijRegex.containsMatchIn(raw)
        val startsWithTakhrijVerb = norm.startsWith("رواه") || norm.startsWith("اخرجه") || norm.startsWith("متفق عليه")
        val hasCont = continuationCueRegex.containsMatchIn(norm) && !startsWithTakhrijVerb
        val hasComment = commentCueRegex.containsMatchIn(norm)

        val matchedSources = extractSources(raw, norm)
        val overlapping = buildList {
            if (hasTakhrij) add("تخريج")
            if (hasEnglishRef) add("مرجع إنجليزي")
            if (hasCont) add("تتمة متن")
            if (hasComment) add("تعليق/فائدة")
        }

        val distinctCategories = listOf(hasTakhrij || hasEnglishRef, hasCont, hasComment).count { it }

        val kind = when {
            distinctCategories >= 2 -> CloseContentKind.MIXED
            hasCont -> CloseContentKind.MATN_CONTINUATION
            hasEnglishRef -> CloseContentKind.ENGLISH_REFERENCE
            hasComment -> CloseContentKind.EDITORIAL_COMMENT
            hasTakhrij -> CloseContentKind.TAKHRIJ
            else -> CloseContentKind.UNCLASSIFIED
        }

        val reason = when (kind) {
            CloseContentKind.MIXED -> "تداخل أكثر من نمط (${overlapping.joinToString(" + ")}) داخل الحقل الأصلي؛ يُعرض مفصولاً منطقياً دون حذف الأصل."
            CloseContentKind.MATN_CONTINUATION -> "يظهر في حقل close نص يتمّم المتن أو الرواية ولا يبدأ بصيغة تخريج."
            CloseContentKind.ENGLISH_REFERENCE -> "يتضمن إشارة مرجعية باللغة الإنجليزية."
            CloseContentKind.TAKHRIJ -> if (matchedSources.size >= 2) {
                "تخريج متعدد المصادر (${matchedSources.size})؛ يُحفظ كما ورد في المصدر دون تعديل."
            } else {
                "تخريج/مرجع مختصر؛ لا يُعد دليلاً على اكتمال التخريج التفصيلي."
            }
            CloseContentKind.EDITORIAL_COMMENT -> "تعليق أو فائدة أو شرح لفظي وارد من النسخة المصدرية."
            CloseContentKind.UNCLASSIFIED -> "نص غير مصنّف تلقائياً؛ يحتاج مراجعة بشرية دون افتراض أنه تعليق."
            CloseContentKind.EMPTY -> "فارغ"
        }

        return ParsedCloseEntry(
            hadithUid = item.safeUid,
            collectionId = item.cid,
            bookName = item.bname,
            rawClose = raw,
            kind = kind,
            takhrijRefs = matchedSources,
            matnContinuation = if (hasCont) raw else null,
            editorialComment = if (hasComment) raw else null,
            isCompleteTakhrij = false, // Never claim complete scholarly takhrij from `close`
            overlappingSignals = overlapping,
            reasonAr = reason
        )
    }

    private fun extractSources(raw: String, norm: String): List<String> {
        val hits = ArrayList<String>(4)
        for ((label, regex) in knownSources) {
            val isAscii = label.first().code < 128
            if (regex.containsMatchIn(if (isAscii) raw else norm)) {
                hits.add(label)
            }
        }
        return hits
    }

    fun auditAll(items: List<CatalogItem>, maxSamples: Int = 80): CloseAuditSummary {
        var populated = 0
        var empty = 0
        var takhrijOnly = 0
        var cont = 0
        var comment = 0
        var eng = 0
        var mixed = 0
        var unclassified = 0
        var multiSrc = 0
        var ovTakhrij = 0
        var ovCont = 0
        var ovComment = 0
        var ovEng = 0
        var ovMulti = 0
        val samples = ArrayList<ParsedCloseEntry>(maxSamples)

        for (item in items) {
            val parsed = parse(item)
            if (parsed == null) {
                empty++
                continue
            }
            populated++
            if (parsed.takhrijRefs.size >= 2) multiSrc++
            if ("تخريج" in parsed.overlappingSignals) ovTakhrij++
            if ("تتمة متن" in parsed.overlappingSignals) ovCont++
            if ("تعليق/فائدة" in parsed.overlappingSignals) ovComment++
            if ("مرجع إنجليزي" in parsed.overlappingSignals) ovEng++
            if (parsed.overlappingSignals.size >= 2) ovMulti++

            when (parsed.kind) {
                CloseContentKind.TAKHRIJ -> takhrijOnly++
                CloseContentKind.MATN_CONTINUATION -> cont++
                CloseContentKind.EDITORIAL_COMMENT -> comment++
                CloseContentKind.ENGLISH_REFERENCE -> eng++
                CloseContentKind.MIXED -> mixed++
                CloseContentKind.UNCLASSIFIED -> unclassified++
                CloseContentKind.EMPTY -> Unit
            }
            if (samples.size < maxSamples && (parsed.kind == CloseContentKind.MIXED || parsed.kind == CloseContentKind.MATN_CONTINUATION || parsed.kind == CloseContentKind.UNCLASSIFIED || samples.size < 25)) {
                samples.add(parsed)
            }
        }
        return CloseAuditSummary(
            totalPopulated = populated,
            totalEmpty = empty,
            takhrijOnlyCount = takhrijOnly,
            continuationCount = cont,
            commentCount = comment,
            englishRefCount = eng,
            mixedCount = mixed,
            unclassifiedCount = unclassified,
            multiSourceTakhrijCount = multiSrc,
            overlapTakhrijCount = ovTakhrij,
            overlapContinuationCount = ovCont,
            overlapCommentCount = ovComment,
            overlapEnglishRefCount = ovEng,
            overlapMultiSignalCount = ovMulti,
            sampleEntries = samples
        )
    }
}

/**
 * Structured, non-judgmental Isnad parser.
 * Strips Arabic diacritics/tatweel BEFORE regex extraction so vowelized chains
 * (e.g. "حَدَّثَنَا عَبْدُ اللَّهِ بْنُ يُوسُفَ...") are accurately segmented.
 * Explicitly refuses to infer scholar identities or issue scholarly rulings on connectivity.
 */
@Immutable
data class IsnadStep(
    val transmissionVerb: String,
    val rawName: String,
    val normalizedName: String,
    val isInferred: Boolean
)

@Immutable
data class ParsedIsnad(
    val hadithUid: String,
    val rawIsnad: String,
    val matnPreview: String,
    val steps: List<IsnadStep>,
    val routes: List<List<IsnadStep>> = listOf(steps),
    val hasTahweel: Boolean = false,
    val noteAr: String = "استخراج آلي مساعد للباحث فقط؛ غير موثق علمياً ولا يُصدر حكماً باتصال الإسناد أو انقطاعه أو هوية الرواة."
)

@Immutable
data class IsnadAuditSummary(
    val totalWithIsnad: Int = 0,
    val totalWithoutIsnad: Int = 0,
    val zeroStepsCount: Int = 0,
    val oneNarratorCount: Int = 0,
    val twoNarratorsCount: Int = 0,
    val threeOrMoreNarratorsCount: Int = 0,
    val tahweelChainsCount: Int = 0,
    val totalRoutesCount: Int = 0,
    /** Formula: sum(steps.size) / totalWithIsnad */
    val avgChainLength: Float = 0f,
    /** Formula: sum(steps.size) / count(steps.size > 0) */
    val avgChainLengthNonEmpty: Float = 0f,
    val maxChainLength: Int = 0,
    val verbCounts: Map<String, Int> = emptyMap(),
    val parallelRouteMatnGroups: Int = 0,
    val inferredTeacherStudentPairs: Int = 0,
    val calculationNoteAr: String = "avgLen = مجموع الخطوات المستخرجة ÷ إجمالي السجلات التي تحتوي حقل isnad. يتم الفصل عند حرف التحويل (ح) لمنع إنشاء روابط خاطئة بين سلسلتين مختلفتين. العلاقات (شيخ ← تلميذ) مستنتجة آلياً وليست توثيقاً علمياً.",
    val sampleParsedChains: List<ParsedIsnad> = emptyList()
)

object IsnadAnalyzer {
    // Strip tashkeel & tatweel first while preserving word spaces and punctuation boundaries.
    private val verbPattern = """(?:و?حدثنا|و?حدثني|و?ثنا|و?اخبرنا|و?اخبرني|و?ابنا|و?انبانا|و?انباني|و?سمعت|و?قالوا|و?قال|و?قالت|و?عن|و?يقول)"""
    private val tahweelSplitRegex = Regex("""(?:^|[،؛:\s])ح(?=[،؛:\s]+(?:و?حدثنا|و?حدثني|و?ثنا|و?اخبرنا|و?اخبرني|و?انبانا|و?سمعت|و?عن|و?قال))""")
    private val stepRegex = Regex(
        """(?<=^|[\s،؛:.(\["«])($verbPattern)\s+([^،؛:.\n]{2,56}?)(?=\s+$verbPattern(?:\s|$)|\s+(?:ان\s+النبي|ان\s+رسول|ان\s+امراه|رضي\s+الله|رحمه\s+الله|صلي\s+الله|قال\s+النبي|يحدث\s+عن)|[،؛:.\n]|$)"""
    )
    private val trailingHonorificRegex = Regex("""\s+(?:رضي الله عن(?:ه|ها|هما|هم)|رحمه الله|صلي الله عليه وسلم|عليه السلام|تعالي).*$""")
    private val stopFragments = setOf(
        "النبي", "رسول الله", "الله", "انه", "انها", "ابيه", "امه", "قال", "قالت", "قالوا",
        "رجل", "امراه", "جدي", "مولاه", "اخيه", "عمه", "خاله", "زوجته", "غيره",
        "بعضهم", "ذلك", "هذا", "هذه", "الذين", "الذي", "هنا", "نحو", "مثل"
    )
    private val leadingCueCleanup = Regex("""^(?:انه|انها|ان|سمع|راي)\s+""")

    private fun prepareIsnadForParsing(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (c in raw) {
            when (c) {
                '\u0640', // Tatweel
                in '\u064B'..'\u065F', '\u0670',
                '\u00AD', '\u034F', '\u061C', '\u200B', '\u200C', '\u200D',
                '\u200E', '\u200F', '\u202A', '\u202B', '\u202C', '\u202D',
                '\u202E', '\u2060', '\u2066', '\u2067', '\u2068', '\u2069', '\uFEFF' -> Unit
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى', '\u06CC', '\u06D2' -> sb.append('ي')
                'ة', '\u06BE', '\u06C1', '\u06C3' -> sb.append('ه')
                '\u06A9' -> sb.append('ك')
                '\uFDFA' -> sb.append(" صلي الله عليه وسلم ")
                else -> sb.append(c)
            }
        }
        return sb.toString().replace(Regex("""\s+"""), " ").trim()
    }

    private fun parseSingleRoute(routeText: String): List<IsnadStep> {
        val steps = ArrayList<IsnadStep>(8)
        for (match in stepRegex.findAll(routeText)) {
            val rawVerb = match.groupValues[1].trimStart('و')
            if (rawVerb == "قالوا") continue // Plural reporting verb introduces the next shared teacher, not a narrator name
            val canonicalVerb = when (rawVerb) {
                "ثنا" -> "حدثنا"
                "ابنا" -> "اخبرنا"
                else -> rawVerb
            }
            var candidate = match.groupValues[2]
                .replace(trailingHonorificRegex, "")
                .replace(leadingCueCleanup, "")
                .trim(' ', '،', ':', '؛', '.', '(', ')', '"', '«', '»', '-')
            candidate = candidate.replace(Regex("""\s+(?:انه|انها|يقول|تقول|قال|قالت|قالوا)$"""), "").trim()
            val norm = ArabicNormalizer.normalize(candidate)
            if (norm.length < 3 || norm in stopFragments) continue
            if (norm.startsWith("النبي") || norm.startsWith("رسول الله") || norm.startsWith("الله ")) continue
            // Reject obvious sentence fragments (> 6 words)
            if (norm.count { it == ' ' } > 5) continue

            steps.add(
                IsnadStep(
                    transmissionVerb = canonicalVerb,
                    rawName = candidate,
                    normalizedName = norm,
                    isInferred = canonicalVerb == "عن" || canonicalVerb == "قال" || canonicalVerb == "قالت" || canonicalVerb == "يقول"
                )
            )
            if (steps.size >= 20) break
        }
        return steps
    }

    fun parse(item: CatalogItem): ParsedIsnad? {
        val raw = item.isnad.trim()
        if (raw.isEmpty()) return null
        val prepared = prepareIsnadForParsing(raw)
        val rawRoutes = tahweelSplitRegex.split(prepared).map { it.trim() }.filter { it.isNotEmpty() }
        val hasTahweel = rawRoutes.size >= 2
        val routes = rawRoutes.map { parseSingleRoute(it) }.filter { it.isNotEmpty() }
        val flattened = ArrayList<IsnadStep>(8)
        for (r in routes) {
            for (s in r) {
                if (flattened.size >= 20) break
                flattened.add(s)
            }
            if (flattened.size >= 20) break
        }
        return ParsedIsnad(
            hadithUid = item.safeUid,
            rawIsnad = raw,
            matnPreview = item.matn.ifBlank { item.txt }.take(100),
            steps = flattened,
            routes = routes.ifEmpty { listOf(emptyList()) },
            hasTahweel = hasTahweel
        )
    }

    fun auditAll(items: List<CatalogItem>, maxSamples: Int = 30): IsnadAuditSummary {
        var withIsnad = 0
        var withoutIsnad = 0
        var zeroSteps = 0
        var oneNar = 0
        var twoNar = 0
        var threePlusNar = 0
        var tahweelChains = 0
        var totalRoutes = 0
        var totalSteps = 0L
        var nonEmptyChains = 0
        var maxLen = 0
        val verbCounts = LinkedHashMap<String, Int>()
        val teacherStudentEdges = HashSet<String>()
        val matnToIsnads = HashMap<String, MutableSet<String>>()
        val samples = ArrayList<ParsedIsnad>(maxSamples)

        for (item in items) {
            val parsed = parse(item)
            if (parsed == null) {
                withoutIsnad++
                continue
            }
            withIsnad++
            if (parsed.hasTahweel) tahweelChains++
            totalRoutes += parsed.routes.size
            val len = parsed.steps.size
            totalSteps += len
            if (len > maxLen) maxLen = len
            when {
                len == 0 -> zeroSteps++
                len == 1 -> oneNar++
                len == 2 -> twoNar++
                else -> threePlusNar++
            }
            if (len > 0) nonEmptyChains++

            for (step in parsed.steps) {
                verbCounts[step.transmissionVerb] = (verbCounts[step.transmissionVerb] ?: 0) + 1
            }
            // Only infer adjacent teacher->student links WITHIN the same route (never across تحول ح!)
            for (route in parsed.routes) {
                for (i in 0 until route.lastIndex) {
                    val student = route[i].normalizedName
                    val teacher = route[i + 1].normalizedName
                    if (student != teacher) {
                        teacherStudentEdges.add("$teacher->$student")
                    }
                }
            }

            val normMatn = ArabicNormalizer.normalizeForComparison(item.matn.ifBlank { item.txt })
            if (normMatn.length >= 30) {
                matnToIsnads.getOrPut(normMatn) { HashSet(2) }.add(ArabicNormalizer.normalize(parsed.rawIsnad))
            }

            if (samples.size < maxSamples && len >= 3) {
                samples.add(parsed)
            }
        }

        val multiRouteGroups = matnToIsnads.values.count { it.size >= 2 }
        val avgLen = if (withIsnad > 0) totalSteps.toFloat() / withIsnad.toFloat() else 0f
        val avgNonEmpty = if (nonEmptyChains > 0) totalSteps.toFloat() / nonEmptyChains.toFloat() else 0f

        return IsnadAuditSummary(
            totalWithIsnad = withIsnad,
            totalWithoutIsnad = withoutIsnad,
            zeroStepsCount = zeroSteps,
            oneNarratorCount = oneNar,
            twoNarratorsCount = twoNar,
            threeOrMoreNarratorsCount = threePlusNar,
            tahweelChainsCount = tahweelChains,
            totalRoutesCount = totalRoutes,
            avgChainLength = avgLen,
            avgChainLengthNonEmpty = avgNonEmpty,
            maxChainLength = maxLen,
            verbCounts = verbCounts.entries.sortedByDescending { it.value }.associate { it.key to it.value },
            parallelRouteMatnGroups = multiRouteGroups,
            inferredTeacherStudentPairs = teacherStudentEdges.size,
            sampleParsedChains = samples
        )
    }
}

/**
 * Classifies scholarly grade records WITHOUT fabricating scholar attributions
 * or merging conflicting judgments across parallel narrations.
 */
enum class GradeDocumentationTier(val labelAr: String) {
    DOCUMENTED_SOURCE("حكم موثق بمصدر"),
    PRESENT_NO_ATTRIBUTION("حكم موجود دون نسبة واضحة"),
    NEEDS_REVIEW("حكم يحتاج مراجعة"),
    UNGRADED("لا يوجد حكم مسجل")
}

@Immutable
data class ConflictingGradeGroup(
    val matnPreview: String,
    val distinctGrades: List<String>,
    val records: List<DuplicateRecordRef>,
    val reviewNoteAr: String = "اختلاف الأحكام بين الروايات لا يعني خطأً تلقائياً؛ قد يختلف الحكم باختلاف الإسناد أو طريق الرواية."
)

fun sha256Short(value: String): String {
    val md = MessageDigest.getInstance("SHA-256")
    val bytes = md.digest(value.toByteArray(Charsets.UTF_8))
    return bytes.take(12).joinToString("") { "%02x".format(it) }
}
