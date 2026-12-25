package com.example.mishkat.data.search

import androidx.compose.runtime.Immutable
import com.example.mishkat.data.model.CatalogItem
import com.example.mishkat.data.model.Hadith
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.ln

enum class RelatedRelationType(val labelAr: String, val priority: Int) {
    OTHER_NARRATION("رواية أخرى للحديث نفسه", 1),
    PARALLEL_COLLECTION_NARRATION("رواية متوازية في مصنف آخر", 1),
    WORDING_SIMILARITY("اختلاف في اللفظ / عبارات متقاربة", 3),
    MEANING_SIMILARITY("تشابه في المعنى", 4),
    TOPIC_SIMILARITY("اشتراك في الموضوع", 5),
    COMPLEMENTARY_MEANING("ارتباط بالباب / تكامل المعنى", 6),
    APPARENT_CONFLICT("تعارض ظاهري (للمراجعة)", 7)
}

@Immutable
data class RelatedHadithResult(
    val hadith: Hadith,
    val collectionId: String,
    val collectionName: String,
    val bookName: String,
    val relationType: RelatedRelationType,
    val reasonAr: String,
    /** Internal ranking score (0..99). Display `strengthLabelAr` instead of claiming probability. */
    val confidencePercent: Int,
    val strengthLabelAr: String = when {
        confidencePercent >= 80 -> "صلة مرتفعة"
        confidencePercent >= 55 -> "صلة قوية"
        confidencePercent >= 38 -> "صلة متوسطة"
        else -> "صلة موضوعية"
    },
    val sharedKeywords: List<String> = emptyList()
)

/**
 * Upgraded 100% offline multi-signal Related Hadiths engine.
 *
 * Scientific & IR design:
 *  - Uses stricter `ArabicNormalizer.normalizeForComparison` for exact-matn parallel-narration buckets
 *    so distinct words are never over-normalized into false parallels.
 *  - Length-normalized BM25-style IDF weighting prevents long hadiths from drowning short queries.
 *  - Filters formulaic high-frequency hadith tokens dynamically via document-frequency capping.
 *  - Separates exact/parallel narrations from wording variants, meaning similarity, and topical peers.
 *  - Guarantees zero self-references, zero duplicate UIDs, and drops weak noise matches.
 */
class RelatedHadithsEngine(private val searchEngine: SearchEngine) {

    private class IndexData(
        val items: List<CatalogItem>,
        val byUid: Map<String, Int>,
        val matnSigBuckets: Map<String, IntArray>,
        val tokenPostings: Map<String, IntArray>,
        val tokenIdf: Map<String, Double>,
        val itemTokens: Array<Set<String>>,
        val itemStems: Array<Set<String>>,
        val itemConcepts: Array<Set<String>>,
        val itemNormMatn: Array<String>,
        val avgDocLen: Double,
        val buildTimeMs: Long
    )

    companion object {
        private val indexMutex = Mutex()
        @Volatile private var cachedIndex: IndexData? = null
        private const val MIN_SCORE_THRESHOLD = 42
        private const val MAX_POSTING_DF = 2200
        private const val BM25_K1 = 1.2
        private const val BM25_B = 0.65

        // High-frequency formulaic Arabic words in hadith matns that cause false lexical matches
        private val EXTRA_HADITH_STOPWORDS = setOf(
            "انما", "ايها", "الناس", "يا", "بني", "ادم", "سمعت", "سالت", "رايت", "قالوا", "فقال",
            "فقالت", "يقول", "تقول", "ياتي", "تاتي", "يكون", "تكون", "ليس", "فان", "وان", "لان",
            "حتي", "قبل", "بعد", "عند", "مثل", "غير", "ذلك", "هذا", "هذه", "الذي", "الذين", "كلها",
            "بعض", "اكثر", "خير", "شر", "شيء", "احد", "رجل", "امراه", "يوم", "ليله", "قوله"
        )

        fun getLastIndexBuildTimeMs(): Long = cachedIndex?.buildTimeMs ?: -1L
        fun isIndexReady(): Boolean = cachedIndex != null
        internal fun clearCacheForBenchmark() { cachedIndex = null }
    }

    suspend fun prewarmIndex(): Long {
        val idx = ensureIndex()
        return idx?.buildTimeMs ?: -1L
    }

