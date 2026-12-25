package com.example.mishkat.data.audit

import com.example.mishkat.data.model.CatalogItem
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.NarratorNormalizer
import kotlin.math.abs

/**
 * Audits narrator identities and proposes non-destructive identity resolution candidates.
 * Strictly separates:
 *  (a) Unique canonical narrator identities (`uniqueCanonicalNarrators`)
 *  (b) Total raw mentions across isnad chains (`totalIsnadMentions`)
 *  (c) Total hadith records linked to each identity (`linkedHadithCount`)
 *
 * NEVER automatically merges two narrators or conflates distinct historical figures.
 */
object NarratorIdentityResolver {

    private val chainMentionRegex = Regex(
        """(?:حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|سمعت|عن)\s+([\u0621-\u064A\s]{3,36}?)(?=\s+(?:حدثنا|حدثني|أخبرنا|أخبرني|أنبأنا|سمعت|عن|قال|قالت|أن\s+النبي|ان\s+النبي|أن\s+رسول|ان\s+رسول|رضي|رحمه|صلى)|[،:؛.]|$)"""
    )

    // Well-known distinct narrator pairs that look textually similar and MUST NEVER be auto-merged.
    private val knownDistinctPairs: Set<Pair<String, String>> = setOf(
        orderedPair("أبو بكر الصديق", "أبو بكرة الثقفي"),
        orderedPair("أبو بكر", "أبو بكرة"),
        orderedPair("أبي بن كعب", "أبو بن كعب"),
        orderedPair("جابر بن عبد الله", "جابر بن سمرة"),
        orderedPair("عبد الله بن الزبير", "عروة بن الزبير"),
        orderedPair("عبد الله بن الزبير", "الزبير بن العوام"),
        orderedPair("عروة بن الزبير", "الزبير بن العوام"),
        orderedPair("عبد الله بن عمر", "عبد الله بن عمرو بن العاص"),
        orderedPair("عبد الله بن عمر", "عمر بن الخطاب"),
        orderedPair("سهل بن سعد", "سعد بن أبي وقاص"),
        orderedPair("الحسن بن علي", "الحسين بن علي"),
        orderedPair("زيد بن ثابت", "زيد بن أرقم"),
        orderedPair("زيد بن ثابت", "زيد بن خالد الجهني")
    )

    private val knownCompanionsNormalized: Set<String> = setOf(
        "ابو هريره", "عايشه بنت ابي بكر", "عبد الله بن عباس", "عبد الله بن عمر",
        "عبد الله بن مسعود", "عبد الله بن عمرو بن العاص", "عبد الله بن الزبير",
        "عبد الله بن زيد", "انس بن مالك", "جابر بن عبد الله", "جابر بن سمره",
        "ابو سعيد الخدري", "ابو موسي الاشعري", "ابو ذر الغفاري", "ابو بكره الثقفي",
        "ابو بكر الصديق", "ابو الدرداء", "ابو امامه الباهلي", "ابو قتاده",
        "ابو مسعود الانصاري", "ابو ايوب الانصاري", "ابو طلحه الانصاري",
        "ابو شريح الخزاعي", "ابو برزه الاسلمي", "ابو ثعلبه الخشني", "ابو جحيفه",
        "ابي بن كعب", "عمر بن الخطاب", "علي بن ابي طالب", "عثمان بن عفان",
        "الزبير بن العوام", "طلحه بن عبيد الله", "سعد بن ابي وقاص", "عبد الرحمن بن عوف",
        "معاذ بن جبل", "بلال بن رباح", "سلمان الفارسي", "عمار بن ياسر", "خباب بن الارت",
        "حذيفه بن اليمان", "البراء بن عازب", "المغيره بن شعبه", "جرير بن عبد الله",
        "معاويه بن ابي سفيان", "ثوبان مولي رسول الله", "بريده بن الحصيب",
        "النعمان بن بشير", "سهل بن سعد", "عباده بن الصامت", "عقبه بن عامر",
        "عمران بن حصين", "سمره بن جندب", "سلمه بن الاكوع", "كعب بن مالك",
        "عدي بن حاتم", "زيد بن ثابت", "زيد بن ارقم", "زيد بن خالد الجهني",
        "اسامه بن زيد", "معقل بن يسار", "وايل بن حجر", "شداد بن اوس", "عوف بن مالك",
        "رافع بن خديج", "عبد الله بن مغفل", "عبد الله بن ابي اوفي", "عبد الله بن جعفر",
        "حكيم بن حزام", "جندب بن عبد الله", "الحسن بن علي", "الحسين بن علي",
        "ام سلمه", "ام حبيبه", "ام هاني", "ام عطيه الانصاريه", "اسماء بنت ابي بكر",
        "حفصه بنت عمر", "ميمونه بنت الحارث"
    )

