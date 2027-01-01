package com.example.mishkat.data.search

import android.content.Context
import android.util.Log
import com.example.mishkat.data.local.WirdPickResult
import com.example.mishkat.data.model.*
import com.example.mishkat.data.repository.HadithRepository
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackInputStream
import java.util.zip.GZIPInputStream
import kotlin.random.Random

class SearchEngine(private val context: Context) {
    private val gson = Gson()

    companion object {
        private val loadMutex = Mutex()
        private val indexMutex = Mutex()
        @Volatile private var catalog: List<CatalogItem>? = null
        @Volatile private var catalogByUid: Map<String, CatalogItem>? = null
        @Volatile private var catalogById: Map<String, CatalogItem>? = null
        @Volatile private var topics: List<TopicItem>? = null
        @Volatile private var narratorsIndex: List<NarratorIndexItem>? = null
        @Volatile private var searchIndex: FastSearchIndex? = null
        @Volatile private var lastRankedCache: CachedRankedSearch? = null

        internal fun clearSearchCacheForBenchmark() {
            searchIndex = null
            lastRankedCache = null
        }

        internal fun resetAllCachesForTests() {
            catalog = null
            catalogByUid = null
            catalogById = null
            topics = null
            narratorsIndex = null
            searchIndex = null
            lastRankedCache = null
        }

        private val ISNAD_END_REGEX = Regex(
            """(?:قَالَ|قَالَتْ|يَقُولُ|يَقُولَانِ|حَدَّثَ|أَخْبَرَ)?\s*(?:أَنَّ\s+)?(?:النَّبِيَّ|رَسُولَ\s+اللَّهِ|النبي|رسول\s+الله)\s*(?:ﷺ|صلى\s+الله\s+عليه\s+وسلم)?\s*(?:قَالَ|قَالَتْ|يَقُولُ)?\s*[:؛]?\s*""",
            setOf(RegexOption.IGNORE_CASE)
        )
        private val LEADING_ISNAD_PREFIX = Regex(
            """^\s*(?:حَدَّثَنَا|حَدَّثَنِي|أَخْبَرَنَا|أَخْبَرَنِي|سَمِعْتُ|حدثنا|حدثني|أخبرنا|أخبرني)""",
            setOf(RegexOption.IGNORE_CASE)
        )

        /**
         * Returns pure Matn text suitable for compact cards, skipping long leading isnad chains
         * like "حدثنا فلان عن فلان..." when matnAr is not cleanly separated.
         */
        fun extractPureMatn(hadith: Hadith): String =
            extractPureMatnText(hadith.resolvedMatn.orEmpty(), hadith.fullText)

        fun extractPureMatnText(matnCandidate: String, fullTextFallback: String): String {
            val base = matnCandidate.trim().ifBlank { fullTextFallback.trim() }
            if (base.isBlank()) return ""
            if (!LEADING_ISNAD_PREFIX.containsMatchIn(base)) return base
            val propMatch = ISNAD_END_REGEX.findAll(base).firstOrNull {
                it.range.first in 15..(base.length - 12).coerceAtLeast(15)
            }
            if (propMatch != null) {
                val tail = base.substring(propMatch.range.first).trim()
                if (tail.length >= 20) return tail
            }
            val quoteStart = base.indexOf('«').takeIf { it > 0 } ?: base.indexOf('"').takeIf { it > 0 }
            if (quoteStart != null && base.length - quoteStart >= 20) {
                return base.substring(quoteStart).trim()
            }
            val colonIdx = base.indexOf(':').takeIf { it in 12..(base.length - 20).coerceAtLeast(12) }
            if (colonIdx != null) {
                return base.substring(colonIdx + 1).trim()
            }
            return base
        }
    }

    internal val isCatalogLoaded: Boolean
        get() = catalog != null

    private class FastSearchIndex(
        val items: List<CatalogItem>,
        val tokenPostings: Map<String, IntArray>,
        val itemNormTxt: Array<String>,
        val itemNormMatn: Array<String>,
        val itemNormIsnad: Array<String>,
        val itemNormNar: Array<String>,
        val byNumber: Map<String, IntArray>,
        val buildMs: Long
    )

    private data class ScoredEntry(
        val itemIdx: Int,
        val score: Int,
        val matchType: String,
        val matchedTerms: List<String>
    )

    private class CachedRankedSearch(
        val itemsRef: List<CatalogItem>,
        val signature: String,
        val ranked: List<ScoredEntry>,
        val highlightTokens: List<String>,
        val suggestion: String?
    )

    private suspend fun ensureSearchIndex(allItems: List<CatalogItem>): FastSearchIndex = withContext(Dispatchers.Default) {
        searchIndex?.takeIf { it.items === allItems }?.let { return@withContext it }
        indexMutex.withLock {
            searchIndex?.takeIf { it.items === allItems }?.let { return@withContext it }
            val t0 = System.currentTimeMillis()
            val n = allItems.size
            val normTxt = Array(n) { "" }
            val normMatn = Array(n) { "" }
            val normIsnad = Array(n) { "" }
            val normNar = Array(n) { "" }
            val postingsTemp = HashMap<String, MutableList<Int>>(16_384)
            val numTemp = HashMap<String, MutableList<Int>>(8_192)

            for (i in 0 until n) {
                val it = allItems[i]
                val nTxt = ArabicNormalizer.normalize(it.txt)
                normTxt[i] = nTxt
                val nMatn = if (it.matn.isBlank() || it.matn == it.txt) nTxt else ArabicNormalizer.normalize(it.matn)
                normMatn[i] = nMatn
                normIsnad[i] = if (it.isnad.isBlank()) "" else ArabicNormalizer.normalize(it.isnad)
                normNar[i] = if (it.nar.isBlank()) "" else ArabicNormalizer.normalize(it.nar)

                val numKey = it.num.trim()
                if (numKey.isNotEmpty() && numKey.all { c -> c.isDigit() }) {
                    numTemp.getOrPut(numKey) { ArrayList(2) }.add(i)
                }

                // Index content tokens across matn/txt/narrator/isnad for sub-20ms candidate lookup
                val seen = HashSet<String>(32)
                fun indexText(s: String) {
                    var start = 0
                    val len = s.length
                    while (start < len) {
                        while (start < len && s[start] == ' ') start++
                        var end = start
                        while (end < len && s[end] != ' ') end++
                        val wLen = end - start
                        if (wLen >= 2) {
                            val tok = s.substring(start, end)
                            if (seen.add(tok)) {
                                postingsTemp.getOrPut(tok) { ArrayList(4) }.add(i)
                                if (tok.length > 4 && tok.startsWith("ال")) {
                                    val stripped = tok.substring(2)
                                    if (stripped.length >= 2 && seen.add(stripped)) {
                                        postingsTemp.getOrPut(stripped) { ArrayList(4) }.add(i)
                                    }
                                }
                            }
                        }
                        start = end + 1
                    }
                }
                indexText(nTxt)
                if (normNar[i].isNotEmpty()) indexText(normNar[i])
                if (normIsnad[i].isNotEmpty()) indexText(normIsnad[i])
            }

            val tokenPostings = HashMap<String, IntArray>(postingsTemp.size)
            for ((k, list) in postingsTemp) {
                tokenPostings[k] = list.toIntArray()
            }
            val byNumber = HashMap<String, IntArray>(numTemp.size)
            for ((k, list) in numTemp) {
                byNumber[k] = list.toIntArray()
            }
            val built = FastSearchIndex(
                items = allItems,
                tokenPostings = tokenPostings,
                itemNormTxt = normTxt,
                itemNormMatn = normMatn,
                itemNormIsnad = normIsnad,
                itemNormNar = normNar,
                byNumber = byNumber,
                buildMs = System.currentTimeMillis() - t0
            )
            searchIndex = built
            built
        }
    }

    suspend fun prewarmSearchIndex(): Long {
        val all = ensureCatalogLoaded()
        return ensureSearchIndex(all).buildMs
    }

    val dictionary = listOf(
        "النيات", "الصلاة", "الصيام", "الزكاة", "الصدقة", "الوضوء", "الإيمان",
        "التوحيد", "الجنة", "النار", "الاستغفار", "الوالدين", "الأخلاق", "الصبر", "التوبة",
        "القرآن", "العلم", "العمرة", "الحج", "القدسية", "الرحمة", "البر", "الأمانة",
        "الصدق", "الظلم", "الربا", "النكاح", "الدعاء", "الذكر", "الشفاعة", "الجار", "الغيبة"
    )