    private suspend fun ensureIndex(): IndexData? = withContext(Dispatchers.Default) {
        cachedIndex?.let { return@withContext it }
        indexMutex.withLock {
            cachedIndex?.let { return@withContext it }
            val items = searchEngine.getAllCatalogItemsForAudit()
            if (items.isEmpty()) return@withContext null

            val t0 = System.currentTimeMillis()
            val n = items.size
            val byUid = HashMap<String, Int>(n)
            val matnBuckets = HashMap<String, MutableList<Int>>(n / 2)
            val postingsTemp = HashMap<String, MutableList<Int>>(8192)
            val itemTokens = Array<Set<String>>(n) { emptySet() }
            val itemStems = Array<Set<String>>(n) { emptySet() }
            val itemConcepts = Array<Set<String>>(n) { emptySet() }
            val itemNormMatn = Array(n) { "" }
            var totalTokenCount = 0L

            for (i in 0 until n) {
                val it = items[i]
                byUid[it.safeUid] = i
                val rawMatn = it.matn.ifBlank { it.txt }
                val compMatn = ArabicNormalizer.normalizeForComparison(rawMatn)
                itemNormMatn[i] = compMatn

                // Require substantive normalized matn length (>= 28 chars) for exact parallel-narration bucketing
                if (compMatn.length >= 28) {
                    matnBuckets.getOrPut(compMatn) { ArrayList(2) }.add(i)
                }

                val tokens = ArabicNormalizer.extractContentTokens(compMatn)
                    .filter { w -> w.length >= 3 && w !in EXTRA_HADITH_STOPWORDS }
                    .distinct()
                val capped = if (tokens.size > 44) tokens.take(44) else tokens
                val tokenSet = capped.toSet()
                val stemSet = tokenSet.map { ArabicNormalizer.stemArabicToken(it) }.toSet()
                val conceptSet = ArabicNormalizer.expandSemanticConcepts(capped)

                itemTokens[i] = tokenSet
                itemStems[i] = stemSet
                itemConcepts[i] = conceptSet
                totalTokenCount += tokenSet.size

                for (t in tokenSet) {
                    postingsTemp.getOrPut(t) { ArrayList(4) }.add(i)
                }
            }

            val tokenPostings = HashMap<String, IntArray>(postingsTemp.size)
            val tokenIdf = HashMap<String, Double>(postingsTemp.size)
            for ((tok, list) in postingsTemp) {
                if (list.size in 2..MAX_POSTING_DF) {
                    tokenPostings[tok] = list.toIntArray()
                    // Smoothed BM25 IDF
                    tokenIdf[tok] = ln((n - list.size + 0.5) / (list.size + 0.5) + 1.0)
                }
            }

            val matnSigBuckets = HashMap<String, IntArray>(matnBuckets.size / 4)
            for ((sig, idxs) in matnBuckets) {
                if (idxs.size > 1) {
                    matnSigBuckets[sig] = idxs.toIntArray()
                }
            }

            val avgDocLen = if (n > 0) (totalTokenCount.toDouble() / n.toDouble()).coerceAtLeast(1.0) else 1.0
            val buildMs = System.currentTimeMillis() - t0
            val built = IndexData(
                items = items,
                byUid = byUid,
                matnSigBuckets = matnSigBuckets,
                tokenPostings = tokenPostings,
                tokenIdf = tokenIdf,
                itemTokens = itemTokens,
                itemStems = itemStems,
                itemConcepts = itemConcepts,
                itemNormMatn = itemNormMatn,
                avgDocLen = avgDocLen,
                buildTimeMs = buildMs
            )
            cachedIndex = built
            built
        }
    }

