package com.example.mishkat.data.model

import com.google.gson.annotations.SerializedName

data class CatalogItem(
    @SerializedName("uid") val uid: String = "",
    @SerializedName("id") val id: String = "",
    @SerializedName("cid") val cid: String = "",
    @SerializedName("cname") val cname: String = "",
    @SerializedName("bkey") val bkey: String = "",
    @SerializedName("bname") val bname: String = "",
    @SerializedName("ref") val ref: String = "",
    @SerializedName("num") val num: String = "",
    @SerializedName("nar") val nar: String = "",
    @SerializedName("txt") val txt: String = "",
    @SerializedName("isnad") val isnad: String = "",
    @SerializedName("matn") val matn: String = "",
    @SerializedName("close") val close: String = "",
    @SerializedName("norm") val norm: String = "",
    @SerializedName("grd") val grd: String = "",
    @SerializedName("enc") val enc: String = "",
    @SerializedName("page") val page: String = "",
    @SerializedName("idx") val idx: Int = 0,
    @SerializedName("tids") val tids: List<String> = emptyList()
) {
    val safeUid: String get() = uid.ifBlank { "$cid:$bkey:$page:$idx" }

    fun toHadith(): Hadith {
        return Hadith(
            uid = safeUid,
            id = id.ifBlank { safeUid },
            hadithId = id.ifBlank { safeUid },
            collectionId = cid,
            bookNumber = bkey,
            bookNameAr = bname.ifBlank { null },
            reference = ref.ifBlank { null },
            inBookReference = bname.ifBlank { ref.ifBlank { null } },
            hadithNumber = num.ifBlank { null },
            narrator = nar.ifBlank { null },
            textAr = txt,
            isnadAr = isnad.ifBlank { null },
            matnAr = matn.ifBlank { null },
            closingAr = close.ifBlank { null },
            gradeAr = grd.ifBlank { null },
            hadeethencId1 = enc.ifBlank { null },
            explanationId = enc.ifBlank { null },
            hadeethencId2 = enc.ifBlank { null },
            topicIds = tids
        )
    }
}

data class SearchResult(
    val hadith: Hadith,
    val collectionId: String,
    val collectionName: String,
    val bookName: String,
    val matchType: String,
    val relevanceScore: Int,
    val matchedTerms: List<String> = emptyList()
)

data class SearchResponse(
    val results: List<SearchResult>,
    val totalMatches: Int,
    val spellingSuggestion: String?,
    val queryTokensForHighlight: List<String>,
    val searchDurationMs: Long,
    val fetchDurationMs: Long = 0L,
    val rankDurationMs: Long = 0L,
    val offset: Int = 0
)

data class TopicItem(
    @SerializedName("id") val id: String,
    @SerializedName("category_id") val categoryId: String = "",
    @SerializedName("category") val category: String = "",
    @SerializedName("title") val title: String,
    @SerializedName("desc") val desc: String = "",
    @SerializedName("icon") val icon: String = "",
    @SerializedName("hadith_count") val hadithCount: Int = 0,
    @SerializedName("hadith_ids") val hadithIds: List<String> = emptyList()
)

data class EncyclopediaCategory(
    val id: String,
    val title: String,
    val topics: List<TopicItem>,
    val totalUniqueCount: Int
)

data class TopicHadithItem(
    val hadith: Hadith,
    val collectionId: String,
    val collectionName: String,
    val bookName: String
)

data class NarratorIndexItem(
    val name: String,
    val normalizedName: String,
    val hadithCount: Int,
    val topCollections: List<String> = emptyList()
)