    suspend fun getTopics(): List<TopicItem> = withContext(Dispatchers.IO) {
        topics?.let { return@withContext it }
        loadMutex.withLock {
            topics?.let { return@withContext it }
            val loaded: List<TopicItem> = try {
                val json = context.assets.open("data/topics.json").bufferedReader().use { it.readText() }
                val type = object : TypeToken<List<TopicItem>>() {}.type
                gson.fromJson<List<TopicItem>>(json, type)?.filter { it.hadithCount > 0 } ?: emptyList()
            } catch (e: Exception) {
                Log.e("SearchEngine", "Failed to load topics.json", e)
                emptyList()
            }
            topics = loaded
            loaded
        }
    }

    suspend fun getEncyclopediaCategories(): List<EncyclopediaCategory> = withContext(Dispatchers.Default) {
        val list = getTopics()
        list.groupBy { it.categoryId.ifBlank { it.category } }
            .map { (catId, items) ->
                val title = items.firstOrNull()?.category?.ifBlank { "تصنيفات عامة" } ?: "تصنيفات عامة"
                val uniqueCount = items.flatMap { it.hadithIds }.toHashSet().size
                EncyclopediaCategory(
                    id = catId,
                    title = title,
                    topics = items,
                    totalUniqueCount = uniqueCount
                )
            }
    }

    private fun openCatalogAssetStream(): InputStream {
        // AGP automatically strips `.gz` and decompresses `assets/*.gz` -> `data/catalog.json`
        // during packaging; support both `data/catalog.json` and `data/catalog.json.gz` (gzip or raw).
        val rawStream = try {
            context.assets.open("data/catalog.json")
        } catch (_: Exception) {
            context.assets.open("data/catalog.json.gz")
        }
        val buffered = BufferedInputStream(rawStream, 65536)
        val pushback = PushbackInputStream(buffered, 2)
        val magic = ByteArray(2)
        val read = pushback.read(magic)
        if (read > 0) {
            pushback.unread(magic, 0, read)
        }
        return if (read == 2 && magic[0] == 0x1f.toByte() && magic[1] == 0x8b.toByte()) {
            GZIPInputStream(pushback, 65536)
        } else {
            pushback
        }
    }

    private fun readStringOrNull(jr: JsonReader): String {
        return if (jr.peek() == JsonToken.NULL) {
            jr.nextNull()
            ""
        } else {
            jr.nextString()
        }
    }

    private fun readCatalogItemStreaming(
        jr: JsonReader,
        intern: (String) -> String
    ): CatalogItem {
        var uid = ""
        var id = ""
        var cid = ""
        var cname = ""
        var bkey = ""
        var bname = ""
        var ref = ""
        var num = ""
        var nar = ""
        var txt = ""
        var isnad = ""
        var matn = ""
        var close = ""
        var norm = ""
        var grd = ""
        var enc = ""
        var page = ""
        var idx = 0
        var tids: List<String> = emptyList()

        jr.beginObject()
        while (jr.hasNext()) {
            when (jr.nextName()) {
                "uid" -> uid = readStringOrNull(jr)
                "id" -> id = readStringOrNull(jr)
                "cid" -> cid = intern(readStringOrNull(jr))
                "cname" -> cname = intern(readStringOrNull(jr))
                "bkey" -> bkey = intern(readStringOrNull(jr))
                "bname" -> bname = intern(readStringOrNull(jr))
                "ref" -> ref = readStringOrNull(jr)
                "num" -> num = readStringOrNull(jr)
                "nar" -> nar = intern(readStringOrNull(jr))
                "txt" -> txt = readStringOrNull(jr)
                "isnad" -> isnad = readStringOrNull(jr)
                "matn" -> matn = readStringOrNull(jr)
                "close" -> close = readStringOrNull(jr)
                "norm" -> norm = readStringOrNull(jr)
                "grd" -> grd = intern(readStringOrNull(jr))
                "enc" -> enc = readStringOrNull(jr)
                "page" -> page = intern(readStringOrNull(jr))
                "idx" -> {
                    idx = if (jr.peek() == JsonToken.NULL) {
                        jr.nextNull()
                        0
                    } else {
                        jr.nextInt()
                    }
                }
                "tids" -> {
                    if (jr.peek() == JsonToken.NULL) {
                        jr.nextNull()
                    } else {
                        val list = ArrayList<String>(4)
                        jr.beginArray()
                        while (jr.hasNext()) {
                            if (jr.peek() == JsonToken.NULL) {
                                jr.nextNull()
                            } else {
                                val t = jr.nextString()
                                if (t.isNotEmpty()) list.add(intern(t))
                            }
                        }
                        jr.endArray()
                        if (list.isNotEmpty()) tids = list
                    }
                }
                else -> jr.skipValue()
            }
        }
        jr.endObject()

        val sharedMatn = if (matn == txt) txt else matn
        val sharedRef = if (ref == id) id else ref
        return CatalogItem(
            uid = uid,
            id = id,
            cid = cid,
            cname = cname,
            bkey = bkey,
            bname = bname,
            ref = sharedRef,
            num = num,
            nar = nar,
            txt = txt,
            isnad = isnad,
            matn = sharedMatn,
            close = close,
            norm = norm,
            grd = grd,
            enc = enc,
            page = page,
            idx = idx,
            tids = tids
        )
    }