    private val knownTabiinNormalized: Set<String> = setOf(
        "ابن شهاب الزهري", "نافع مولي ابن عمر", "الامام مالك", "محمد بن سيرين",
        "محمد بن المنكدر", "جعفر بن محمد", "القاسم بن محمد", "سعيد بن المسيب",
        "سعيد بن جبير", "عروه بن الزبير", "سالم بن عبد الله", "مسروق بن الاجدع",
        "طاوس بن كيسان", "عكرمه مولي ابن عباس", "مجاهد بن جبر", "قتاده بن دعامه",
        "عطاء بن ابي رباح", "الحسن البصري", "ابراهيم النخعي", "علقمه بن قيس",
        "الاسود بن يزيد", "عمرو بن شعيب", "ابن جريج", "ابو قلابه", "ابو سلمه",
        "ابو اسحاق", "ابو رافع", "ابو وايل", "ابو حازم", "ابو برده"
    )

    data class ResolutionOutcome(
        val stats: NarratorAuditStats,
        val unresolvedHadithUids: List<String>,
        val companionHadithCounts: Map<String, Int>,
        val uniqueNarratorsPerCollection: Map<String, Int>
    )

    fun isKnownDistinctPair(nameA: String, nameB: String): Boolean {
        return orderedPair(nameA.trim(), nameB.trim()) in knownDistinctPairs ||
            orderedPair(
                ArabicNormalizer.normalize(nameA),
                ArabicNormalizer.normalize(nameB)
            ) in knownDistinctPairs.map { (a, b) ->
                orderedPair(ArabicNormalizer.normalize(a), ArabicNormalizer.normalize(b))
            }.toSet()
    }