    suspend fun findRelated(hadith: Hadith, limit: Int = 12): List<RelatedHadithResult> = withContext(Dispatchers.Default) {
        val index = ensureIndex() ?: return@withContext emptyList()
        val myUid = hadith.uniqueId
        val myIdx = index.byUid[myUid]
        val myRawMatn = hadith.resolvedMatn ?: hadith.fullText
        val myNormMatn = myIdx?.let { index.itemNormMatn[it] } ?: ArabicNormalizer.normalizeForComparison(myRawMatn)
        val myTokens = myIdx?.let { index.itemTokens[it] }
            ?: ArabicNormalizer.extractContentTokens(myNormMatn)
                .filter { it.length >= 3 && it !in EXTRA_HADITH_STOPWORDS }
                .toSet()
        val myStems = myIdx?.let { index.itemStems[it] }
            ?: myTokens.map { ArabicNormalizer.stemArabicToken(it) }.toSet()
        val myConcepts = myIdx?.let { index.itemConcepts[it] }
            ?: ArabicNormalizer.expandSemanticConcepts(myTokens.toList())
        val myTopics = (hadith.topicIds?.takeIf { it.isNotEmpty() }
            ?: myIdx?.let { index.items[it].tids }
            ?: emptyList()).toSet()
        val myBigrams = extractBigrams(myNormMatn)

        // Step 1: Candidate retrieval via exact-matn bucket + top BM25-weighted IDF tokens
        val candidateScores = HashMap<Int, Double>(256)
        val parallelNarrationSet = HashSet<Int>(16)

        if (myNormMatn.length >= 28) {
            index.matnSigBuckets[myNormMatn]?.forEach { idx ->
                if (idx != myIdx && index.items[idx].safeUid != myUid) {
                    parallelNarrationSet.add(idx)
                    candidateScores[idx] = (candidateScores[idx] ?: 0.0) + 18.0
                }
            }
        }

        val queryTokensSorted = myTokens
            .mapNotNull { tok -> index.tokenIdf[tok]?.let { tok to it } }
            .sortedByDescending { it.second }
            .take(16)

        for ((tok, idf) in queryTokensSorted) {
            val posting = index.tokenPostings[tok] ?: continue
            for (candIdx in posting) {
                if (candIdx == myIdx) continue
                val docLen = index.itemTokens[candIdx].size.toDouble().coerceAtLeast(1.0)
                val bm25Term = idf * ((BM25_K1 + 1.0) / (1.0 + BM25_K1 * (1.0 - BM25_B + BM25_B * (docLen / index.avgDocLen))))
                candidateScores[candIdx] = (candidateScores[candIdx] ?: 0.0) + bm25Term
            }
        }

        // Seed topic peers only if lexical candidate pool is small
        if (candidateScores.size < limit * 2 && myTopics.isNotEmpty()) {
            for (i in index.items.indices) {
                if (i == myIdx) continue
                val it = index.items[i]
                if (it.tids.any { tid -> tid in myTopics }) {
                    candidateScores[i] = (candidateScores[i] ?: 0.0) + 2.0
                    if (candidateScores.size >= 160) break
                }
            }
        }

        if (candidateScores.isEmpty()) return@withContext emptyList()

        // Step 2: Re-rank top pool with multi-signal fusion & strict relation classification
        val topPool = candidateScores.entries
            .sortedByDescending { it.value }
            .take(200)

        val results = ArrayList<RelatedHadithResult>(topPool.size)
        val seenUids = HashSet<String>()
        seenUids.add(myUid)

        for ((candIdx, bm25Score) in topPool) {
            val cand = index.items[candIdx]
            val candUid = cand.safeUid
            if (candUid in seenUids) continue

            val candMatn = index.itemNormMatn[candIdx]
            val candTokens = index.itemTokens[candIdx]
            val candStems = index.itemStems[candIdx]
            val candConcepts = index.itemConcepts[candIdx]
            val candTopics = cand.tids.toSet()

            val sharedWords = myTokens.filter { it in candTokens }
            val sharedStems = myStems.filter { it in candStems }
            val sharedTopics = myTopics.filter { it in candTopics }
            val conceptOverlap = myConcepts.count { it in candTokens || it in candConcepts }
            val candBigrams = if (myBigrams.isNotEmpty() && sharedWords.size >= 2) {
                extractBigrams(candMatn)
            } else emptySet()
            val sharedBigrams = if (candBigrams.isEmpty()) 0 else myBigrams.count { it in candBigrams }

            val isExactMatn = candIdx in parallelNarrationSet
            val lexicalJaccard = jaccard(myTokens, candTokens)
            val stemJaccard = jaccard(myStems, candStems)
            val sameTopic = sharedTopics.isNotEmpty()
            val sameBook = cand.cid == hadith.collectionId && cand.bkey == hadith.bookNumber
            val diffCollection = cand.cid != hadith.collectionId

            val lenRatio = if (myNormMatn.isNotEmpty() && candMatn.isNotEmpty()) {
                minOf(myNormMatn.length, candMatn.length).toDouble() / maxOf(myNormMatn.length, candMatn.length).toDouble()
            } else 0.0

            // Drop pure coincidental or weak overlaps to raise precision and P@5/P@10
            if (!isExactMatn && sharedBigrams == 0 && sharedWords.size < 3 && !(sameTopic && conceptOverlap >= 2)) {
                continue
            }

            val rawScore = computeMultiSignalScore(
                isExactMatn = isExactMatn,
                lexicalJaccard = lexicalJaccard,
                stemJaccard = stemJaccard,
                sharedBigrams = sharedBigrams,
                sharedTopicsCount = sharedTopics.size,
                conceptOverlap = conceptOverlap,
                bm25Score = bm25Score,
                sameBook = sameBook
            )
            val rankScore = rawScore.toInt().coerceIn(0, 99)
            if (!isExactMatn && rankScore < MIN_SCORE_THRESHOLD) continue

            val (relType, reason) = classifyRelationStrict(
                isExactMatn = isExactMatn,
                differentCollection = diffCollection,
                lexicalJaccard = lexicalJaccard,
                stemJaccard = stemJaccard,
                sharedBigrams = sharedBigrams,
                conceptOverlap = conceptOverlap,
                sharedWordsCount = sharedWords.size,
                sameTopic = sameTopic,
                sameBook = sameBook,
                lengthRatio = lenRatio
            )

            seenUids.add(candUid)
            results.add(
                RelatedHadithResult(
                    hadith = cand.toHadith(),
                    collectionId = cand.cid,
                    collectionName = cand.cname,
                    bookName = cand.bname,
                    relationType = relType,
                    reasonAr = reason,
                    confidencePercent = rankScore,
                    sharedKeywords = sharedWords.take(5)
                )
            )
        }

        results.sortedWith(
            compareBy<RelatedHadithResult> { it.relationType.priority }
                .thenByDescending { it.confidencePercent }
                .thenByDescending { it.relationType == RelatedRelationType.PARALLEL_COLLECTION_NARRATION }
        ).take(limit)
    }