    private suspend fun ensureCatalogLoaded(): List<CatalogItem> = withContext(Dispatchers.IO) {
        catalog?.let { return@withContext it }
        loadMutex.withLock {
            catalog?.let { return@withContext it }
            val loaded: List<CatalogItem> = try {
                val pool = HashMap<String, String>(4096)
                val intern: (String) -> String = { value ->
                    if (value.isEmpty()) "" else pool.getOrPut(value) { value }
                }

                val items = openCatalogAssetStream().use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8), 65536).use { reader ->
                        JsonReader(reader).use { jr ->
                            val list = ArrayList<CatalogItem>(47_500)
                            jr.beginArray()
                            while (jr.hasNext()) {
                                list.add(readCatalogItemStreaming(jr, intern))
                            }
                            jr.endArray()
                            list
                        }
                    }
                }
                if (items.isNotEmpty()) {
                    val byUid = items.associateBy { it.safeUid }
                    val byId = items.associateBy { it.id }
                    catalog = items
                    catalogByUid = byUid
                    catalogById = byId
                }
                items
            } catch (oom: OutOfMemoryError) {
                catalog = null
                catalogByUid = null
                catalogById = null
                Log.e("SearchEngine", "Out of memory while loading/indexing full catalog", oom)
                System.gc()
                emptyList()
            } catch (e: Exception) {
                Log.e("SearchEngine", "Failed to load catalog", e)
                emptyList()
            }
            loaded
        }
    }

    fun normalizeArabic(text: String?): String = ArabicNormalizer.normalize(text)

    private suspend fun findHadithInPageAssetByUid(
        uid: String,
        repository: HadithRepository
    ): Pair<Hadith, String>? {
        val parts = uid.split(':')
        if (parts.size != 4) return null
        val cid = parts[0]
        val bkey = parts[1]
        val page = parts[2]
        val idxHint = parts[3].toIntOrNull()
        if (cid.isBlank() || bkey.isBlank() || page.isBlank()) return null

        return try {
            val assetPath = "data/collections/$cid/pages/$bkey/$page.json"
            val pageList: List<Hadith> = context.assets.open(assetPath).bufferedReader().use { reader ->
                val type = object : TypeToken<List<Hadith>>() {}.type
                gson.fromJson(reader, type) ?: emptyList()
            }
            val matched = idxHint?.let { pageList.getOrNull(it) }?.takeIf { it.uniqueId == uid }
                ?: pageList.firstOrNull { it.uniqueId == uid }
                ?: return null
            val colName = runCatching {
                repository.getManifest().collections.firstOrNull { it.id == cid }?.displayName
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: cid
            Pair(matched, colName)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getHadithByUid(
        uidOrId: String,
        repository: HadithRepository = HadithRepository(context)
    ): Pair<Hadith, String>? = withContext(Dispatchers.IO) {
        if (uidOrId.isBlank()) return@withContext null

        val uidMap = catalogByUid
        val idMap = catalogById
        if (uidMap != null || idMap != null) {
            val inMemory = uidMap?.get(uidOrId) ?: idMap?.get(uidOrId)
            if (inMemory != null) return@withContext Pair(inMemory.toHadith(), inMemory.cname)
        }

        // Fast O(1) asset lookup for standard `cid:bkey:page:idx` UIDs without decompressing catalog.json
        findHadithInPageAssetByUid(uidOrId, repository)?.let { return@withContext it }

        ensureCatalogLoaded()
        val item = catalogByUid?.get(uidOrId) ?: catalogById?.get(uidOrId) ?: return@withContext null
        Pair(item.toHadith(), item.cname)
    }

    suspend fun getCatalogItemByUid(uidOrId: String): CatalogItem? = withContext(Dispatchers.IO) {
        ensureCatalogLoaded()
        catalogByUid?.get(uidOrId) ?: catalogById?.get(uidOrId)
    }

    suspend fun search(
        rawQuery: String,
        collectionFilter: String? = null,
        qudsiOnly: Boolean = false,
        gradeFilter: String? = null,
        topicFilter: String? = null,
        narratorFilter: String? = null,
        withinQuery: String? = null,
        limit: Int = 40,
        offset: Int = 0,
        searchScope: String = "all",
        sortMode: String = "relevance",
        gradesMap: Map<String, com.example.mishkat.data.grades.HadithGradeEntry> = emptyMap()
    ): SearchResponse = withContext(Dispatchers.Default) {
        val totalStart = System.currentTimeMillis()
        val allItems = ensureCatalogLoaded()
        val queryNorm = ArabicNormalizer.normalize(rawQuery)
        val safeLimit = limit.coerceIn(1, 200)
        val safeOffset = offset.coerceAtLeast(0)

        if (queryNorm.isBlank()) {
            if (gradeFilter.isNullOrBlank()) {
                return@withContext SearchResponse(emptyList(), 0, null, emptyList(), 0L, 0L, 0L, offset)
            }
            val withinNorm = ArabicNormalizer.normalize(withinQuery)
            val withinTokens = if (withinNorm.isNotBlank()) ArabicNormalizer.extractContentTokens(withinNorm) else emptyList()
            val narratorFilterNorm = ArabicNormalizer.normalize(narratorFilter)
            val canonicalFilterNorm = if (narratorFilterNorm.isNotBlank()) {
                NarratorNormalizer.canonicalizeArabicNarrator(narratorFilter.orEmpty())
                    ?.let { ArabicNormalizer.normalize(it) }
                    ?: narratorFilterNorm
            } else ""

            val matched = ArrayList<CatalogItem>()
            for (item in allItems) {
                if (!collectionFilter.isNullOrBlank() && item.cid != collectionFilter) continue
                if (qudsiOnly && item.cid != "qudsi40" &&
                    !item.txt.contains("قال الله") &&
                    !item.txt.contains("يقول الله") &&
                    "qudsi" !in item.tids
                ) continue
                if (!topicFilter.isNullOrBlank() && topicFilter !in item.tids) continue
                val gEntry = gradesMap[item.safeUid]
                if (!com.example.mishkat.data.grades.HadithGradeFilters.matches(gradeFilter, gEntry, item.grd)) continue

                val normContent = item.norm
                if (narratorFilterNorm.isNotBlank()) {
                    val canonicalNar = resolveCanonicalArabicNarrator(item)?.let { ArabicNormalizer.normalize(it) }.orEmpty()
                    if (!normContent.contains(narratorFilterNorm) &&
                        !canonicalNar.contains(narratorFilterNorm) &&
                        !canonicalNar.contains(canonicalFilterNorm)
                    ) continue
                }
                if (withinTokens.isNotEmpty() && !withinTokens.all { containsWholeOrStem(normContent, it) }) {
                    continue
                }
                matched.add(item)
            }
            val dedupBase = matched.distinctBy { it.safeUid }
            val dedup = when (sortMode) {
                "number" -> dedupBase.sortedWith(
                    compareBy<CatalogItem>(
                        { it.num.filter { ch -> ch.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE },
                        { it.cid }
                    )
                )
                "collection" -> dedupBase.sortedWith(
                    compareBy<CatalogItem>(
                        { it.cname },
                        { it.num.filter { ch -> ch.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE }
                    )
                )
                else -> dedupBase
            }
            val label = com.example.mishkat.data.grades.HadithGradeFilters.labelForKey(gradeFilter)
            val pageSlice = dedup.drop(safeOffset).take(safeLimit).map { item ->
                SearchResult(
                    hadith = item.toHadith(),
                    collectionId = item.cid,
                    collectionName = item.cname,
                    bookName = item.bname,
                    matchType = "تصفية: $label",
                    relevanceScore = 100,
                    matchedTerms = emptyList()
                )
            }
            return@withContext SearchResponse(
                results = pageSlice,
                totalMatches = dedup.size,
                spellingSuggestion = null,
                queryTokensForHighlight = emptyList(),
                searchDurationMs = System.currentTimeMillis() - totalStart,
                fetchDurationMs = 0L,
                rankDurationMs = 0L,
                offset = safeOffset
            )
        }
        val signature = listOf(
            queryNorm,
            collectionFilter.orEmpty(),
            qudsiOnly.toString(),
            gradeFilter.orEmpty(),
            topicFilter.orEmpty(),
            narratorFilter.orEmpty().trim(),
            withinQuery.orEmpty().trim(),
            searchScope,
            sortMode
        ).joinToString("|")

        // Fast pagination hit: reuse cached ranked UIDs/scores ONLY when catalog reference matches
        val cached = lastRankedCache
        if (cached != null && cached.itemsRef === allItems && cached.signature == signature) {
            val rankStart = System.currentTimeMillis()
            val pageSlice = cached.ranked.drop(safeOffset).take(safeLimit).map { entry ->
                val item = allItems[entry.itemIdx]
                SearchResult(
                    hadith = item.toHadith(),
                    collectionId = item.cid,
                    collectionName = item.cname,
                    bookName = item.bname,
                    matchType = entry.matchType,
                    relevanceScore = entry.score,
                    matchedTerms = entry.matchedTerms
                )
            }
            val rankMs = System.currentTimeMillis() - rankStart
            return@withContext SearchResponse(
                results = pageSlice,
                totalMatches = cached.ranked.size,
                spellingSuggestion = cached.suggestion,
                queryTokensForHighlight = cached.highlightTokens,
                searchDurationMs = System.currentTimeMillis() - totalStart,
                fetchDurationMs = 0L,
                rankDurationMs = rankMs,
                offset = safeOffset
            )
        }

        val idxData = ensureSearchIndex(allItems)
        val fetchStart = System.currentTimeMillis()

        val withinNorm = ArabicNormalizer.normalize(withinQuery)
        val withinTokens = if (withinNorm.isNotBlank()) ArabicNormalizer.extractContentTokens(withinNorm) else emptyList()
        val narratorFilterNorm = ArabicNormalizer.normalize(narratorFilter)

        val coreWords = ArabicNormalizer.extractContentTokens(queryNorm)
        val coreStems = coreWords.map { ArabicNormalizer.stemArabicToken(it) }.distinct()
        val semanticConcepts = if (searchScope == "all" || searchScope == "matn") {
            ArabicNormalizer.expandSemanticConcepts(coreWords)
        } else {
            emptyList()
        }

        val trimmedRaw = rawQuery.trim()
        val isNumericQuery = trimmedRaw.all { it.isDigit() }
        val prefilterTokens = (coreWords + coreStems + semanticConcepts).distinct().filter { it.length >= 2 }

        // Indexed candidate retrieval (avoids scanning all 47,159 items on every query)
        val candidateIndices: IntArray = when {
            isNumericQuery -> {
                idxData.byNumber[trimmedRaw] ?: IntArray(0)
            }
            searchScope == "narrator" || searchScope == "isnad" -> {
                val queryToks = queryNorm.split(' ').filter { it.length >= 2 }
                val smallestPosting = queryToks
                    .mapNotNull { t -> idxData.tokenPostings[t] ?: idxData.tokenPostings[t.removePrefix("ال")] }
                    .minByOrNull { it.size }
                smallestPosting ?: IntArray(allItems.size) { it }
            }
            else -> {
                // Union postings for core words (intersecting when multi-word all-exact helps, else unioning)
                val corePostings = coreWords.mapNotNull { w ->
                    idxData.tokenPostings[w] ?: idxData.tokenPostings[w.removePrefix("ال")]
                }
                if (corePostings.isNotEmpty() && coreWords.size >= 2) {
                    val ordered = corePostings.sortedBy { it.size }
                    val candidateSet = HashSet<Int>(minOf(ordered.first().size, 8192))
                    // First seed smallest posting; fall back to union with concepts if few matches
                    for (i in ordered.first()) candidateSet.add(i)
                    if (candidateSet.size < 40) {
                        for (p in ordered.drop(1)) {
                            for (i in p) {
                                candidateSet.add(i)
                                if (candidateSet.size >= 8192) break
                            }
                            if (candidateSet.size >= 8192) break
                        }
                    }
                    candidateSet.toIntArray()
                } else {
                    val seen = HashSet<Int>(512)
                    val allQueryToks = (queryNorm.split(' ') + coreWords + semanticConcepts)
                        .filter { it.length >= 2 }
                        .distinct()
                    for (t in allQueryToks) {
                        val posting = idxData.tokenPostings[t] ?: idxData.tokenPostings[t.removePrefix("ال")] ?: continue
                        for (i in posting) seen.add(i)
                    }
                    seen.toIntArray()
                }
            }
        }

        val fetchMs = System.currentTimeMillis() - fetchStart
        val rankStart = System.currentTimeMillis()

        val scoredEntries = ArrayList<ScoredEntry>(minOf(candidateIndices.size, 1024))
        val canonicalFilterNorm = if (narratorFilterNorm.isNotBlank()) {
            NarratorNormalizer.canonicalizeArabicNarrator(narratorFilter.orEmpty())
                ?.let { ArabicNormalizer.normalize(it) }
                ?: narratorFilterNorm
        } else ""
        val canonicalQueryNorm = if (searchScope == "narrator") {
            NarratorNormalizer.cleanDisplayNarrator(trimmedRaw)
                ?.let { ArabicNormalizer.normalize(it) }
                ?: queryNorm
        } else ""

        for (itemIdx in candidateIndices) {
            val item = allItems[itemIdx]
            if (!collectionFilter.isNullOrBlank() && item.cid != collectionFilter) continue
            if (qudsiOnly && item.cid != "qudsi40" &&
                !item.txt.contains("قال الله") &&
                !item.txt.contains("يقول الله") &&
                "qudsi" !in item.tids
            ) continue
            if (!gradeFilter.isNullOrBlank() &&
                !com.example.mishkat.data.grades.HadithGradeFilters.matches(
                    gradeFilter,
                    gradesMap[item.safeUid],
                    item.grd
                )
            ) continue
            if (!topicFilter.isNullOrBlank() && topicFilter !in item.tids) continue

            val normContent = item.norm
            if (narratorFilterNorm.isNotBlank()) {
                val canonicalNar = resolveCanonicalArabicNarrator(item)?.let { ArabicNormalizer.normalize(it) }.orEmpty()
                if (!normContent.contains(narratorFilterNorm) &&
                    !canonicalNar.contains(narratorFilterNorm) &&
                    !canonicalNar.contains(canonicalFilterNorm)
                ) continue
            }

            if (withinTokens.isNotEmpty() && !withinTokens.all { containsWholeOrStem(normContent, it) }) {
                continue
            }

            val numericHit = isNumericQuery && item.num.trim() == trimmedRaw
            var score = 0
            var matchLabel = ""
            val matchedForHighlight = mutableListOf<String>()

            if (searchScope == "narrator") {
                val canonicalNar = resolveCanonicalArabicNarrator(item)?.let { ArabicNormalizer.normalize(it) }.orEmpty()
                val rawNarNorm = idxData.itemNormNar[itemIdx]
                val isnadNorm = idxData.itemNormIsnad[itemIdx]
                when {
                    canonicalNar.contains(canonicalQueryNorm) || canonicalNar.contains(queryNorm) || rawNarNorm.contains(queryNorm) -> {
                        score = 1100
                        matchLabel = "تطابق في الراوي"
                        matchedForHighlight.addAll(coreWords)
                    }
                    isnadNorm.contains(queryNorm) -> {
                        score = 920
                        matchLabel = "تطابق في إسناد الراوي"
                        matchedForHighlight.addAll(coreWords)
                    }
                    coreWords.size >= 2 && coreWords.all { canonicalNar.contains(it) || isnadNorm.contains(it) } -> {
                        score = 780
                        matchLabel = "تطابق جزئي للراوي"
                        matchedForHighlight.addAll(coreWords)
                    }
                }
            } else if (searchScope == "isnad") {
                val isnadNorm = idxData.itemNormIsnad[itemIdx].ifBlank { idxData.itemNormTxt[itemIdx].take(180) }
                when {
                    isnadNorm.contains(queryNorm) -> {
                        score = 1080
                        matchLabel = "تطابق في السند"
                        matchedForHighlight.addAll(coreWords)
                    }
                    coreWords.isNotEmpty() && coreWords.all { containsWholeOrStem(isnadNorm, it) } -> {
                        score = 820
                        matchLabel = "تطابق كلمات السند"
                        matchedForHighlight.addAll(coreWords)
                    }
                }
            } else {
                // "all" or "matn" using pre-normalized strings (zero repeat normalization in loop)
                if (!numericHit && !normContent.contains(queryNorm)) {
                    var anyToken = false
                    for (tok in prefilterTokens) {
                        if (normContent.contains(tok)) {
                            anyToken = true
                            break
                        }
                    }
                    if (!anyToken) continue
                }

                val normTxtOnly = if (searchScope == "matn") idxData.itemNormMatn[itemIdx] else idxData.itemNormTxt[itemIdx]
                val normNar = idxData.itemNormNar[itemIdx]

                if (numericHit) {
                    score = 1200
                    matchLabel = "تطابق رقم الحديث"
                    matchedForHighlight.add(trimmedRaw)
                } else if (normTxtOnly.contains(queryNorm)) {
                    score = 1050
                    matchLabel = if (searchScope == "matn") "تطابق في المتن" else "تطابق نصي مباشر"
                    matchedForHighlight.addAll(coreWords)
                } else if (searchScope != "matn" && (normNar.contains(queryNorm) || item.bname.contains(trimmedRaw) || item.cname.contains(trimmedRaw) || item.ref.contains(trimmedRaw))) {
                    score = 980
                    matchLabel = "تطابق في المصدر أو الراوي"
                    matchedForHighlight.addAll(coreWords)
                } else if (coreWords.size >= 2 && coreWords.all { containsWord(normTxtOnly, it) || (searchScope == "all" && containsWord(normContent, it)) }) {
                    val exactWordsInText = coreWords.count { containsWord(normTxtOnly, it) }
                    score = 800 + exactWordsInText * 25
                    matchLabel = "تطابق الكلمات"
                    matchedForHighlight.addAll(coreWords)
                } else {
                    val targetForWords = if (searchScope == "matn") normTxtOnly else normContent
                    val directWordHits = coreWords.filter { containsWord(targetForWords, it) }
                    val stemHits = if (directWordHits.size < coreWords.size) {
                        coreStems.filter { stem -> containsStemToken(targetForWords, stem) }
                    } else {
                        emptyList()
                    }
                    val requiredThreshold = if (coreWords.size <= 2) coreWords.size else (coreWords.size + 1) / 2
                    val effectiveHits = maxOf(directWordHits.size, stemHits.size)

                    if (effectiveHits >= requiredThreshold && effectiveHits > 0) {
                        score = 520 + directWordHits.size * 55 + stemHits.size * 25
                        matchLabel = if (directWordHits.size == coreWords.size) "تطابق نصي" else "تطابق جزئي وصرفي"
                        matchedForHighlight.addAll(directWordHits)
                    } else if (semanticConcepts.isNotEmpty()) {
                        val conceptHits = semanticConcepts.filter { containsWord(normTxtOnly, it) }
                        if (conceptHits.isNotEmpty()) {
                            score = 260 + minOf(conceptHits.size, 4) * 35
                            matchLabel = "تطابق معنوي ودلالي"
                            matchedForHighlight.addAll(conceptHits.take(4))
                        }
                    }
                }
            }

            if (score > 0) {
                if (item.cid == "bukhari" || item.cid == "muslim") score += 12
                scoredEntries.add(ScoredEntry(itemIdx, score, matchLabel, matchedForHighlight.distinct()))
            }
        }

        val sorted = when (sortMode) {
            "number" -> scoredEntries.sortedWith(
                compareBy<ScoredEntry> {
                    allItems[it.itemIdx].num.filter { c -> c.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE
                }.thenBy { allItems[it.itemIdx].safeUid }
            )
            "collection" -> scoredEntries.sortedWith(
                compareBy<ScoredEntry> { allItems[it.itemIdx].cname }
                    .thenByDescending { it.score }
                    .thenBy { allItems[it.itemIdx].safeUid }
            )
            else -> scoredEntries.sortedWith(
                compareByDescending<ScoredEntry> { it.score }
                    .thenBy { allItems[it.itemIdx].safeUid }
            )
        }

        val deduplicated = sorted.distinctBy { allItems[it.itemIdx].safeUid }

        var suggestion: String? = null
        if (deduplicated.none { it.score >= 750 }) {
            for (w in coreWords) {
                val candidate = dictionary.firstOrNull { dictWord ->
                    val normDict = ArabicNormalizer.normalize(dictWord)
                    w != normDict && levenshtein(w, normDict) in 1..2
                }
                if (candidate != null) {
                    suggestion = candidate
                    break
                }
            }
        }

        val highlightToks = (coreWords + semanticConcepts.take(5)).distinct()
        lastRankedCache = CachedRankedSearch(allItems, signature, deduplicated, highlightToks, suggestion)

        // Materialize Hadith objects ONLY for the requested page slice
        val pageSlice = deduplicated.drop(safeOffset).take(safeLimit).map { entry ->
            val item = allItems[entry.itemIdx]
            SearchResult(
                hadith = item.toHadith(),
                collectionId = item.cid,
                collectionName = item.cname,
                bookName = item.bname,
                matchType = entry.matchType,
                relevanceScore = entry.score,
                matchedTerms = entry.matchedTerms
            )
        }
        val rankMs = System.currentTimeMillis() - rankStart

        SearchResponse(
            results = pageSlice,
            totalMatches = deduplicated.size,
            spellingSuggestion = suggestion,
            queryTokensForHighlight = highlightToks,
            searchDurationMs = System.currentTimeMillis() - totalStart,
            fetchDurationMs = fetchMs,
            rankDurationMs = rankMs,
            offset = safeOffset
        )
    }

    private fun containsWord(normText: String, word: String): Boolean {
        if (word.isBlank()) return false
        var idx = normText.indexOf(word)
        while (idx >= 0) {
            val leftOk = idx == 0 || normText[idx - 1] == ' '
            val end = idx + word.length
            val rightOk = end == normText.length || normText[end] == ' '
            if (leftOk && rightOk) return true
            idx = normText.indexOf(word, idx + 1)
        }
        return false
    }

    private fun containsStemToken(normText: String, stem: String): Boolean {
        if (stem.length < 3) return false
        var idx = normText.indexOf(stem)
        while (idx >= 0) {
            val leftOk = idx == 0 || normText[idx - 1] == ' ' || (idx >= 2 && normText.substring(idx - 2, idx) == "ال")
            if (leftOk) return true
            idx = normText.indexOf(stem, idx + 1)
        }
        return false
    }

    private fun containsWholeOrStem(normText: String, token: String): Boolean {
        return containsWord(normText, token) || containsStemToken(normText, ArabicNormalizer.stemArabicToken(token))
    }

    suspend fun getLiveSuggestions(prefixRaw: String): List<String> = withContext(Dispatchers.Default) {
        val q = ArabicNormalizer.normalize(prefixRaw)
        if (q.length < 2) return@withContext emptyList()
        val topicTitles = getTopics().map { it.title }
        val pool = (dictionary + topicTitles).distinct()
        pool.filter {
            val n = ArabicNormalizer.normalize(it)
            n.contains(q)
        }.take(6)
    }

    suspend fun getTopicHadiths(
        topicId: String,
        collectionFilter: String? = null,
        queryFilter: String? = null
    ): List<TopicHadithItem> = withContext(Dispatchers.Default) {
        val topic = getTopics().find { it.id == topicId } ?: return@withContext emptyList()
        ensureCatalogLoaded()
        val uidMap = catalogByUid ?: return@withContext emptyList()
        val queryNorm = ArabicNormalizer.normalize(queryFilter)
        val qTokens = if (queryNorm.isNotBlank()) ArabicNormalizer.extractContentTokens(queryNorm) else emptyList()

        val result = ArrayList<TopicHadithItem>(topic.hadithIds.size)
        for (uid in topic.hadithIds) {
            val item = uidMap[uid] ?: continue
            if (!collectionFilter.isNullOrBlank() && item.cid != collectionFilter) continue
            if (qTokens.isNotEmpty() && !qTokens.all { containsWholeOrStem(item.norm, it) }) continue
            result.add(
                TopicHadithItem(
                    hadith = item.toHadith(),
                    collectionId = item.cid,
                    collectionName = item.cname,
                    bookName = item.bname
                )
            )
        }
        result
    }

    internal suspend fun getAllCatalogItemsForAudit(): List<CatalogItem> = ensureCatalogLoaded()

    suspend fun getRelatedHadithsEnhanced(hadith: Hadith, limit: Int = 12): List<RelatedHadithResult> {
        return RelatedHadithsEngine(this).findRelated(hadith, limit = limit)
    }

    suspend fun getRelatedHadiths(hadith: Hadith, limit: Int = 4): List<TopicHadithItem> = withContext(Dispatchers.Default) {
        val all = ensureCatalogLoaded()
        val myUid = hadith.uniqueId
        val myTopics = hadith.topicIds?.takeIf { it.isNotEmpty() }
            ?: catalogByUid?.get(myUid)?.tids.orEmpty()
        if (myTopics.isEmpty()) return@withContext emptyList()
        val myTopicSet = myTopics.toSet()

        all.asSequence()
            .filter { it.safeUid != myUid && it.tids.any { tid -> tid in myTopicSet } }
            .sortedByDescending { item -> item.tids.count { it in myTopicSet } }
            .take(limit)
            .map {
                TopicHadithItem(
                    hadith = it.toHadith(),
                    collectionId = it.cid,
                    collectionName = it.cname,
                    bookName = it.bname
                )
            }
            .toList()
    }

    suspend fun getTopicsForHadith(hadith: Hadith): List<TopicItem> = withContext(Dispatchers.Default) {
        val allTopics = getTopics()
        val uid = hadith.uniqueId
        val tids = hadith.topicIds?.takeIf { it.isNotEmpty() }?.toSet()
            ?: catalogByUid?.get(uid)?.tids?.toSet()
            ?: emptySet()
        if (tids.isNotEmpty()) {
            allTopics.filter { it.id in tids }
        } else {
            allTopics.filter { uid in it.hadithIds }
        }
    }

    suspend fun getQudsiHadiths(
        collectionFilter: String? = null,
        queryFilter: String? = null
    ): List<TopicHadithItem> = withContext(Dispatchers.Default) {
        val allItems = ensureCatalogLoaded()
        val queryNorm = ArabicNormalizer.normalize(queryFilter)
        val qTokens = if (queryNorm.isNotBlank()) ArabicNormalizer.extractContentTokens(queryNorm) else emptyList()

        val result = ArrayList<TopicHadithItem>(280)
        for (item in allItems) {
            val isQudsi = item.cid == "qudsi40" ||
                "qudsi" in item.tids ||
                item.txt.contains("قال الله") ||
                item.txt.contains("يقول الله")
            if (!isQudsi) continue
            if (!collectionFilter.isNullOrBlank() && item.cid != collectionFilter) continue
            if (qTokens.isNotEmpty() && !qTokens.all { containsWholeOrStem(item.norm, it) }) continue
            result.add(
                TopicHadithItem(
                    hadith = item.toHadith(),
                    collectionId = item.cid,
                    collectionName = item.cname,
                    bookName = item.bname
                )
            )
        }
        result.distinctBy { it.hadith.uniqueId }
    }

    suspend fun getDailyHadith(
        repository: HadithRepository = HadithRepository(context)
    ): Pair<Hadith, String> = withContext(Dispatchers.IO) {
        val cal = java.util.Calendar.getInstance()
        val dayOfYear = cal.get(java.util.Calendar.DAY_OF_YEAR)
        val year = cal.get(java.util.Calendar.YEAR)
        val daySeed = ((year * 367 + dayOfYear * 31) and 0x7FFFFFFF)

        val cached = catalog
        if (!cached.isNullOrEmpty()) {
            val selected = cached[daySeed % cached.size]
            return@withContext Pair(selected.toHadith(), selected.cname)
        }

        // O(1) deterministic daily pick from manifest -> collection index -> single page JSON (<1 MB RAM at startup)
        try {
            val manifest = repository.getManifest()
            val cols = manifest.collections.filter { it.hadithCount > 0 }.ifEmpty { manifest.collections }
            if (cols.isNotEmpty()) {
                val totalCount = cols.sumOf { it.hadithCount.coerceAtLeast(1) }.coerceAtLeast(1)
                var remaining = daySeed % totalCount
                var chosenCol = cols.first()
                for (col in cols) {
                    val cCount = col.hadithCount.coerceAtLeast(1)
                    if (remaining < cCount) {
                        chosenCol = col
                        break
                    }
                    remaining -= cCount
                }

                val detail = repository.getCollectionDetail(chosenCol.id)
                val books = detail.books.filter { it.pages.isNotEmpty() }
                if (books.isNotEmpty()) {
                    var bookOffset = remaining
                    var chosenBook = books.first()
                    for (book in books) {
                        val bCount = book.hadithCount.coerceAtLeast(1)
                        if (bookOffset < bCount) {
                            chosenBook = book
                            break
                        }
                        bookOffset -= bCount
                    }
                    val totalBookHadiths = chosenBook.hadithCount.coerceAtLeast(chosenBook.pages.size)
                    val pageIdx = ((bookOffset.toLong() * chosenBook.pages.size) / totalBookHadiths)
                        .toInt()
                        .coerceIn(0, chosenBook.pages.lastIndex)
                    val pagePath = chosenBook.pages[pageIdx]
                    val pageHadiths = repository.getPageHadiths(pagePath)
                    if (pageHadiths.isNotEmpty()) {
                        val picked = pageHadiths[daySeed % pageHadiths.size]
                        return@withContext Pair(picked, chosenCol.displayName)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("SearchEngine", "Failed O(1) daily hadith lookup", e)
        }

        Pair(fallbackHadith(), "صحيح البخاري")
    }

    /**
     * Picks a random hadith filtered by [gradeFilter] (defaulting strictly to [gradesMap] entries
     * when `hadith_grades.jsonl.gz` is loaded) and preferring concise pure Matn texts suitable
     * for card display.
     */
    suspend fun getRandomHadith(
        excludeUids: Set<String>,
        repository: HadithRepository,
        gradeFilter: String? = com.example.mishkat.data.grades.HadithGradeFilters.SAHIH,
        gradesMap: Map<String, com.example.mishkat.data.grades.HadithGradeEntry> = emptyMap(),
        maxPreferredMatnLength: Int = 360
    ): Pair<Hadith, String> = withContext(Dispatchers.IO) {
        val normalizedFilter = (gradeFilter ?: com.example.mishkat.data.grades.HadithGradeFilters.SAHIH)
            .trim()
            .ifBlank { com.example.mishkat.data.grades.HadithGradeFilters.ALL }
        val isAll = normalizedFilter == com.example.mishkat.data.grades.HadithGradeFilters.ALL
        val curatedSahihCollections = setOf("bukhari", "muslim", "nawawi40", "riyadussalihin", "qudsi40")

        fun matchesFilter(uid: String, cid: String, legacyGrade: String?): Boolean {
            if (isAll) return true
            val entry = gradesMap[uid]
            if (gradesMap.isNotEmpty()) {
                return com.example.mishkat.data.grades.HadithGradeFilters.matches(
                    filterKey = normalizedFilter,
                    entry = entry,
                    legacyGradeAr = legacyGrade
                )
            }
            // Graceful fallback when hadith_grades.jsonl.gz is not yet uploaded
            if (!legacyGrade.isNullOrBlank()) {
                return com.example.mishkat.data.grades.HadithGradeFilters.matches(
                    filterKey = normalizedFilter,
                    entry = null,
                    legacyGradeAr = legacyGrade
                )
            }
            return normalizedFilter == com.example.mishkat.data.grades.HadithGradeFilters.SAHIH &&
                cid in curatedSahihCollections
        }

        val cached = catalog
        if (!cached.isNullOrEmpty()) {
            val matching = cached.filter { item ->
                (item.matn.isNotBlank() || item.txt.isNotBlank()) &&
                    matchesFilter(item.safeUid, item.cid, item.grd.ifBlank { null })
            }
            val poolSource = if (matching.isNotEmpty()) matching else cached
            if (poolSource.isNotEmpty()) {
                val notExcluded = poolSource.filter { it.safeUid !in excludeUids }.ifEmpty { poolSource }
                val concise = notExcluded.filter {
                    val len = extractPureMatnText(it.matn, it.txt).length
                    len in 20..maxPreferredMatnLength
                }
                val medium = if (concise.isEmpty()) {
                    notExcluded.filter {
                        val len = extractPureMatnText(it.matn, it.txt).length
                        len in 20..540
                    }
                } else emptyList()
                val finalPool = when {
                    concise.isNotEmpty() -> concise
                    medium.isNotEmpty() -> medium
                    else -> notExcluded
                }
                val pick = finalPool[Random.nextInt(finalPool.size)]
                return@withContext Pair(pick.toHadith(), pick.cname)
            }
        }

        // Fast O(1) page-level random pick directly from manifest -> collection index -> single page
        try {
            val manifest = repository.getManifest()
            if (manifest.collections.isNotEmpty()) {
                val preferredCols = if (gradesMap.isEmpty() && normalizedFilter == com.example.mishkat.data.grades.HadithGradeFilters.SAHIH) {
                    manifest.collections.filter { it.id in curatedSahihCollections }.ifEmpty { manifest.collections }
                } else {
                    manifest.collections
                }
                repeat(16) {
                    val col = preferredCols[Random.nextInt(preferredCols.size)]
                    val detail = repository.getCollectionDetail(col.id)
                    val nonEmptyBooks = detail.books.filter { it.pages.isNotEmpty() }
                    if (nonEmptyBooks.isNotEmpty()) {
                        val book = nonEmptyBooks[Random.nextInt(nonEmptyBooks.size)]
                        val pagePath = book.pages[Random.nextInt(book.pages.size)]
                        val list = repository.getPageHadiths(pagePath)
                        if (list.isNotEmpty()) {
                            val matching = list.filter { h ->
                                !h.hasMissingMatn &&
                                    !h.isChapterHeadingOnly &&
                                    matchesFilter(h.uniqueId, col.id, h.gradeAr)
                            }
                            if (matching.isNotEmpty()) {
                                val notExcluded = matching.filter { it.uniqueId !in excludeUids }.ifEmpty { matching }
                                val concise = notExcluded.filter {
                                    extractPureMatn(it).length in 20..maxPreferredMatnLength
                                }.ifEmpty { notExcluded }
                                return@withContext Pair(concise.random(), col.displayName)
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        // Final fallback via full catalog load (guarantees exact grade match if available)
        val loaded = ensureCatalogLoaded()
        if (loaded.isNotEmpty()) {
            val matching = loaded.filter { item ->
                matchesFilter(item.safeUid, item.cid, item.grd.ifBlank { null })
            }.ifEmpty { loaded }
            val notExcluded = matching.filter { it.safeUid !in excludeUids }.ifEmpty { matching }
            val concise = notExcluded.filter {
                extractPureMatnText(it.matn, it.txt).length in 20..maxPreferredMatnLength
            }.ifEmpty { notExcluded }
            val pick = concise[Random.nextInt(concise.size)]
            return@withContext Pair(pick.toHadith(), pick.cname)
        }
        Pair(fallbackHadith(), "صحيح البخاري")
    }

    suspend fun findHadithsByNumber(
        numberRaw: String,
        collectionFilter: String? = null,
        limit: Int = 25
    ): List<TopicHadithItem> = withContext(Dispatchers.Default) {
        val target = numberRaw.trim().filter { it.isDigit() }
        if (target.isEmpty()) return@withContext emptyList()
        val allItems = ensureCatalogLoaded()
        val hits = ArrayList<TopicHadithItem>()
        for (item in allItems) {
            if (!collectionFilter.isNullOrBlank() && item.cid != collectionFilter) continue
            val itemNum = item.num.trim().filter { it.isDigit() }
            if (itemNum == target) {
                hits.add(
                    TopicHadithItem(
                        hadith = item.toHadith(),
                        collectionId = item.cid,
                        collectionName = item.cname,
                        bookName = item.bname
                    )
                )
                if (hits.size >= limit) break
            }
        }
        hits
    }

    private fun resolveCanonicalArabicNarrator(item: CatalogItem): String? =
        NarratorNormalizer.resolveFromCatalogItem(item)

    suspend fun getNarratorsIndex(): List<NarratorIndexItem> = withContext(Dispatchers.Default) {
        narratorsIndex?.let { return@withContext it }
        val allItems = ensureCatalogLoaded()
        if (allItems.isEmpty()) return@withContext emptyList()

        data class Acc(var displayName: String, var count: Int, val collections: MutableMap<String, Int>)
        val map = HashMap<String, Acc>(1024)

        for (item in allItems) {
            val resolved = resolveCanonicalArabicNarrator(item) ?: continue
            val norm = ArabicNormalizer.normalize(resolved)
            if (norm.length < 3) continue
            val acc = map.getOrPut(norm) { Acc(resolved, 0, HashMap()) }
            acc.count++
            if (item.cname.isNotBlank()) {
                acc.collections[item.cname] = (acc.collections[item.cname] ?: 0) + 1
            }
        }

        val built = map.entries
            .filter { it.value.count >= 2 }
            .map { (norm, acc) ->
                val topCols = acc.collections.entries
                    .sortedByDescending { it.value }
                    .take(2)
                    .map { it.key }
                NarratorIndexItem(
                    name = acc.displayName,
                    normalizedName = norm,
                    hadithCount = acc.count,
                    topCollections = topCols
                )
            }
            .sortedByDescending { it.hadithCount }
        narratorsIndex = built
        built
    }

    suspend fun getHadithsByNarrator(
        normalizedName: String,
        collectionFilter: String? = null,
        limit: Int = 200
    ): List<TopicHadithItem> = withContext(Dispatchers.Default) {
        if (normalizedName.isBlank()) return@withContext emptyList()
        val allItems = ensureCatalogLoaded()
        val result = ArrayList<TopicHadithItem>(minOf(limit, 120))
        for (item in allItems) {
            if (!collectionFilter.isNullOrBlank() && item.cid != collectionFilter) continue
            val resolved = resolveCanonicalArabicNarrator(item) ?: continue
            if (ArabicNormalizer.normalize(resolved) != normalizedName) continue
            result.add(
                TopicHadithItem(
                    hadith = item.toHadith(),
                    collectionId = item.cid,
                    collectionName = item.cname,
                    bookName = item.bname
                )
            )
            if (result.size >= limit) break
        }
        result
    }

    suspend fun getFilteredRandomHadith(
        mode: String,
        targetValue: String,
        excludeUids: Set<String>,
        repository: HadithRepository
    ): Pair<Hadith, String> = withContext(Dispatchers.IO) {
        when (mode) {
            "qudsi" -> {
                val list = getQudsiHadiths()
                if (list.isNotEmpty()) {
                    val chosen = list.filter { it.hadith.uniqueId !in excludeUids }.ifEmpty { list }.random()
                    return@withContext Pair(chosen.hadith, chosen.collectionName)
                }
            }
            "collection" -> if (targetValue.isNotBlank()) {
                val all = ensureCatalogLoaded()
                val pool = all.filter { it.cid == targetValue }
                if (pool.isNotEmpty()) {
                    val chosen = pool.filter { it.safeUid !in excludeUids }.ifEmpty { pool }.random()
                    return@withContext Pair(chosen.toHadith(), chosen.cname)
                }
            }
            "topic" -> if (targetValue.isNotBlank()) {
                val list = getTopicHadiths(targetValue)
                if (list.isNotEmpty()) {
                    val chosen = list.filter { it.hadith.uniqueId !in excludeUids }.ifEmpty { list }.random()
                    return@withContext Pair(chosen.hadith, chosen.collectionName)
                }
            }
        }
        getRandomHadith(excludeUids, repository)
    }

    private fun extractNumericOrder(raw: String): Int {
        if (raw.isBlank()) return Int.MAX_VALUE
        val digits = buildString {
            var started = false
            for (ch in raw) {
                if (ch.isDigit()) {
                    append(ch)
                    started = true
                } else if (started) {
                    break
                }
            }
        }
        return digits.toIntOrNull() ?: Int.MAX_VALUE
    }

    /**
     * Computes a canonical narration signature per collection/source + chain/narrator + normalized matn.
     * - Prevents the exact same narration differing only in tashkeel, hamzas, or spelling variants from repeating.
     * - Preserves independent narrations (`الروايات المختلفة`) that belong to different collections/sources
     *   or carry distinct chains/narrators.
     */
    private fun normalizeForWirdSignature(raw: String): String {
        return ArabicNormalizer.normalize(raw)
            .replace("عبد الله", "عبدالله")
            .replace("عبد الرحمن", "عبدالرحمن")
    }

    internal fun computeWirdNarrationSignature(item: CatalogItem): String {
        val normFull = normalizeForWirdSignature(item.txt)
        val rawMatn = item.matn.ifBlank { item.txt }
        val normMatn = normalizeForWirdSignature(rawMatn).ifBlank { normFull }
        val normIsnad = normalizeForWirdSignature(item.isnad)
        val normNar = normalizeForWirdSignature(
            NarratorNormalizer.cleanDisplayNarrator(item.nar) ?: item.nar
        )
        val chainKey = when {
            normIsnad.isNotBlank() && normMatn.isNotBlank() && normIsnad != normFull -> "$normIsnad|$normNar"
            normNar.isNotBlank() -> normNar
            else -> ""
        }
        return if (chainKey.isNotBlank()) {
            "${item.cid}|$chainKey|$normMatn"
        } else {
            "${item.cid}|$normFull"
        }
    }

    suspend fun getBooksForCollection(collectionId: String): List<Pair<String, String>> = withContext(Dispatchers.Default) {
        if (collectionId.isBlank()) return@withContext emptyList()
        val allItems = ensureCatalogLoaded()
        val seen = LinkedHashMap<String, String>()
        for (item in allItems) {
            if (item.cid != collectionId) continue
            val key = item.bkey.ifBlank { continue }
            if (key !in seen) {
                seen[key] = item.bname.ifBlank { "الكتاب $key" }
            }
        }
        seen.entries
            .sortedWith(
                compareBy<Map.Entry<String, String>>(
                    {
                        val k = it.key.lowercase()
                        when {
                            k == "introduction" || k == "intro" || k == "0" -> -1
                            else -> k.toIntOrNull() ?: extractNumericOrder(k)
                        }
                    },
                    { it.key }
                )
            )
            .map { it.key to it.value }
    }

    private fun buildUniqueWirdPool(
        items: List<CatalogItem>,
        sourceMode: String,
        collectionId: String?,
        bookKey: String?
    ): List<CatalogItem> {
        val rawPool = items.filter { item ->
            if (item.txt.isBlank()) return@filter false
            // Skip pure chapter headings so every wird item is a readable text
            if (item.isnad.isBlank() && item.txt.length < 95 && ArabicNormalizer.normalize(item.txt).startsWith("باب ")) {
                return@filter false
            }
            when (sourceMode) {
                "collection" -> !collectionId.isNullOrBlank() && item.cid == collectionId
                "book" -> !collectionId.isNullOrBlank() && item.cid == collectionId &&
                    !bookKey.isNullOrBlank() && item.bkey == bookKey
                else -> true
            }
        }
        if (rawPool.isEmpty()) return emptyList()

        val orderedPool = if (sourceMode == "book") {
            rawPool.sortedWith(
                compareBy<CatalogItem>(
                    { extractNumericOrder(it.page) },
                    { it.page },
                    { it.idx },
                    { extractNumericOrder(it.num) }
                )
            )
        } else {
            rawPool
        }

        val seenUids = HashSet<String>(orderedPool.size)
        val seenSigs = HashSet<String>(orderedPool.size)
        val uniquePool = ArrayList<CatalogItem>(orderedPool.size)
        for (item in orderedPool) {
            val uid = item.safeUid
            if (!seenUids.add(uid)) continue
            val sig = computeWirdNarrationSignature(item)
            if (!seenSigs.add(sig)) continue
            uniquePool.add(item)
        }
        return uniquePool
    }

    internal fun pickWirdHadithsFromItems(
        items: List<CatalogItem>,
        count: Int,
        sourceMode: String,
        collectionId: String? = null,
        bookKey: String? = null,
        excludeUids: Set<String> = emptySet(),
        seed: Int = 0
    ): WirdPickResult {
        val safeCount = count.coerceIn(1, 200)
        if (items.isEmpty()) return WirdPickResult()

        val uniquePool = buildUniqueWirdPool(items, sourceMode, collectionId, bookKey)
        if (uniquePool.isEmpty()) return WirdPickResult()

        val excludedUids = excludeUids.toHashSet()
        val byUid = items.associateBy { it.safeUid }
        val byId = items.associateBy { it.id }
        val excludedSigs = HashSet<String>(excludedUids.size + 8)
        for (exUid in excludedUids) {
            val exItem = byUid[exUid] ?: byId[exUid] ?: continue
            excludedSigs.add(computeWirdNarrationSignature(exItem))
        }

        val unreadPool = uniquePool.filter { item ->
            item.safeUid !in excludedUids && computeWirdNarrationSignature(item) !in excludedSigs
        }
        val remainingBefore = unreadPool.size

        val rng = Random(seed.toLong() + 1337L)
        val pickedItems = if (sourceMode == "book") {
            unreadPool.take(safeCount)
        } else {
            unreadPool.shuffled(rng).take(safeCount)
        }

        // Strict final guard against any duplicate UID or narration signature within the returned batch
        val pickedUids = ArrayList<String>(pickedItems.size)
        val batchUids = HashSet<String>(pickedItems.size)
        val batchSigs = HashSet<String>(pickedItems.size)
        for (item in pickedItems) {
            val uid = item.safeUid
            val sig = computeWirdNarrationSignature(item)
            if (batchUids.add(uid) && batchSigs.add(sig)) {
                pickedUids.add(uid)
            }
        }

        return WirdPickResult(
            pickedUids = pickedUids,
            totalUniqueInSource = uniquePool.size,
            remainingUnreadBeforePick = remainingBefore,
            remainingUnreadAfterPick = (remainingBefore - pickedUids.size).coerceAtLeast(0)
        )
    }

    suspend fun pickWirdHadiths(
        count: Int,
        sourceMode: String,
        collectionId: String? = null,
        bookKey: String? = null,
        excludeUids: Set<String> = emptySet(),
        seed: Int = 0
    ): WirdPickResult = withContext(Dispatchers.Default) {
        val allItems = ensureCatalogLoaded()
        pickWirdHadithsFromItems(
            items = allItems,
            count = count,
            sourceMode = sourceMode,
            collectionId = collectionId,
            bookKey = bookKey,
            excludeUids = excludeUids,
            seed = seed
        )
    }

    suspend fun getWirdSourceAvailability(
        sourceMode: String,
        collectionId: String? = null,
        bookKey: String? = null,
        excludeUids: Set<String> = emptySet()
    ): WirdPickResult = withContext(Dispatchers.Default) {
        val allItems = ensureCatalogLoaded()
        if (allItems.isEmpty()) return@withContext WirdPickResult()
        val uniquePool = buildUniqueWirdPool(allItems, sourceMode, collectionId, bookKey)
        if (uniquePool.isEmpty()) return@withContext WirdPickResult()

        val excludedUids = excludeUids.toHashSet()
        val byUid = catalogByUid ?: emptyMap()
        val byId = catalogById ?: emptyMap()
        val excludedSigs = HashSet<String>(excludedUids.size + 8)
        for (exUid in excludedUids) {
            val exItem = byUid[exUid] ?: byId[exUid] ?: continue
            excludedSigs.add(computeWirdNarrationSignature(exItem))
        }
        val unreadCount = uniquePool.count { item ->
            item.safeUid !in excludedUids && computeWirdNarrationSignature(item) !in excludedSigs
        }
        WirdPickResult(
            pickedUids = emptyList(),
            totalUniqueInSource = uniquePool.size,
            remainingUnreadBeforePick = unreadCount,
            remainingUnreadAfterPick = unreadCount
        )
    }

    suspend fun sanitizeWirdQueueUids(uids: List<String>): List<String> = withContext(Dispatchers.Default) {
        if (uids.isEmpty()) return@withContext emptyList()
        ensureCatalogLoaded()
        val byUid = catalogByUid ?: return@withContext uids.distinct()
        val byId = catalogById.orEmpty()
        val seenUids = HashSet<String>(uids.size)
        val seenSigs = HashSet<String>(uids.size)
        val result = ArrayList<String>(uids.size)
        for (uid in uids) {
            if (!seenUids.add(uid)) continue
            val item = byUid[uid] ?: byId[uid]
            if (item != null) {
                val sig = computeWirdNarrationSignature(item)
                if (!seenSigs.add(sig)) continue
            }
            result.add(uid)
        }
        result
    }

    suspend fun pickWirdHadithUids(
        count: Int,
        sourceMode: String,
        collectionId: String? = null,
        bookKey: String? = null,
        excludeUids: Set<String> = emptySet(),
        seed: Int = 0
    ): List<String> = pickWirdHadiths(
        count = count,
        sourceMode = sourceMode,
        collectionId = collectionId,
        bookKey = bookKey,
        excludeUids = excludeUids,
        seed = seed
    ).pickedUids

    suspend fun getHadithsByUids(uids: List<String>): List<Pair<Hadith, String>> = withContext(Dispatchers.IO) {
        if (uids.isEmpty()) return@withContext emptyList()
        ensureCatalogLoaded()
        val byUid = catalogByUid ?: return@withContext emptyList()
        val byId = catalogById.orEmpty()
        uids.mapNotNull { uid ->
            val item = byUid[uid] ?: byId[uid] ?: return@mapNotNull null
            Pair(item.toHadith(), item.cname)
        }
    }

    suspend fun getAllKnownUids(): Set<String> = withContext(Dispatchers.IO) {
        ensureCatalogLoaded()
        val uids = catalogByUid?.keys?.toSet().orEmpty()
        val ids = catalogById?.keys?.toSet().orEmpty()
        if (ids.isEmpty()) uids else (uids + ids)
    }

    suspend fun getValidUidsByCollection(): Map<String, Set<String>> = withContext(Dispatchers.IO) {
        val all = ensureCatalogLoaded()
        val out = HashMap<String, HashSet<String>>(24)
        for (item in all) {
            if (item.cid.isNotBlank()) {
                out.getOrPut(item.cid) { HashSet() }.add(item.safeUid)
            }
        }
        out
    }

    suspend fun getValidUidsForQudsi(): Set<String> = withContext(Dispatchers.IO) {
        val all = ensureCatalogLoaded()
        val out = HashSet<String>(300)
        for (item in all) {
            val isQudsi = item.cid == "qudsi40" ||
                "qudsi" in item.tids ||
                item.txt.contains("قال الله") ||
                item.txt.contains("يقول الله")
            if (isQudsi) out.add(item.safeUid)
        }
        out
    }

    suspend fun getValidUidsForBook(collectionId: String, bookKey: String): Set<String> = withContext(Dispatchers.IO) {
        if (collectionId.isBlank() || bookKey.isBlank()) return@withContext emptySet()
        val all = ensureCatalogLoaded()
        val out = HashSet<String>()
        for (item in all) {
            if (item.cid == collectionId && item.bkey == bookKey) {
                out.add(item.safeUid)
            }
        }
        out
    }

    private fun fallbackHadith() = Hadith(
        uid = "bukhari:1:0001:0",
        id = "Sahih al-Bukhari 1",
        hadithId = "1",
        collectionId = "bukhari",
        bookNumber = "1",
        bookNameAr = "كتاب بدء الوحى",
        reference = "Sahih al-Bukhari 1",
        inBookReference = "Book 1, Hadith 1",
        hadithNumber = "1",
        narrator = "عمر بن الخطاب رضي الله عنه",
        textAr = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى.",
        matnAr = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى.",
        gradeAr = "صحيح"
    )

    private fun levenshtein(lhs: CharSequence, rhs: CharSequence): Int {
        val lhsLength = lhs.length
        val rhsLength = rhs.length
        var cost = IntArray(lhsLength + 1) { it }
        var newCost = IntArray(lhsLength + 1)
        for (i in 1..rhsLength) {
            newCost[0] = i
            for (j in 1..lhsLength) {
                val match = if (lhs[j - 1] == rhs[i - 1]) 0 else 1
                newCost[j] = minOf(cost[j] + 1, newCost[j - 1] + 1, cost[j - 1] + match)
            }
            val swap = cost
            cost = newCost
            newCost = swap
        }
        return cost[lhsLength]
    }
}