    fun auditNarrators(
        items: List<CatalogItem>,
        maxCandidates: Int = 120
    ): ResolutionOutcome {
        data class Acc(
            val canonicalName: String,
            var linkedHadiths: Int = 0,
            var isnadMentions: Int = 0,
            val collections: MutableSet<String> = HashSet(),
            val rawVariants: MutableSet<String> = LinkedHashSet()
        )

        val profiles = HashMap<String, Acc>(1024)
        val rawStringsSeen = HashSet<String>(8192)
        val unresolvedUids = ArrayList<String>()
        val perCollectionSet = HashMap<String, MutableSet<String>>()
        val companionCounts = HashMap<String, Int>()
        var totalIsnadMentions = 0
        var unidentifiableMentions = 0
        var missingDataCount = 0

        for (item in items) {
            val rawNar = item.nar.trim()
            if (rawNar.isNotEmpty()) {
                rawStringsSeen.add(rawNar)
            }

            // 1. Count actual narrator mentions inside the Arabic isnad chain
            val isnadSrc = item.isnad.ifBlank { "" }
            if (isnadSrc.isNotBlank()) {
                val stripped = ArabicNormalizer.stripTashkeelForDisplay(isnadSrc)
                for (m in chainMentionRegex.findAll(stripped)) {
                    totalIsnadMentions++
                    val mentionNorm = NarratorNormalizer.canonicalizeArabicNarrator(m.groupValues[1])
                    if (mentionNorm == null) {
                        unidentifiableMentions++
                    } else {
                        val key = ArabicNormalizer.normalize(mentionNorm)
                        val acc = profiles.getOrPut(key) { Acc(mentionNorm) }
                        acc.isnadMentions++
                        if (m.groupValues[1].trim().length in 3..42) {
                            acc.rawVariants.add(m.groupValues[1].trim())
                        }
                    }
                }
            }

            // 2. Resolve primary canonical narrator identity for the hadith record itself
            val resolved = NarratorNormalizer.resolveFromCatalogItem(item)
            if (resolved == null) {
                unresolvedUids.add(item.safeUid)
                if (rawNar.isNotEmpty()) {
                    unidentifiableMentions++
                }
                continue
            }
            val normKey = ArabicNormalizer.normalize(resolved)
            if (normKey.length < 2) {
                unresolvedUids.add(item.safeUid)
                continue
            }
            val acc = profiles.getOrPut(normKey) { Acc(resolved) }
            acc.linkedHadiths++
            if (isnadSrc.isBlank()) {
                // Count the single primary narrator mention if there was no separate isnad string
                totalIsnadMentions++
                acc.isnadMentions++
            }
            acc.collections.add(item.cid)
            perCollectionSet.getOrPut(item.cid) { HashSet() }.add(normKey)
            if (rawNar.isNotEmpty() && acc.rawVariants.size < 16) {
                acc.rawVariants.add(rawNar)
            }

            if (normKey in knownCompanionsNormalized) {
                companionCounts[resolved] = (companionCounts[resolved] ?: 0) + 1
            }
        }

        // Convert to immutable profile stats
        var companionTotal = 0
        var tabiiTotal = 0
        var unresolvedRole = 0
        var dupVariantGroups = 0
        var orphanCount = 0

        val profileStats = profiles.entries.map { (normKey, acc) ->
            val role = when (normKey) {
                in knownCompanionsNormalized -> { companionTotal++; "صحابي" }
                in knownTabiinNormalized -> { tabiiTotal++; "تابعي" }
                else -> { unresolvedRole++; "غير محدد" }
            }
            val hasMissing = acc.rawVariants.isEmpty() || role == "غير محدد"
            if (hasMissing) missingDataCount++
            if (acc.rawVariants.size > 1) dupVariantGroups++
            if (acc.linkedHadiths == 0) orphanCount++
            NarratorProfileStat(
                canonicalId = "nar_${normKey.hashCode().toUInt()}",
                canonicalName = acc.canonicalName,
                roleGuess = role,
                linkedHadithCount = acc.linkedHadiths,
                isnadMentionCount = acc.isnadMentions,
                collections = acc.collections.sorted(),
                rawVariants = acc.rawVariants.take(10),
                hasTranslation = false, // Dataset contains no bundled Rijal biography records
                hasMissingData = hasMissing
            )
        }.sortedByDescending { it.linkedHadithCount }

        val candidates = discoverCandidatePairs(profileStats, maxCandidates)

        val stats = NarratorAuditStats(
            uniqueCanonicalNarrators = profileStats.size,
            totalRawNameStrings = rawStringsSeen.size,
            totalIsnadMentions = totalIsnadMentions,
            totalLinkedHadithRecords = profileStats.sumOf { it.linkedHadithCount },
            uniqueNarratorsByCollection = perCollectionSet.mapValues { it.value.size },
            companionCount = companionTotal,
            tabiiCount = tabiiTotal,
            unresolvedRoleCount = unresolvedRole,
            withTranslationCount = 0,
            withoutTranslationCount = profileStats.size,
            duplicateRawNameVariantGroups = dupVariantGroups,
            unidentifiableMentionsCount = unidentifiableMentions,
            orphanNarratorsCount = orphanCount,
            missingDataCount = missingDataCount,
            topNarrators = profileStats.take(150),
            candidates = candidates
        )

        return ResolutionOutcome(
            stats = stats,
            unresolvedHadithUids = unresolvedUids,
            companionHadithCounts = companionCounts.entries
                .sortedByDescending { it.value }
                .take(30)
                .associate { it.key to it.value },
            uniqueNarratorsPerCollection = perCollectionSet.mapValues { it.value.size }
        )
    }

