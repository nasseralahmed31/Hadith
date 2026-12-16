package com.example.mishkat.data.search

import android.content.Context
import com.example.mishkat.data.model.CatalogItem
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.model.SearchResult
import com.example.mishkat.data.model.TopicItem
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

class SearchEngine(private val context: Context) {
    private val gson = Gson()
    private var catalog: List<CatalogItem>? = null
    private var topics: List<TopicItem>? = null

    val dictionary = listOf(
        "النيات", "النية", "الصلاة", "الصيام", "الزكاة", "الصدقة", "الوضوء", "الإيمان",
        "التوحيد", "الجنة", "النار", "الاستغفار", "الوالدين", "الأخلاق", "الصبر", "التوبة",
        "القرآن", "العلم", "العمرة", "الحج", "القدسية", "الرحمة", "البر", "الأمانة",
        "الصدق", "الظلم", "الربا", "النكاح", "الجهاد", "الدعاء", "الذكر", "الشفاعة"
    )

    suspend fun getTopics(): List<TopicItem> = withContext(Dispatchers.IO) {
        if (topics != null) return@withContext topics!!
        try {
            val json = context.assets.open("data/topics.json").bufferedReader().use { it.readText() }
            val type = object : TypeToken<List<TopicItem>>() {}.type
            topics = gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            topics = emptyList()
        }
        topics!!
    }

    private suspend fun ensureCatalogLoaded(): List<CatalogItem> = withContext(Dispatchers.IO) {
        if (catalog != null) return@withContext catalog!!
        try {
            val inputStream = context.assets.open("data/catalog.json.gz")
            val gzipStream = GZIPInputStream(inputStream)
            val reader = InputStreamReader(gzipStream, "UTF-8")
            val type = object : TypeToken<List<CatalogItem>>() {}.type
            catalog = gson.fromJson(reader, type) ?: emptyList()
            reader.close()
        } catch (e: Exception) {
            catalog = emptyList()
        }
        catalog!!
    }

    fun normalizeArabic(text: String?): String {
        if (text.isNullOrBlank()) return ""
        var s = text
        // Remove tashkeel (diacritics)
        s = s.replace(Regex("[\u064B-\u065F\u0670]"), "")
        // Normalize alef
        s = s.replace(Regex("[إأآا]"), "ا")
        // Normalize ya / alef maksura
        s = s.replace(Regex("[يى]"), "ي")
        // Normalize ta marbuta / ha
        s = s.replace('ة', 'ه')
        // Clean non-Arabic/alphanumeric characters
        s = s.replace(Regex("[^ء-يa-zA-Z0-9\\s]"), " ")
        return s.trim().replace(Regex("\\s+"), " ").lowercase()
    }

