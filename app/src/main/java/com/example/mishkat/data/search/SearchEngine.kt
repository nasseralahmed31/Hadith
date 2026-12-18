package com.example.mishkat.data.search

import android.content.Context
import android.util.Log
import com.example.mishkat.data.model.*
import com.example.mishkat.data.repository.HadithRepository
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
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
        @Volatile private var catalog: List<CatalogItem>? = null
        @Volatile private var catalogByUid: Map<String, CatalogItem>? = null
        @Volatile private var catalogById: Map<String, CatalogItem>? = null
        @Volatile private var topics: List<TopicItem>? = null
        @Volatile private var narratorsIndex: List<NarratorIndexItem>? = null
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

    suspend fun getEncyclopediaCategories(): List<EncyclopediaCategory> {
        val list = getTopics()
        return list.groupBy { it.categoryId.ifBlank { it.category } }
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

    private suspend fun ensureCatalogLoaded(): List<CatalogItem> = withContext(Dispatchers.IO) {
        catalog?.let { return@withContext it }
        loadMutex.withLock {
            catalog?.let { return@withContext it }
            val loaded: List<CatalogItem> = try {
                val pool = HashMap<String, String>(2048)
                fun intern(value: String): String =
                    if (value.isEmpty()) "" else pool.getOrPut(value) { value }

                openCatalogAssetStream().use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8), 65536).use { reader ->
                        JsonReader(reader).use { jr ->
                            val items = ArrayList<CatalogItem>(48_000)
                            jr.beginArray()
                            while (jr.hasNext()) {
                                val raw = gson.fromJson<CatalogItem>(jr, CatalogItem::class.java)
                                val pooledTids = if (raw.tids.isEmpty()) emptyList() else raw.tids.map { intern(it) }
                                val sharedMatn = if (raw.matn == raw.txt) raw.txt else raw.matn
                                items.add(
                                    raw.copy(
                                        cid = intern(raw.cid),
                                        cname = intern(raw.cname),
                                        bkey = intern(raw.bkey),
                                        bname = intern(raw.bname),
                                        matn = sharedMatn,
                                        grd = intern(raw.grd),
                                        tids = pooledTids
                                    )
                                )
                            }
                            jr.endArray()
                            items
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("SearchEngine", "Failed to load catalog", e)
                emptyList()
            }
            if (loaded.isNotEmpty()) {
                catalog = loaded
                catalogByUid = loaded.associateBy { it.safeUid }
                catalogById = loaded.associateBy { it.id }
            }
            loaded
        }
    }

    fun normalizeArabic(text: String?): String = ArabicNormalizer.normalize(text)

    suspend fun getHadithByUid(uidOrId: String): Pair<Hadith, String>? = withContext(Dispatchers.IO) {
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
        limit: Int = 60
    ): SearchResponse = withContext(Dispatchers.Default) {
        val startMs = System.currentTimeMillis()
        val allItems = ensureCatalogLoaded()
        val queryNorm = ArabicNormalizer.normalize(rawQuery)
        if (queryNorm.isBlank()) {
            return@withContext SearchResponse(emptyList(), 0, null, emptyList(), 0L)
        }

        val withinNorm = ArabicNormalizer.normalize(withinQuery)
        val withinTokens = if (withinNorm.isNotBlank()) ArabicNormalizer.extractContentTokens(withinNorm) else emptyList()
        val narratorFilterNorm = ArabicNormalizer.normalize(narratorFilter)

        val coreWords = ArabicNormalizer.extractContentTokens(queryNorm)
        val coreStems = coreWords.map { ArabicNormalizer.stemArabicToken(it) }.distinct()
        val semanticConcepts = ArabicNormalizer.expandSemanticConcepts(coreWords)

        val trimmedRaw = rawQuery.trim()
        val isNumericQuery = trimmedRaw.all { it.isDigit() }
        val prefilterTokens = (coreWords + coreStems + semanticConcepts).distinct().filter { it.length >= 2 }
        val scoredResults = ArrayList<SearchResult>(minOf(limit * 3, 400))

        for (item in allItems) {
            if (!collectionFilter.isNullOrBlank() && item.cid != collectionFilter) continue
            if (qudsiOnly && item.cid != "qudsi40" &&
                !item.txt.contains("قال الله") &&
                !item.txt.contains("يقول الله") &&
                "qudsi" !in item.tids
            ) continue
            if (!gradeFilter.isNullOrBlank() && !item.grd.contains(gradeFilter)) continue
            if (!topicFilter.isNullOrBlank() && topicFilter !in item.tids) continue

            val normContent = item.norm
            if (narratorFilterNorm.isNotBlank()) {
                if (!normContent.contains(narratorFilterNorm)) continue
            }

            if (withinTokens.isNotEmpty() && !withinTokens.all { containsWholeOrStem(normContent, it) }) {
                continue
            }

            val numericHit = isNumericQuery && item.num.trim() == trimmedRaw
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

            val normTxtOnly = ArabicNormalizer.normalize(item.txt)
            val normMeta = ArabicNormalizer.normalize("${item.nar} ${item.bname} ${item.cname} ${item.ref} ${item.num}")

            var score = 0
            var matchLabel = ""
            val matchedForHighlight = mutableListOf<String>()

            // Tier 1: Exact hadith number or direct phrase match in text or metadata
            if (numericHit) {
                score = 1200
                matchLabel = "تطابق رقم الحديث"
                matchedForHighlight.add(trimmedRaw)
            } else if (normTxtOnly.contains(queryNorm)) {
                score = 1050
                matchLabel = "تطابق نصي مباشر"
                matchedForHighlight.addAll(coreWords)
            } else if (normMeta.contains(queryNorm)) {
                score = 980
                matchLabel = "تطابق في المصدر أو الراوي"
                matchedForHighlight.addAll(coreWords)
            } else if (coreWords.size >= 2 && coreWords.all { containsWord(normContent, it) }) {
                // Tier 2: All core words present anywhere (scattered words)
                val exactWordsInText = coreWords.count { containsWord(normTxtOnly, it) }
                score = 800 + exactWordsInText * 25
                matchLabel = "تطابق الكلمات"
                matchedForHighlight.addAll(coreWords)
            } else {
                // Tier 3: Stemmed / morphological & subset match
                val directWordHits = coreWords.filter { containsWord(normContent, it) }
                val stemHits = if (directWordHits.size < coreWords.size) {
                    coreStems.filter { stem -> containsStemToken(normContent, stem) }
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
                    // Tier 4: Offline Semantic / Synonym & Concept expansion
                    val conceptHits = semanticConcepts.filter { containsWord(normTxtOnly, it) }
                    if (conceptHits.isNotEmpty()) {
                        score = 260 + minOf(conceptHits.size, 4) * 35
                        matchLabel = "تطابق معنوي ودلالي"
                        matchedForHighlight.addAll(conceptHits.take(4))
                    }
                }
            }

            if (score > 0) {
                // Boost concise / primary collections lightly on tie
                if (item.cid == "bukhari" || item.cid == "muslim") score += 12
                scoredResults.add(
                    SearchResult(
                        hadith = item.toHadith(),
                        collectionId = item.cid,
                        collectionName = item.cname,
                        bookName = item.bname,
                        matchType = matchLabel,
                        relevanceScore = score,
                        matchedTerms = matchedForHighlight.distinct()
                    )
                )
            }
        }

        val deduplicated = scoredResults
            .sortedByDescending { it.relevanceScore }
            .distinctBy { it.hadith.uniqueId }

        val totalMatches = deduplicated.size
        val limited = deduplicated.take(limit)

        // Typo suggestion when no strong direct/all-word match was found
        var suggestion: String? = null
        if (deduplicated.none { it.relevanceScore >= 750 }) {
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

        SearchResponse(
            results = limited,
            totalMatches = totalMatches,
            spellingSuggestion = suggestion,
            queryTokensForHighlight = (coreWords + semanticConcepts.take(5)).distinct(),
            searchDurationMs = System.currentTimeMillis() - startMs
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

    suspend fun getDailyHadith(): Pair<Hadith, String> = withContext(Dispatchers.Default) {
        val allItems = ensureCatalogLoaded()
        if (allItems.isEmpty()) {
            return@withContext Pair(fallbackHadith(), "صحيح البخاري")
        }
        val dayOfYear = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
        val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val idx = ((year * 367 + dayOfYear * 31) and 0x7FFFFFFF) % allItems.size
        val selected = allItems[idx]
        Pair(selected.toHadith(), selected.cname)
    }

    /**
     * Picks a random hadith efficiently without forcing a full catalog decompression if not yet loaded,
     * and avoids recently shown UIDs cleanly.
     */
    suspend fun getRandomHadith(
        excludeUids: Set<String>,
        repository: HadithRepository
    ): Pair<Hadith, String> = withContext(Dispatchers.IO) {
        val cached = catalog
        if (!cached.isNullOrEmpty()) {
            repeat(24) {
                val pick = cached[Random.nextInt(cached.size)]
                if (pick.safeUid !in excludeUids) {
                    return@withContext Pair(pick.toHadith(), pick.cname)
                }
            }
            val fallback = cached[Random.nextInt(cached.size)]
            return@withContext Pair(fallback.toHadith(), fallback.cname)
        }

        // Fast O(1) page-level random pick directly from manifest -> collection index -> single page
        try {
            val manifest = repository.getManifest()
            if (manifest.collections.isNotEmpty()) {
                repeat(10) {
                    val col = manifest.collections[Random.nextInt(manifest.collections.size)]
                    val detail = repository.getCollectionDetail(col.id)
                    val nonEmptyBooks = detail.books.filter { it.pages.isNotEmpty() }
                    if (nonEmptyBooks.isNotEmpty()) {
                        val book = nonEmptyBooks[Random.nextInt(nonEmptyBooks.size)]
                        val pagePath = book.pages[Random.nextInt(book.pages.size)]
                        val list = repository.getPageHadiths(pagePath)
                        if (list.isNotEmpty()) {
                            val candidates = list.filter { it.uniqueId !in excludeUids }
                            val chosen = if (candidates.isNotEmpty()) candidates.random() else list.random()
                            return@withContext Pair(chosen, col.displayName)
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        // Final fallback via catalog
        val loaded = ensureCatalogLoaded()
        if (loaded.isNotEmpty()) {
            val pick = loaded[Random.nextInt(loaded.size)]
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

    private fun cleanNarratorDisplayName(raw: String): String {
        var cleaned = ArabicNormalizer.stripTashkeelForDisplay(raw)
            .replace(Regex("\\s*(رضي الله عنه|رضي الله عنها|رضي الله عنهما|رضي الله عنهم|رحمه الله|قال|قالت|أن النبي|عن النبي|سمعت|سألت|رأيت).*$"), "")
            .replace(Regex("^(حدثنا|أخبرنا|وحدثنا|عن)\\s+"), "")
            .replace(Regex("\\s+"), " ")
            .trim(' ', ':', '،', '.', 'ـ', '-', '"', '«', '»')
        if (cleaned.length > 42) {
            cleaned = cleaned.take(42).substringBeforeLast(' ').trim()
        }
        return cleaned
    }

    private fun isValidNarratorName(cleaned: String): Boolean {
        if (cleaned.length < 4) return false
        val norm = ArabicNormalizer.normalize(cleaned)
        val blocked = setOf(
            "النبي", "رسول الله", "الله", "ابيه", "امه", "اخيه", "زوجته",
            "رجل", "امراه", "القوم", "الناس", "انه", "انها", "غير معروف"
        )
        if (norm in blocked || norm.startsWith("ان رسول") || norm.startsWith("قال رسول")) return false
        val words = norm.split(' ').filter { it.isNotBlank() }
        if (words.size > 5) return false
        return cleaned.any { it in '\u0621'..'\u064A' }
    }

    private val companionRules: List<Pair<Regex, String>> by lazy {
        listOf(
            Regex("""abu\s*hur[aei]+r+a[hy]?""") to "أبو هريرة",
            Regex("""(a'?i?sha[h]?|'?aishah|\bisha\b)""") to "عائشة بنت أبي بكر",
            Regex("""\banas\b""") to "أنس بن مالك",
            Regex("""ibn\s*[`']?abbas|abdullah\s+(bin|ibn)\s+[`']?abbas""") to "عبد الله بن عباس",
            Regex("""ibn\s*[`']?umar|abdullah\s+(bin|ibn)\s+[`']?umar""") to "عبد الله بن عمر",
            Regex("""ibn\s*[`']?mas[`']?ud|abdullah\s+(bin|ibn)\s+mas[`']?ud""") to "عبد الله بن مسعود",
            Regex("""abdullah\s+(bin|ibn)\s+[`']?amr""") to "عبد الله بن عمرو بن العاص",
            Regex("""\bjabir\b""") to "جابر بن عبد الله",
            Regex("""abu\s*sa[`']?(id|eed)""") to "أبو سعيد الخدري",
            Regex("""abu\s*musa""") to "أبو موسى الأشعري",
            Regex("""\bali\s+(bin|ibn)\s+ab[iu]\s*talib|\bali\b""") to "علي بن أبي طالب",
            Regex("""\bumar\b""") to "عمر بن الخطاب",
            Regex("""abu\s*dharr""") to "أبو ذر الغفاري",
            Regex("""umm\s*salamah|umm\s*salama""") to "أم سلمة",
            Regex("""al-?bara\b""") to "البراء بن عازب",
            Regex("""sahl\s+(bin|ibn)\s+sa[`']?d""") to "سهل بن سعد",
            Regex("""hudha?y?fa[h]?""") to "حذيفة بن اليمان",
            Regex("""abu\s*qatada[h]?""") to "أبو قتادة",
            Regex("""abu\s*bakr""") to "أبو بكر الصديق",
            Regex("""\buthman\b""") to "عثمان بن عفان",
            Regex("""\bmu[`']?adh\b""") to "معاذ بن جبل",
            Regex("""\bnafi[`']?\b""") to "نافع مولى ابن عمر",
            Regex("""\bmalik\b""") to "الإمام مالك",
            Regex("""zayd\s+(bin|ibn)\s+khalid""") to "زيد بن خالد الجهني",
            Regex("""zayd\s+(bin|ibn)\s+thabit""") to "زيد بن ثابت",
            Regex("""zayd\s+(bin|ibn)\s+arqam""") to "زيد بن أرقم",
            Regex("""salman""") to "سلمان الفارسي",
            Regex("""\bbilal\b""") to "بلال بن رباح",
            Regex("""abu\s*mas[`']?ud""") to "أبو مسعود الأنصاري",
            Regex("""abu\s*ayyub""") to "أبو أيوب الأنصاري",
            Regex("""abu\s*darda""") to "أبو الدرداء",
            Regex("""abu\s*talha""") to "أبو طلحة الأنصاري",
            Regex("""abu\s*umamah|abu\s*umama""") to "أبو أمامة الباهلي",
            Regex("""abu\s*shuraih|abu\s*shurayh""") to "أبو شريح الخزاعي",
            Regex("""abu\s*barza""") to "أبو برزة الأسلمي",
            Regex("""abu\s*sa[`']?labah|abu\s*tha[`']?labah""") to "أبو ثعلبة الخشني",
            Regex("""sa[`']?d\s+(bin|ibn)\s+abi\s*waqqas""") to "سعد بن أبي وقاص",
            Regex("""al-?mughirah|mughirah\s+(bin|ibn)\s+shu[`']?bah""") to "المغيرة بن شعبة",
            Regex("""jarir\s+(bin|ibn)\s+abdullah|\bjarir\b""") to "جرير بن عبد الله",
            Regex("""ammar\s+(bin|ibn)\s+yasir""") to "عمار بن ياسر",
            Regex("""ubayy?\s+(bin|ibn)\s+ka[`']?b""") to "أبي بن كعب",
            Regex("""ubadah\s+(bin|ibn)\s+as-?samit""") to "عبادة بن الصامت",
            Regex("""\bnu[`']?man\s+(bin|ibn)\s+bashir""") to "النعمان بن بشير",
            Regex("""\badiyy?\s+(bin|ibn)\s+hatim""") to "عدي بن حاتم",
            Regex("""\bmu[`']?awiyah""") to "معاوية بن أبي سفيان",
            Regex("""\basma\b""") to "أسماء بنت أبي بكر",
            Regex("""\bhafsa[h]?\b""") to "حفصة بنت عمر",
            Regex("""umm\s*habibah|umm\s*habiba""") to "أم حبيبة",
            Regex("""umm\s*atiyy?a[h]?""") to "أم عطية الأنصارية",
            Regex("""umm\s*hani""") to "أم هانئ",
            Regex("""\bmaimunah|\bmaymunah""") to "ميمونة بنت الحارث",
            Regex("""\bka[`']?b\s+(bin|ibn)\s+malik""") to "كعب بن مالك",
            Regex("""\bthabit\b|\bthauban|\bthawban""") to "ثوبان مولى رسول الله",
            Regex("""\buqbah\s+(bin|ibn)\s+amir""") to "عقبة بن عامر",
            Regex("""\bsamurah\s+(bin|ibn)\s+jundub""") to "سمرة بن جندب",
            Regex("""\bimran\s+(bin|ibn)\s+husain|\bimran\s+(bin|ibn)\s+husayn""") to "عمران بن حصين",
            Regex("""\bma[`']?qil\s+(bin|ibn)\s+yasar""") to "معقل بن يسار",
            Regex("""\bwa[`']?il\s+(bin|ibn)\s+hujr""") to "وائل بن حجر",
            Regex("""\bsalamah\s+(bin|ibn)\s+al-?akw""") to "سلمة بن الأكوع",
            Regex("""\bkhabbab\b""") to "خباب بن الأرت",
            Regex("""\bshaddad\s+(bin|ibn)\s+aws""") to "شداد بن أوس",
            Regex("""\bawf\s+(bin|ibn)\s+malik""") to "عوف بن مالك",
            Regex("""\bburaidah|\bburaydah""") to "بريدة بن الحصيب",
            Regex("""\bhasan\s+(bin|ibn)\s+ali""") to "الحسن بن علي",
            Regex("""\bhusain\s+(bin|ibn)\s+ali|\bhusayn\s+(bin|ibn)\s+ali""") to "الحسين بن علي",
            Regex("""\bzubair\b|\bzubayr\b""") to "الزبير بن العوام",
            Regex("""\btalhah?\b""") to "طلحة بن عبيد الله",
            Regex("""\babdur\s*rahman\s+(bin|ibn)\s+awf""") to "عبد الرحمن بن عوف"
        )
    }

    private val arabicNarratorRegex = Regex(
        """عن\s+([\u0621-\u064A\s]{4,36}?)(?:\s+(?:رضي الله عن|قال|قالت|سمعت|ان النبي|عن النبي|انه|انها|يقول|،|:))"""
    )

    private fun resolveCanonicalArabicNarrator(item: CatalogItem): String? {
        val rawNar = item.nar.trim()
        if (rawNar.isNotBlank()) {
            if (rawNar.any { it in '\u0621'..'\u064A' }) {
                val cleaned = cleanNarratorDisplayName(rawNar)
                if (isValidNarratorName(cleaned)) return cleaned
            } else {
                val lower = rawNar.lowercase()
                val junk = listOf("god's messenger", "the prophet", "messenger of allah", "his father", "none", "unknown", "she said", "narrated")
                if (lower == "she" || junk.any { lower == it || lower.startsWith("that the ") }) {
                    // Fall through to Arabic isnad parsing
                } else {
                    for ((regex, arabicName) in companionRules) {
                        if (regex.containsMatchIn(lower)) return arabicName
                    }
                }
            }
        }

        val source = item.isnad.ifBlank { item.txt.take(140) }
        if (source.isNotBlank()) {
            val stripped = ArabicNormalizer.stripTashkeelForDisplay(source)
            val matches = arabicNarratorRegex.findAll(stripped).toList()
            for (match in matches.asReversed()) {
                val candidate = cleanNarratorDisplayName(match.groupValues[1])
                if (isValidNarratorName(candidate)) return candidate
            }
        }
        return null
    }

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
