package com.example.mishkat.data.search

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.example.mishkat.data.grades.HadithGradeEntry
import com.example.mishkat.data.grades.HadithGradeFilters
import com.example.mishkat.data.local.WirdPickResult
import com.example.mishkat.data.local.hadithdb.HadithDatabaseManager
import com.example.mishkat.data.model.*
import com.example.mishkat.data.repository.HadithRepository
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.random.Random

class SearchEngine(private val context: Context) {
    private val gson = Gson()
    private val hadithDb = HadithDatabaseManager.getInstance(context)

    companion object {
        private val loadMutex = Mutex()
        @Volatile private var catalog: List<CatalogItem>? = null
        @Volatile private var catalogByUid: Map<String, CatalogItem>? = null
        @Volatile private var catalogById: Map<String, CatalogItem>? = null
        @Volatile private var topics: List<TopicItem>? = null
        @Volatile private var narratorsIndex: List<NarratorIndexItem>? = null
        @Volatile private var lastRankedCache: CachedRankedSearch? = null

        private const val SQL_IN_CHUNK_SIZE = 850
        private const val FTS_EXACT_LIMIT = 800
        private const val FTS_EXPANDED_LIMIT = 1_500

        internal fun clearSearchCacheForBenchmark() {
            lastRankedCache = null
        }

        internal fun resetAllCachesForTests() {
            catalog = null
            catalogByUid = null
            catalogById = null
            topics = null
            narratorsIndex = null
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

        /**
         * Expands normalized Arabic tokens with common proclitic forms (`ال`, `ب`, `و`, `ل`, `ف`)
         * so FTS4 whole-token matching catches e.g. `بالنيات` when searching for `النيات`.
         */
        private fun expandArabicPrefixVariants(token: String): List<String> {
            val clean = HadithDatabaseManager.sanitizeFtsToken(token)
            if (clean.length < 2) return emptyList()
            val out = LinkedHashSet<String>(10)
            out.add(clean)
            if (clean.startsWith("ال") && clean.length >= 4) {
                val bare = clean.substring(2)
                out.add(bare)
                out.add("ب$clean")
                out.add("و$clean")
                out.add("ف$clean")
                out.add("ك$clean")
                out.add("لل$bare")
            } else if (clean.length >= 3) {
                val withAl = "ال$clean"
                out.add(withAl)
                out.add("ب$clean")
                out.add("و$clean")
                out.add("ل$clean")
                out.add("ف$clean")
                out.add("ب$withAl")
                out.add("و$withAl")
                out.add("لل$clean")
            }
            return out.toList()
        }
    }

    internal val isCatalogLoaded: Boolean
        get() = catalog != null

    private data class ScoredItem(
        val item: CatalogItem,
        val score: Int,
        val matchType: String,
        val matchedTerms: List<String>
    )

    private class CachedRankedSearch(
        val signature: String,
        val ranked: List<ScoredItem>,
        val highlightTokens: List<String>,
        val suggestion: String?
    )

    /**
     * Ensures the read-only SQLite + FTS4 database is extracted and ready without loading
     * all 47,159 items into RAM.
     */
    suspend fun prewarmSearchIndex(): Long = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        hadithDb.ensureDatabaseReady()
        System.currentTimeMillis() - t0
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

    /**
     * Lazy full-catalog materializer used ONLY by Audit Center and RelatedHadithsEngine.
     * Reads from SQLite instead of JSON and leaves startup memory near zero.
     */
    private suspend fun ensureCatalogLoaded(): List<CatalogItem> = withContext(Dispatchers.IO) {
        catalog?.let { return@withContext it }
        loadMutex.withLock {
            catalog?.let { return@withContext it }
            val loaded: List<CatalogItem> = try {
                val db = hadithDb.ensureDatabaseReady()
                val items = queryAllCatalogItems(db)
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
                Log.e("SearchEngine", "Out of memory while materializing catalog from SQLite", oom)
                System.gc()
                emptyList()
            } catch (e: Exception) {
                Log.e("SearchEngine", "Failed to load catalog from SQLite", e)
                emptyList()
            }
            loaded
        }
    }

    private fun queryAllCatalogItems(
        db: SQLiteDatabase,
        whereClause: String = "",
        whereArgs: Array<String>? = null,
        orderBy: String = "h.row_id",
        limit: Int? = null
    ): List<CatalogItem> {
        val sql = buildString {
            append("SELECT ")
            append(HadithDatabaseManager.CATALOG_SELECT_COLUMNS)
            append(" FROM hadiths h ")
            append("LEFT JOIN collections c ON c.cid = h.cid ")
            append("LEFT JOIN books b ON b.cid = h.cid AND b.bkey = h.bkey ")
            if (whereClause.isNotBlank()) {
                append("WHERE ").append(whereClause).append(' ')
            }
            if (orderBy.isNotBlank()) {
                append("ORDER BY ").append(orderBy).append(' ')
            }
            if (limit != null && limit > 0) {
                append("LIMIT ").append(limit)
            }
        }
        val list = ArrayList<CatalogItem>(limit?.coerceAtMost(1024) ?: if (whereClause.isBlank()) 47_500 else 256)
        db.rawQuery(sql, whereArgs).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(hadithDb.getCatalogItemByRowCursor(cursor, computeNorm = true))
            }
        }
        return list
    }

    private fun queryCatalogItemsByUids(
        db: SQLiteDatabase,
        uids: Collection<String>,
        matchExtId: Boolean = false
    ): List<CatalogItem> {
        val clean = uids.filter { it.isNotBlank() }.distinct()
        if (clean.isEmpty()) return emptyList()
        val out = ArrayList<CatalogItem>(clean.size)
        for (chunk in clean.chunked(SQL_IN_CHUNK_SIZE)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val where = if (matchExtId) {
                "h.id IN ($placeholders) OR h.ext_id IN ($placeholders)"
            } else {
                "h.id IN ($placeholders)"
            }
            val args = if (matchExtId) {
                (chunk + chunk).toTypedArray()
            } else {
                chunk.toTypedArray()
            }
            val sql = """
                SELECT ${HadithDatabaseManager.CATALOG_SELECT_COLUMNS}
                FROM hadiths h
                LEFT JOIN collections c ON c.cid = h.cid
                LEFT JOIN books b ON b.cid = h.cid AND b.bkey = h.bkey
                WHERE $where
            """.trimIndent()
            db.rawQuery(sql, args).use { cursor ->
                while (cursor.moveToNext()) {
                    out.add(hadithDb.getCatalogItemByRowCursor(cursor, computeNorm = true))
                }
            }
        }
        return out
    }

    private fun queryFtsCandidates(
        db: SQLiteDatabase,
        matchExpression: String,
        collectionFilter: String?,
        topicFilter: String?,
        limit: Int,
        excludeRowIds: Set<Long> = emptySet()
    ): List<Pair<Long, CatalogItem>> {
        if (matchExpression.isBlank()) return emptyList()
        val whereParts = ArrayList<String>(3)
        val args = ArrayList<String>(4)
        whereParts.add("hadiths_fts MATCH ?")
        args.add(matchExpression)
        if (!collectionFilter.isNullOrBlank()) {
            whereParts.add("h.cid = ?")
            args.add(collectionFilter)
        }
        if (!topicFilter.isNullOrBlank()) {
            whereParts.add("h.tids LIKE ?")
            args.add("%$topicFilter%")
        }
        val sql = """
            SELECT h.row_id, ${HadithDatabaseManager.CATALOG_SELECT_COLUMNS}
            FROM hadiths_fts f
            JOIN hadiths h ON h.row_id = f.rowid
            LEFT JOIN collections c ON c.cid = h.cid
            LEFT JOIN books b ON b.cid = h.cid AND b.bkey = h.bkey
            WHERE ${whereParts.joinToString(" AND ")}
            LIMIT $limit
        """.trimIndent()

        val result = ArrayList<Pair<Long, CatalogItem>>(minOf(limit, 512))
        try {
            db.rawQuery(sql, args.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    val rowId = cursor.getLong(0)
                    if (rowId in excludeRowIds) continue
                    // Shift cursor read by using offset columns via helper
                    val uid = cursor.getString(1)
                    val extId = cursor.getString(2)
                    val cid = cursor.getString(3)
                    val cname = cursor.getString(4)
                    val bkey = cursor.getString(5)
                    val bname = cursor.getString(6)
                    val page = cursor.getString(7)
                    val idx = cursor.getInt(8)
                    val num = cursor.getString(9)
                    val nar = cursor.getString(10)
                    val isnad = cursor.getString(11)
                    val matn = cursor.getString(12)
                    val close = cursor.getString(13)
                    val grd = cursor.getString(14)
                    val enc = cursor.getString(15)
                    val tidsRaw = cursor.getString(16)
                    val fullTxt = HadithDatabaseManager.reconstructFullText(isnad, matn, close)
                    val tids = if (tidsRaw.isNullOrBlank()) emptyList() else tidsRaw.split(',').filter { it.isNotEmpty() }
                    result.add(
                        rowId to CatalogItem(
                            uid = uid,
                            id = extId,
                            cid = cid,
                            cname = cname,
                            bkey = bkey,
                            bname = bname,
                            ref = extId,
                            num = num,
                            nar = nar,
                            txt = fullTxt,
                            isnad = isnad,
                            matn = matn,
                            close = close,
                            norm = ArabicNormalizer.normalize(fullTxt),
                            grd = grd,
                            enc = enc,
                            page = HadithDatabaseManager.reconstructPagePath(cid, bkey, page),
                            idx = idx,
                            tids = tids
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w("SearchEngine", "FTS4 query failed for [$matchExpression]", e)
        }
        return result
    }

    fun normalizeArabic(text: String?): String = ArabicNormalizer.normalize(text)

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

        // Instant indexed SQLite lookup by UNIQUE `id` or indexed `ext_id`
        runCatching {
            hadithDb.ensureDatabaseReady()
            hadithDb.getHadithByUidSync(uidOrId)
        }.getOrNull()
    }

    suspend fun getCatalogItemByUid(uidOrId: String): CatalogItem? = withContext(Dispatchers.IO) {
        if (uidOrId.isBlank()) return@withContext null
        val uidMap = catalogByUid
        val idMap = catalogById
        if (uidMap != null || idMap != null) {
            (uidMap?.get(uidOrId) ?: idMap?.get(uidOrId))?.let { return@withContext it }
        }
        runCatching {
            val db = hadithDb.ensureDatabaseReady()
            val sql = """
                SELECT ${HadithDatabaseManager.CATALOG_SELECT_COLUMNS}
                FROM hadiths h
                LEFT JOIN collections c ON c.cid = h.cid
                LEFT JOIN books b ON b.cid = h.cid AND b.bkey = h.bkey
                WHERE h.id = ? OR h.ext_id = ?
                LIMIT 1
            """.trimIndent()
            db.rawQuery(sql, arrayOf(uidOrId, uidOrId)).use { c ->
                if (c.moveToFirst()) hadithDb.getCatalogItemByRowCursor(c, computeNorm = true) else null
            }
        }.getOrNull()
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
        gradesMap: Map<String, HadithGradeEntry> = emptyMap()
    ): SearchResponse = withContext(Dispatchers.IO) {
        val totalStart = System.currentTimeMillis()
        val db = hadithDb.ensureDatabaseReady()
        val queryNorm = ArabicNormalizer.normalize(rawQuery)
        val safeLimit = limit.coerceIn(1, 200)
        val safeOffset = offset.coerceAtLeast(0)

        // Empty query with grade filter (browse by grade directly from SQLite)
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

            val whereParts = ArrayList<String>(2)
            val args = ArrayList<String>(2)
            if (!collectionFilter.isNullOrBlank()) {
                whereParts.add("h.cid = ?")
                args.add(collectionFilter)
            }
            if (!topicFilter.isNullOrBlank()) {
                whereParts.add("h.tids LIKE ?")
                args.add("%$topicFilter%")
            }
            val candidates = queryAllCatalogItems(
                db = db,
                whereClause = whereParts.joinToString(" AND "),
                whereArgs = args.toTypedArray().takeIf { it.isNotEmpty() }
            )

            val matched = ArrayList<CatalogItem>()
            for (item in candidates) {
                if (qudsiOnly && !isQudsiItem(item)) continue
                if (!topicFilter.isNullOrBlank() && topicFilter !in item.tids) continue
                val gEntry = gradesMap[item.safeUid]
                if (!HadithGradeFilters.matches(gradeFilter, gEntry, item.grd)) continue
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
            val label = HadithGradeFilters.labelForKey(gradeFilter)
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
            sortMode,
            gradesMap.size.toString()
        ).joinToString("|")

        val cached = lastRankedCache
        if (cached != null && cached.signature == signature) {
            val rankStart = System.currentTimeMillis()
            val pageSlice = cached.ranked.drop(safeOffset).take(safeLimit).map { entry ->
                SearchResult(
                    hadith = entry.item.toHadith(),
                    collectionId = entry.item.cid,
                    collectionName = entry.item.cname,
                    bookName = entry.item.bname,
                    matchType = entry.matchType,
                    relevanceScore = entry.score,
                    matchedTerms = entry.matchedTerms
                )
            }
            return@withContext SearchResponse(
                results = pageSlice,
                totalMatches = cached.ranked.size,
                spellingSuggestion = cached.suggestion,
                queryTokensForHighlight = cached.highlightTokens,
                searchDurationMs = System.currentTimeMillis() - totalStart,
                fetchDurationMs = 0L,
                rankDurationMs = System.currentTimeMillis() - rankStart,
                offset = safeOffset
            )
        }

        val fetchStart = System.currentTimeMillis()
        val withinNorm = ArabicNormalizer.normalize(withinQuery)
        val withinTokens = if (withinNorm.isNotBlank()) ArabicNormalizer.extractContentTokens(withinNorm) else emptyList()
        val narratorFilterNorm = ArabicNormalizer.normalize(narratorFilter)

        val coreWords = ArabicNormalizer.extractContentTokens(queryNorm)
        val coreStems = coreWords.map { ArabicNormalizer.stemArabicToken(it) }.distinct()
        val semanticConcepts = if (searchScope == "all" || searchScope == "matn") {
            ArabicNormalizer.expandSemanticConcepts(coreWords)
        } else {
            emptySet()
        }

        val trimmedRaw = rawQuery.trim()
        val isNumericQuery = trimmedRaw.all { it.isDigit() }
        val prefilterTokens = (coreWords + coreStems + semanticConcepts).distinct().filter { it.length >= 2 }

        // Indexed candidate retrieval via SQLite `idx_hadiths_num` or FTS4 `hadiths_fts`
        val candidates: List<CatalogItem> = when {
            isNumericQuery -> {
                val where = if (!collectionFilter.isNullOrBlank()) {
                    "h.hadith_num = ? AND h.cid = ?"
                } else {
                    "h.hadith_num = ?"
                }
                val args = if (!collectionFilter.isNullOrBlank()) {
                    arrayOf(trimmedRaw, collectionFilter)
                } else {
                    arrayOf(trimmedRaw)
                }
                queryAllCatalogItems(db, where, args)
            }
            else -> {
                val seenRowIds = HashSet<Long>(512)
                val collected = ArrayList<CatalogItem>(256)

                fun addAll(rows: List<Pair<Long, CatalogItem>>) {
                    for ((rowId, item) in rows) {
                        if (seenRowIds.add(rowId)) {
                            collected.add(item)
                        }
                    }
                }

                // 1. High-precision FTS4 query using proclitic variants (e.g. النيات -> النيات OR بالنيات)
                if (coreWords.isNotEmpty()) {
                    val exactGroups = coreWords.take(5).mapNotNull { w ->
                        val vars = expandArabicPrefixVariants(w)
                        if (vars.isEmpty()) null else "(${vars.joinToString(" OR ")})"
                    }
                    if (exactGroups.isNotEmpty()) {
                        val andExpr = exactGroups.joinToString(" ")
                        addAll(queryFtsCandidates(db, andExpr, collectionFilter, topicFilter, FTS_EXACT_LIMIT, seenRowIds))
                    }
                }

                // 2. If few results, broaden with OR across core words, stems (prefix*), and semantic concepts
                if (collected.size < 120) {
                    val broadTerms = LinkedHashSet<String>(24)
                    for (w in coreWords) broadTerms.addAll(expandArabicPrefixVariants(w))
                    for (s in coreStems) {
                        val clean = HadithDatabaseManager.sanitizeFtsToken(s)
                        if (clean.length >= 3) broadTerms.add("$clean*")
                    }
                    for (c in semanticConcepts.take(10)) {
                        val clean = HadithDatabaseManager.sanitizeFtsToken(c)
                        if (clean.length >= 2) broadTerms.add(clean)
                    }
                    if (broadTerms.isNotEmpty()) {
                        val broadExpr = broadTerms.take(24).joinToString(" OR ")
                        addAll(queryFtsCandidates(db, broadExpr, collectionFilter, topicFilter, FTS_EXPANDED_LIMIT, seenRowIds))
                    }
                }

                // 3. Fallback SQL LIKE for narrator/isnad or rare spelling queries if FTS returned very few hits
                if (collected.size < 10 && (searchScope == "narrator" || searchScope == "isnad" || coreWords.isNotEmpty())) {
                    val pattern = "%${trimmedRaw.replace("%", "").replace("_", "")}%"
                    val likeWhere = buildString {
                        if (searchScope == "narrator") {
                            append("(h.narrator LIKE ? OR h.isnad LIKE ?)")
                        } else if (searchScope == "isnad") {
                            append("h.isnad LIKE ?")
                        } else {
                            append("(h.matn LIKE ? OR h.isnad LIKE ? OR h.narrator LIKE ?)")
                        }
                        if (!collectionFilter.isNullOrBlank()) append(" AND h.cid = ?")
                    }
                    val likeArgs = ArrayList<String>(4).apply {
                        when (searchScope) {
                            "narrator" -> {
                                add(pattern)
                                add(pattern)
                            }
                            "isnad" -> add(pattern)
                            else -> {
                                add(pattern)
                                add(pattern)
                                add(pattern)
                            }
                        }
                        if (!collectionFilter.isNullOrBlank()) add(collectionFilter)
                    }
                    val likeRows = queryAllCatalogItems(
                        db = db,
                        whereClause = likeWhere,
                        whereArgs = likeArgs.toTypedArray(),
                        limit = 200
                    )
                    val existingUids = collected.map { it.safeUid }.toHashSet()
                    for (it in likeRows) {
                        if (existingUids.add(it.safeUid)) collected.add(it)
                    }
                }

                collected
            }
        }

        val fetchMs = System.currentTimeMillis() - fetchStart
        val rankStart = System.currentTimeMillis()

        val scoredEntries = ArrayList<ScoredItem>(minOf(candidates.size, 1024))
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

        for (item in candidates) {
            if (!collectionFilter.isNullOrBlank() && item.cid != collectionFilter) continue
            if (qudsiOnly && !isQudsiItem(item)) continue
            if (!gradeFilter.isNullOrBlank() &&
                !HadithGradeFilters.matches(gradeFilter, gradesMap[item.safeUid], item.grd)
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
                val rawNarNorm = if (item.nar.isBlank()) "" else ArabicNormalizer.normalize(item.nar)
                val isnadNorm = if (item.isnad.isBlank()) "" else ArabicNormalizer.normalize(item.isnad)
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
                val isnadNorm = if (item.isnad.isBlank()) normContent.take(180) else ArabicNormalizer.normalize(item.isnad)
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

                val normTxtOnly = if (searchScope == "matn") {
                    if (item.matn.isBlank() || item.matn == item.txt) normContent else ArabicNormalizer.normalize(item.matn)
                } else {
                    normContent
                }
                val normNar = if (item.nar.isBlank()) "" else ArabicNormalizer.normalize(item.nar)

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
                scoredEntries.add(ScoredItem(item, score, matchLabel, matchedForHighlight.distinct()))
            }
        }

        val sorted = when (sortMode) {
            "number" -> scoredEntries.sortedWith(
                compareBy<ScoredItem> {
                    it.item.num.filter { c -> c.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE
                }.thenBy { it.item.safeUid }
            )
            "collection" -> scoredEntries.sortedWith(
                compareBy<ScoredItem> { it.item.cname }
                    .thenByDescending { it.score }
                    .thenBy { it.item.safeUid }
            )
            else -> scoredEntries.sortedWith(
                compareByDescending<ScoredItem> { it.score }
                    .thenBy { it.item.safeUid }
            )
        }

        val deduplicated = sorted.distinctBy { it.item.safeUid }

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
        lastRankedCache = CachedRankedSearch(signature, deduplicated, highlightToks, suggestion)

        val pageSlice = deduplicated.drop(safeOffset).take(safeLimit).map { entry ->
            SearchResult(
                hadith = entry.item.toHadith(),
                collectionId = entry.item.cid,
                collectionName = entry.item.cname,
                bookName = entry.item.bname,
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

    private fun isQudsiItem(item: CatalogItem): Boolean {
        return item.cid == "qudsi40" ||
            "qudsi" in item.tids ||
            item.txt.contains("قال الله") ||
            item.txt.contains("يقول الله")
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
    ): List<TopicHadithItem> = withContext(Dispatchers.IO) {
        val topic = getTopics().find { it.id == topicId } ?: return@withContext emptyList()
        val db = hadithDb.ensureDatabaseReady()
        val itemsByUid = queryCatalogItemsByUids(db, topic.hadithIds).associateBy { it.safeUid }
        val queryNorm = ArabicNormalizer.normalize(queryFilter)
        val qTokens = if (queryNorm.isNotBlank()) ArabicNormalizer.extractContentTokens(queryNorm) else emptyList()

        val result = ArrayList<TopicHadithItem>(topic.hadithIds.size)
        for (uid in topic.hadithIds) {
            val item = itemsByUid[uid] ?: continue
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

    suspend fun getRelatedHadiths(hadith: Hadith, limit: Int = 4): List<TopicHadithItem> = withContext(Dispatchers.IO) {
        val db = hadithDb.ensureDatabaseReady()
        val myUid = hadith.uniqueId
        val myTopics = hadith.topicIds?.takeIf { it.isNotEmpty() }
            ?: getCatalogItemByUid(myUid)?.tids.orEmpty()
        if (myTopics.isEmpty()) return@withContext emptyList()
        val myTopicSet = myTopics.toSet()

        val where = myTopics.take(5).joinToString(" OR ") { "h.tids LIKE ?" }
        val args = myTopics.take(5).map { "%$it%" }.toTypedArray()
        val candidates = queryAllCatalogItems(
            db = db,
            whereClause = "($where) AND h.id != ?",
            whereArgs = args + myUid,
            limit = 250
        )
        candidates.asSequence()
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

    suspend fun getTopicsForHadith(hadith: Hadith): List<TopicItem> = withContext(Dispatchers.IO) {
        val allTopics = getTopics()
        val uid = hadith.uniqueId
        val tids = hadith.topicIds?.takeIf { it.isNotEmpty() }?.toSet()
            ?: getCatalogItemByUid(uid)?.tids?.toSet()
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
    ): List<TopicHadithItem> = withContext(Dispatchers.IO) {
        val db = hadithDb.ensureDatabaseReady()
        val baseWhere = "(h.cid = 'qudsi40' OR h.tids LIKE '%qudsi%' OR h.matn LIKE '%قال الله%' OR h.matn LIKE '%يقول الله%' OR h.isnad LIKE '%قال الله%' OR h.isnad LIKE '%يقول الله%')"
        val where = if (!collectionFilter.isNullOrBlank()) "$baseWhere AND h.cid = ?" else baseWhere
        val args = if (!collectionFilter.isNullOrBlank()) arrayOf(collectionFilter) else null
        val items = queryAllCatalogItems(db, where, args)
        val queryNorm = ArabicNormalizer.normalize(queryFilter)
        val qTokens = if (queryNorm.isNotBlank()) ArabicNormalizer.extractContentTokens(queryNorm) else emptyList()

        val result = ArrayList<TopicHadithItem>(items.size)
        for (item in items) {
            if (!isQudsiItem(item)) continue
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

        // O(1) SQLite primary-key lookup (no full catalog load)
        try {
            hadithDb.ensureDatabaseReady()
            val total = hadithDb.getTotalHadithsCountSync()
            if (total > 0) {
                val targetRowId = (daySeed % total) + 1L
                hadithDb.getHadithByRowIdSync(targetRowId)?.let { return@withContext it }
            }
        } catch (e: Exception) {
            Log.e("SearchEngine", "Failed O(1) SQLite daily hadith lookup", e)
        }

        Pair(fallbackHadith(), "صحيح البخاري")
    }

    suspend fun getRandomHadith(
        excludeUids: Set<String>,
        repository: HadithRepository,
        gradeFilter: String? = HadithGradeFilters.SAHIH,
        gradesMap: Map<String, HadithGradeEntry> = emptyMap(),
        maxPreferredMatnLength: Int = 360
    ): Pair<Hadith, String> = withContext(Dispatchers.IO) {
        val normalizedFilter = (gradeFilter ?: HadithGradeFilters.SAHIH)
            .trim()
            .ifBlank { HadithGradeFilters.ALL }
        val isAll = normalizedFilter == HadithGradeFilters.ALL
        val curatedSahihCollections = setOf("bukhari", "muslim", "nawawi40", "riyadussalihin", "qudsi40")

        fun matchesFilter(uid: String, cid: String, legacyGrade: String?): Boolean {
            if (isAll) return true
            val entry = gradesMap[uid]
            if (gradesMap.isNotEmpty()) {
                return HadithGradeFilters.matches(
                    filterKey = normalizedFilter,
                    entry = entry,
                    legacyGradeAr = legacyGrade
                )
            }
            if (!legacyGrade.isNullOrBlank()) {
                return HadithGradeFilters.matches(
                    filterKey = normalizedFilter,
                    entry = null,
                    legacyGradeAr = legacyGrade
                )
            }
            return normalizedFilter == HadithGradeFilters.SAHIH && cid in curatedSahihCollections
        }

        try {
            val db = hadithDb.ensureDatabaseReady()
            val total = hadithDb.getTotalHadithsCountSync()
            if (total > 0) {
                // Fast random row sampling directly in SQLite (instant, near-zero RAM)
                val useCurated = gradesMap.isEmpty() && normalizedFilter == HadithGradeFilters.SAHIH
                val sqlSample = if (useCurated) {
                    """
                    SELECT ${HadithDatabaseManager.CATALOG_SELECT_COLUMNS}
                    FROM hadiths h
                    LEFT JOIN collections c ON c.cid = h.cid
                    LEFT JOIN books b ON b.cid = h.cid AND b.bkey = h.bkey
                    WHERE h.cid IN ('bukhari','muslim','nawawi40','riyadussalihin','qudsi40')
                      AND length(h.matn) BETWEEN 20 AND $maxPreferredMatnLength
                    ORDER BY RANDOM()
                    LIMIT 40
                    """.trimIndent()
                } else {
                    """
                    SELECT ${HadithDatabaseManager.CATALOG_SELECT_COLUMNS}
                    FROM hadiths h
                    LEFT JOIN collections c ON c.cid = h.cid
                    LEFT JOIN books b ON b.cid = h.cid AND b.bkey = h.bkey
                    WHERE length(h.matn) BETWEEN 20 AND 540
                    ORDER BY RANDOM()
                    LIMIT 120
                    """.trimIndent()
                }

                repeat(3) {
                    val sample = ArrayList<CatalogItem>(120)
                    db.rawQuery(sqlSample, null).use { c ->
                        while (c.moveToNext()) {
                            sample.add(hadithDb.getCatalogItemByRowCursor(c, computeNorm = false))
                        }
                    }
                    val matching = sample.filter { item ->
                        item.safeUid !in excludeUids &&
                            !item.toHadith().hasMissingMatn &&
                            !item.toHadith().isChapterHeadingOnly &&
                            matchesFilter(item.safeUid, item.cid, item.grd.ifBlank { null })
                    }
                    if (matching.isNotEmpty()) {
                        val concise = matching.filter {
                            extractPureMatnText(it.matn, it.txt).length in 20..maxPreferredMatnLength
                        }.ifEmpty { matching }
                        val pick = concise.random()
                        return@withContext Pair(pick.toHadith(), pick.cname)
                    }
                }

                // Exact fallback: scan only matching UIDs from gradesMap if available
                if (gradesMap.isNotEmpty() && !isAll) {
                    val candidateUids = gradesMap.entries
                        .filter { (uid, entry) ->
                            uid !in excludeUids && HadithGradeFilters.matches(normalizedFilter, entry, null)
                        }
                        .map { it.key }
                    if (candidateUids.isNotEmpty()) {
                        val randomBatch = candidateUids.shuffled().take(50)
                        val rows = queryCatalogItemsByUids(db, randomBatch)
                            .filter { it.matn.isNotBlank() || it.txt.isNotBlank() }
                        if (rows.isNotEmpty()) {
                            val concise = rows.filter {
                                extractPureMatnText(it.matn, it.txt).length in 20..maxPreferredMatnLength
                            }.ifEmpty { rows }
                            val pick = concise.random()
                            return@withContext Pair(pick.toHadith(), pick.cname)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("SearchEngine", "SQLite random hadith lookup failed", e)
        }

        Pair(fallbackHadith(), "صحيح البخاري")
    }

    suspend fun findHadithsByNumber(
        numberRaw: String,
        collectionFilter: String? = null,
        limit: Int = 25
    ): List<TopicHadithItem> = withContext(Dispatchers.IO) {
        val target = numberRaw.trim().filter { it.isDigit() }
        if (target.isEmpty()) return@withContext emptyList()
        val db = hadithDb.ensureDatabaseReady()
        val where = if (!collectionFilter.isNullOrBlank()) {
            "h.hadith_num = ? AND h.cid = ?"
        } else {
            "h.hadith_num = ?"
        }
        val args = if (!collectionFilter.isNullOrBlank()) {
            arrayOf(target, collectionFilter)
        } else {
            arrayOf(target)
        }
        queryAllCatalogItems(db = db, whereClause = where, whereArgs = args, limit = limit).map { item ->
            TopicHadithItem(
                hadith = item.toHadith(),
                collectionId = item.cid,
                collectionName = item.cname,
                bookName = item.bname
            )
        }
    }

    private fun resolveCanonicalArabicNarrator(item: CatalogItem): String? =
        NarratorNormalizer.resolveFromCatalogItem(item)

    suspend fun getNarratorsIndex(): List<NarratorIndexItem> = withContext(Dispatchers.IO) {
        narratorsIndex?.let { return@withContext it }
        val db = hadithDb.ensureDatabaseReady()
        val colNames = hadithDb.getCollectionNamesSync()

        data class Acc(var displayName: String, var count: Int, val collections: MutableMap<String, Int>)
        val map = HashMap<String, Acc>(1024)

        // Lightweight projection — only reads cid/narrator/isnad (no full matn/txt)
        db.rawQuery("SELECT cid, narrator, isnad FROM hadiths", null).use { c ->
            while (c.moveToNext()) {
                val cid = c.getString(0)
                val nar = c.getString(1)
                val isnad = c.getString(2)
                val light = CatalogItem(cid = cid, nar = nar, isnad = isnad)
                val resolved = resolveCanonicalArabicNarrator(light) ?: continue
                val norm = ArabicNormalizer.normalize(resolved)
                if (norm.length < 3) continue
                val acc = map.getOrPut(norm) { Acc(resolved, 0, HashMap()) }
                acc.count++
                val cname = colNames[cid].orEmpty()
                if (cname.isNotBlank()) {
                    acc.collections[cname] = (acc.collections[cname] ?: 0) + 1
                }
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
    ): List<TopicHadithItem> = withContext(Dispatchers.IO) {
        if (normalizedName.isBlank()) return@withContext emptyList()
        val db = hadithDb.ensureDatabaseReady()
        val where = if (!collectionFilter.isNullOrBlank()) "h.cid = ?" else ""
        val args = if (!collectionFilter.isNullOrBlank()) arrayOf(collectionFilter) else null
        val sql = buildString {
            append("SELECT ")
            append(HadithDatabaseManager.CATALOG_SELECT_COLUMNS)
            append(" FROM hadiths h ")
            append("LEFT JOIN collections c ON c.cid = h.cid ")
            append("LEFT JOIN books b ON b.cid = h.cid AND b.bkey = h.bkey ")
            if (where.isNotBlank()) append("WHERE ").append(where).append(' ')
            append("ORDER BY h.row_id")
        }
        val result = ArrayList<TopicHadithItem>(minOf(limit, 120))
        db.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) {
                val cid = cursor.getString(2)
                val nar = cursor.getString(9)
                val isnad = cursor.getString(10)
                val light = CatalogItem(cid = cid, nar = nar, isnad = isnad)
                val resolved = resolveCanonicalArabicNarrator(light) ?: continue
                if (ArabicNormalizer.normalize(resolved) != normalizedName) continue
                val item = hadithDb.getCatalogItemByRowCursor(cursor, computeNorm = false)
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
                val db = hadithDb.ensureDatabaseReady()
                val pool = queryAllCatalogItems(
                    db = db,
                    whereClause = "h.cid = ?",
                    whereArgs = arrayOf(targetValue),
                    orderBy = "RANDOM()",
                    limit = 60
                )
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

    suspend fun getBooksForCollection(collectionId: String): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        if (collectionId.isBlank()) return@withContext emptyList()
        val db = hadithDb.ensureDatabaseReady()
        val list = ArrayList<Pair<String, String>>(64)
        db.rawQuery(
            "SELECT bkey, title FROM books WHERE cid = ? ORDER BY book_order",
            arrayOf(collectionId)
        ).use { c ->
            while (c.moveToNext()) {
                val bkey = c.getString(0)
                val title = c.getString(1).ifBlank { "الكتاب $bkey" }
                list.add(bkey to title)
            }
        }
        list.sortedWith(
            compareBy<Pair<String, String>>(
                {
                    val k = it.first.lowercase()
                    when {
                        k == "introduction" || k == "intro" || k == "0" -> -1
                        else -> k.toIntOrNull() ?: extractNumericOrder(k)
                    }
                },
                { it.first }
            )
        )
    }

    private fun buildUniqueWirdPool(
        items: List<CatalogItem>,
        sourceMode: String,
        collectionId: String?,
        bookKey: String?
    ): List<CatalogItem> {
        val rawPool = items.filter { item ->
            if (item.txt.isBlank()) return@filter false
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

    private fun queryScopedWirdItems(
        db: SQLiteDatabase,
        sourceMode: String,
        collectionId: String?,
        bookKey: String?
    ): List<CatalogItem> {
        return when (sourceMode) {
            "collection" -> if (!collectionId.isNullOrBlank()) {
                queryAllCatalogItems(db, "h.cid = ?", arrayOf(collectionId))
            } else emptyList()
            "book" -> if (!collectionId.isNullOrBlank() && !bookKey.isNullOrBlank()) {
                queryAllCatalogItems(db, "h.cid = ? AND h.bkey = ?", arrayOf(collectionId, bookKey))
            } else emptyList()
            else -> queryAllCatalogItems(db)
        }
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
    ): WirdPickResult = withContext(Dispatchers.IO) {
        val db = hadithDb.ensureDatabaseReady()
        val scopedItems = queryScopedWirdItems(db, sourceMode, collectionId, bookKey)
        pickWirdHadithsFromItems(
            items = scopedItems,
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
    ): WirdPickResult = withContext(Dispatchers.IO) {
        val db = hadithDb.ensureDatabaseReady()
        val scopedItems = queryScopedWirdItems(db, sourceMode, collectionId, bookKey)
        if (scopedItems.isEmpty()) return@withContext WirdPickResult()
        val uniquePool = buildUniqueWirdPool(scopedItems, sourceMode, collectionId, bookKey)
        if (uniquePool.isEmpty()) return@withContext WirdPickResult()

        val excludedUids = excludeUids.toHashSet()
        val byUid = scopedItems.associateBy { it.safeUid }
        val byId = scopedItems.associateBy { it.id }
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

    suspend fun sanitizeWirdQueueUids(uids: List<String>): List<String> = withContext(Dispatchers.IO) {
        if (uids.isEmpty()) return@withContext emptyList()
        val db = hadithDb.ensureDatabaseReady()
        val rows = queryCatalogItemsByUids(db, uids, matchExtId = true)
        val byUid = rows.associateBy { it.safeUid }
        val byId = rows.associateBy { it.id }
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
        val db = hadithDb.ensureDatabaseReady()
        val rows = queryCatalogItemsByUids(db, uids, matchExtId = true)
        val byUid = rows.associateBy { it.safeUid }
        val byId = rows.associateBy { it.id }
        uids.mapNotNull { uid ->
            val item = byUid[uid] ?: byId[uid] ?: return@mapNotNull null
            Pair(item.toHadith(), item.cname)
        }
    }

    suspend fun getAllKnownUids(): Set<String> = withContext(Dispatchers.IO) {
        val db = hadithDb.ensureDatabaseReady()
        val out = HashSet<String>(95_000)
        db.rawQuery("SELECT id, ext_id FROM hadiths", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val extId = c.getString(1)
                if (id.isNotBlank()) out.add(id)
                if (extId.isNotBlank()) out.add(extId)
            }
        }
        out
    }

    suspend fun getValidUidsByCollection(): Map<String, Set<String>> = withContext(Dispatchers.IO) {
        val db = hadithDb.ensureDatabaseReady()
        val out = HashMap<String, HashSet<String>>(24)
        db.rawQuery("SELECT cid, id FROM hadiths", null).use { c ->
            while (c.moveToNext()) {
                val cid = c.getString(0)
                val id = c.getString(1)
                if (cid.isNotBlank() && id.isNotBlank()) {
                    out.getOrPut(cid) { HashSet() }.add(id)
                }
            }
        }
        out
    }

    suspend fun getValidUidsForQudsi(): Set<String> = withContext(Dispatchers.IO) {
        val db = hadithDb.ensureDatabaseReady()
        val out = HashSet<String>(300)
        val sql = """
            SELECT id FROM hadiths
            WHERE cid = 'qudsi40'
               OR tids LIKE '%qudsi%'
               OR matn LIKE '%قال الله%'
               OR matn LIKE '%يقول الله%'
               OR isnad LIKE '%قال الله%'
               OR isnad LIKE '%يقول الله%'
        """.trimIndent()
        db.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                out.add(c.getString(0))
            }
        }
        out
    }

    suspend fun getValidUidsForBook(collectionId: String, bookKey: String): Set<String> = withContext(Dispatchers.IO) {
        if (collectionId.isBlank() || bookKey.isBlank()) return@withContext emptySet()
        val db = hadithDb.ensureDatabaseReady()
        val out = HashSet<String>()
        db.rawQuery(
            "SELECT id FROM hadiths WHERE cid = ? AND bkey = ?",
            arrayOf(collectionId, bookKey)
        ).use { c ->
            while (c.moveToNext()) {
                out.add(c.getString(0))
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