    suspend fun search(
        rawQuery: String,
        collectionFilter: String? = null,
        qudsiOnly: Boolean = false,
        gradeFilter: String? = null,
        maxResults: Int = 100
    ): Pair<List<SearchResult>, String?> = withContext(Dispatchers.Default) {
        val allItems = ensureCatalogLoaded()
        val queryNorm = normalizeArabic(rawQuery)
        if (queryNorm.isBlank()) {
            return@withContext Pair(emptyList(), null)
        }

        val words = queryNorm.split(" ").filter { it.length > 1 }
        val exactMatches = mutableListOf<SearchResult>()
        val partialMatches = mutableListOf<SearchResult>()
        val semanticMatches = mutableListOf<SearchResult>()

        val isSemanticQuery = queryNorm.contains("فضل") || queryNorm.contains("عن") ||
                queryNorm.contains("احاديث") || queryNorm.contains("حديث") ||
                queryNorm.contains("حكم") || queryNorm.contains("اجر")

        // Clean query terms for semantic comparison
        val semanticTerms = words.filter {
            it !in listOf("حديث", "عن", "فضل", "في", "ما", "هو", "الذي", "يتحدث", "احاديث", "اريد")
        }

        for (item in allItems) {
            // Apply collection filter
            if (!collectionFilter.isNullOrBlank() && item.cid != collectionFilter) continue
            // Apply Qudsi filter
            if (qudsiOnly && item.cid != "qudsi40" && !item.txt.contains("قال الله تعالى") && !item.txt.contains("يا عبادي")) continue
            // Apply grade filter
            if (!gradeFilter.isNullOrBlank() && !item.grd.contains(gradeFilter)) continue

            val normContent = item.norm

            // 1. Exact phrase match
            if (normContent.contains(queryNorm)) {
                exactMatches.add(SearchResult(item.toHadith(), item.cname, "🎯 تطابق نصي مباشر", 100))
                continue
            }

            // 2. Multi-word match (all words present anywhere in text)
            if (words.size > 1 && words.all { normContent.contains(it) }) {
                partialMatches.add(SearchResult(item.toHadith(), item.cname, "🔍 تطابق نصي شامل", 85))
                continue
            }

            // 3. Single word or subset match
            val matchedWordsCount = words.count { normContent.contains(it) }
            if (matchedWordsCount > 0 && matchedWordsCount >= (words.size / 2).coerceAtLeast(1)) {
                partialMatches.add(SearchResult(item.toHadith(), item.cname, "🔍 تطابق جزئي", 70 + matchedWordsCount * 5))
                continue
            }

            // 4. Semantic / Concept match
            if (isSemanticQuery && semanticTerms.isNotEmpty() && semanticTerms.any { normContent.contains(it) }) {
                semanticMatches.add(SearchResult(item.toHadith(), item.cname, "💡 تطابق موضوعي ودلالي", 60))
            }
        }

        // Combine results in priority order: Exact -> Partial -> Semantic
        val combined = (exactMatches + partialMatches + semanticMatches)
            .distinctBy { it.hadith.uniqueId }
            .sortedByDescending { it.relevanceScore }
            .take(maxResults)

        // Suggest spelling correction if no exact matches found
        var suggestion: String? = null
        if (exactMatches.isEmpty()) {
            for (w in words) {
                val candidate = dictionary.find { dictWord ->
                    val normDict = normalizeArabic(dictWord)
                    levenshtein(w, normDict) in 1..2
                }
                if (candidate != null) {
                    suggestion = candidate
                    break
                }
            }
        }

        Pair(combined, suggestion)
    }

    suspend fun getHadithsForTopic(topicId: String): List<Hadith> = withContext(Dispatchers.Default) {
        val topicList = getTopics()
        val targetTopic = topicList.find { it.id == topicId } ?: return@withContext emptyList()
        val allItems = ensureCatalogLoaded()
        val idSet = targetTopic.hadithIds.toSet()

        allItems.filter { it.id in idSet }.map { it.toHadith() }
    }

    suspend fun getDailyHadith(): Pair<Hadith, String> = withContext(Dispatchers.Default) {
        val allItems = ensureCatalogLoaded()
        if (allItems.isEmpty()) {
            return@withContext Pair(
                Hadith(
                    id = "1", hadithId = "1", reference = "صحيح البخاري ١",
                    inBookReference = "١", hadithNumber = "1", narrator = "عمر بن الخطاب رضي الله عنه",
                    textAr = "إنما الأعمال بالنيات، وإنما لكل امرئ ما نوى.",
                    matnAr = "إنما الأعمال بالنيات، وإنما لكل امرئ ما نوى.",
                    gradeAr = "صحيح", hadeethencId1 = "1", explanationId = "1", hadeethencId2 = "1"
                ),
                "صحيح البخاري"
            )
        }
        // Stable daily index based on day of year
        val dayOfYear = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
        val selectedItem = allItems[dayOfYear % allItems.size]
        Pair(selectedItem.toHadith(), selectedItem.cname)
    }

    private fun levenshtein(lhs: CharSequence, rhs: CharSequence): Int {
        val lhsLength = lhs.length
        val rhsLength = rhs.length
        var cost = Array(lhsLength + 1) { it }
        var newCost = Array(lhsLength + 1) { 0 }

        for (i in 1..rhsLength) {
            newCost[0] = i
            for (j in 1..lhsLength) {
                val match = if (lhs[j - 1] == rhs[i - 1]) 0 else 1
                val costReplace = cost[j - 1] + match
                val costInsert = cost[j] + 1
                val costDelete = newCost[j - 1] + 1
                newCost[j] = minOf(costInsert, costDelete, costReplace)
            }
            val swap = cost
            cost = newCost
            newCost = swap
        }
        return cost[lhsLength]
    }
}