    private fun computeMultiSignalScore(
        isExactMatn: Boolean,
        lexicalJaccard: Double,
        stemJaccard: Double,
        sharedBigrams: Int,
        sharedTopicsCount: Int,
        conceptOverlap: Int,
        bm25Score: Double,
        sameBook: Boolean
    ): Double {
        if (isExactMatn) return 99.0
        var s = 0.0
        s += lexicalJaccard * 55.0
        s += stemJaccard * 26.0
        s += minOf(sharedBigrams, 5) * 8.0
        s += minOf(sharedTopicsCount, 3) * 14.0
        s += minOf(conceptOverlap, 4) * 5.5
        s += minOf(bm25Score, 26.0) * 1.1
        if (sameBook) s += 4.0
        return s.coerceAtMost(94.0)
    }

    private fun classifyRelationStrict(
        isExactMatn: Boolean,
        differentCollection: Boolean,
        lexicalJaccard: Double,
        stemJaccard: Double,
        sharedBigrams: Int,
        conceptOverlap: Int,
        sharedWordsCount: Int,
        sameTopic: Boolean,
        sameBook: Boolean,
        lengthRatio: Double = 0.0
    ): Pair<RelatedRelationType, String> {
        return when {
            isExactMatn -> {
                if (differentCollection) {
                    RelatedRelationType.PARALLEL_COLLECTION_NARRATION to "تطابق المتن المطبّع في مصنف آخر (رواية متوازية)."
                } else {
                    RelatedRelationType.OTHER_NARRATION to "تطابق المتن المطبّع داخل المصنف نفسه باختلاف الإسناد أو الموضع."
                }
            }
            // Strictly forbid labeling a hadith a parallel narration merely from shared keywords
            lexicalJaccard >= 0.88 && sharedBigrams >= 5 && lengthRatio >= 0.78 -> {
                if (differentCollection) {
                    RelatedRelationType.PARALLEL_COLLECTION_NARRATION to "شبه تطابق مرتفع للمتن (${(lexicalJaccard * 100).toInt()}%، $sharedBigrams ثنائية متطابقة) في مصنف آخر."
                } else {
                    RelatedRelationType.OTHER_NARRATION to "شبه تطابق مرتفع للمتن داخل المصنف نفسه مع فرق لفظي يسير."
                }
            }
            sharedBigrams >= 2 && lexicalJaccard >= 0.25 -> {
                RelatedRelationType.WORDING_SIMILARITY to "تقارب لفظي ($sharedWordsCount كلمة و$sharedBigrams ثنائية) — ليس رواية موازية مؤكدة."
            }
            conceptOverlap >= 2 || (stemJaccard >= 0.24 && sameTopic) -> {
                RelatedRelationType.MEANING_SIMILARITY to "تشابه في المعنى والمقصد بألفاظ مختلفة."
            }
            sameTopic && (sharedWordsCount >= 2 || conceptOverlap >= 1) -> {
                RelatedRelationType.TOPIC_SIMILARITY to "اشتراك في الموضوع نفسه مع تقاطع دلالي."
            }
            sameBook && sharedWordsCount >= 3 -> {
                RelatedRelationType.COMPLEMENTARY_MEANING to "حديث في الباب نفسه يكمّل فهم المسألة."
            }
            else -> {
                RelatedRelationType.COMPLEMENTARY_MEANING to "ارتباط دلالي مساعد."
            }
        }
    }

    private fun extractBigrams(normText: String): Set<String> {
        val words = normText.split(' ').filter { it.length >= 2 }.take(34)
        if (words.size < 2) return emptySet()
        val set = HashSet<String>(words.size)
        for (i in 0 until words.lastIndex) {
            set.add("${words[i]} ${words[i + 1]}")
        }
        return set
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.count { it in b }
        if (inter == 0) return 0.0
        val union = a.size + b.size - inter
        return inter.toDouble() / union.toDouble()
    }
}