    internal fun discoverCandidatePairs(
        profiles: List<NarratorProfileStat>,
        maxCandidates: Int = 120
    ): List<NarratorIdentityCandidate> {
        val candidates = ArrayList<NarratorIdentityCandidate>()
        // Focus on the top active narrators + any names with multiple variants so scan stays fast & high-signal
        val pool = profiles.take(260)
        val norms = pool.map { ArabicNormalizer.normalize(it.canonicalName) }
        val tokenSets = norms.map { it.split(' ').filter { w -> w.length >= 2 && w != "بن" && w != "ابن" && w != "بنت" }.toSet() }

        for (i in pool.indices) {
            if (candidates.size >= maxCandidates) break
            val a = pool[i]
            val normA = norms[i]
            val toksA = tokenSets[i]
            if (normA.length < 4) continue

            for (j in i + 1 until pool.size) {
                if (candidates.size >= maxCandidates) break
                val b = pool[j]
                val normB = norms[j]
                if (normB.length < 4 || normA == normB) continue

                if (isKnownDistinctPair(a.canonicalName, b.canonicalName)) {
                    candidates.add(
                        NarratorIdentityCandidate(
                            candidateId = "cand_${i}_$j",
                            nameA = a.canonicalName,
                            nameB = b.canonicalName,
                            countA = a.linkedHadithCount,
                            countB = b.linkedHadithCount,
                            classification = NarratorMatchClassification.DIFFERENT_NARRATORS,
                            similarityPercent = similarityPercent(normA, normB),
                            reasonAr = "راويان معروفان ومختلفان رغم تقارب الرسم — ممنوع دمجهما.",
                            sourceEvidence = "قاعدة التمييز في علم الرجال (حماية الهويات المتقاربة)"
                        )
                    )
                    continue
                }

                // Quick length filter before Levenshtein
                val maxLen = maxOf(normA.length, normB.length)
                if (abs(normA.length - normB.length) > maxLen / 2) continue

                val sim = similarityPercent(normA, normB)
                val toksB = tokenSets[j]
                val sharedToks = toksA.count { it in toksB }
                val sameOrderSubset = toksA.isNotEmpty() && toksB.isNotEmpty() &&
                    (toksA.all { it in toksB } || toksB.all { it in toksA })

                when {
                    sim >= 90 && (normA.replace(" ", "") == normB.replace(" ", "")) -> {
                        candidates.add(
                            NarratorIdentityCandidate(
                                candidateId = "cand_${i}_$j",
                                nameA = a.canonicalName,
                                nameB = b.canonicalName,
                                countA = a.linkedHadithCount,
                                countB = b.linkedHadithCount,
                                classification = NarratorMatchClassification.PROVEN_MATCH,
                                similarityPercent = sim,
                                reasonAr = "تطابق تام بعد تطبيع المسافات والهمزات والألف المقصورة.",
                                sourceEvidence = "التطبيع النصي لاسم الراوي"
                            )
                        )
                    }
                    sim >= 78 -> {
                        val isLikely = sim >= 86 && sharedToks >= 2
                        candidates.add(
                            NarratorIdentityCandidate(
                                candidateId = "cand_${i}_$j",
                                nameA = a.canonicalName,
                                nameB = b.canonicalName,
                                countA = a.linkedHadithCount,
                                countB = b.linkedHadithCount,
                                classification = if (isLikely) {
                                    NarratorMatchClassification.LIKELY_MATCH
                                } else {
                                    NarratorMatchClassification.NAME_SIMILARITY_ONLY
                                },
                                similarityPercent = sim,
                                reasonAr = if (isLikely) {
                                    "تشابه مرتفع ($sim%) مع اشتراك في $sharedToks مقاطع — يحتاج مراجعة بشرية."
                                } else {
                                    "تشابه لفظي فقط ($sim%) ولا يكفي لإثبات وحدة الهوية دون مصدر رجالي."
                                },
                                sourceEvidence = "مقارنة نصية (Levenshtein + تداخل المقاطع)"
                            )
                        )
                    }
                    sameOrderSubset && sharedToks >= 2 -> {
                        candidates.add(
                            NarratorIdentityCandidate(
                                candidateId = "cand_${i}_$j",
                                nameA = a.canonicalName,
                                nameB = b.canonicalName,
                                countA = a.linkedHadithCount,
                                countB = b.linkedHadithCount,
                                classification = NarratorMatchClassification.UNRESOLVED,
                                similarityPercent = maxOf(sim, 65),
                                reasonAr = "أحد الاسمين مختصر والآخر مطوّل يشتركان في ($sharedToks) مقاطع — يحتاج تحقق من الأسانيد.",
                                sourceEvidence = "مقارنة الاسم المختصر بالمطول"
                            )
                        )
                    }
                }
            }
        }
        return candidates.sortedWith(
            compareBy<NarratorIdentityCandidate> { it.classification.ordinal }
                .thenByDescending { it.similarityPercent }
        )
    }

    internal fun similarityPercent(a: String, b: String): Int {
        if (a == b) return 100
        val maxLen = maxOf(a.length, b.length)
        if (maxLen == 0) return 0
        val dist = levenshtein(a, b)
        return ((1.0 - dist.toDouble() / maxLen.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    }

    private fun levenshtein(lhs: CharSequence, rhs: CharSequence): Int {
        val m = lhs.length
        val n = rhs.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            val lc = lhs[i - 1]
            for (j in 1..n) {
                val cost = if (lc == rhs[j - 1]) 0 else 1
                curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev; prev = curr; curr = tmp
        }
        return prev[n]
    }

    private fun orderedPair(a: String, b: String): Pair<String, String> =
        if (a <= b) a to b else b to a
}
