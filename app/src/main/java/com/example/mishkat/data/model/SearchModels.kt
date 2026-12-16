package com.example.mishkat.data.model

import com.google.gson.annotations.SerializedName

data class CatalogItem(
    @SerializedName("id") val id: String,
    @SerializedName("cid") val cid: String,
    @SerializedName("cname") val cname: String,
    @SerializedName("bkey") val bkey: String,
    @SerializedName("ref") val ref: String,
    @SerializedName("num") val num: String,
    @SerializedName("nar") val nar: String,
    @SerializedName("txt") val txt: String,
    @SerializedName("norm") val norm: String,
    @SerializedName("grd") val grd: String,
    @SerializedName("enc") val enc: String,
    @SerializedName("page") val page: String,
    @SerializedName("idx") val idx: Int
) {
    fun toHadith(): Hadith {
        return Hadith(
            id = id,
            hadithId = id,
            reference = ref,
            inBookReference = ref,
            hadithNumber = num,
            narrator = nar,
            textAr = txt,
            matnAr = txt,
            gradeAr = grd,
            hadeethencId1 = enc,
            explanationId = enc,
            hadeethencId2 = enc
        )
    }
}

data class SearchResult(
    val hadith: Hadith,
    val collectionName: String,
    val matchType: String, // "تطابق نصي مباشر", "تطابق جزئي", "تطابق دلالي وموضوعي"
    val relevanceScore: Int
)

data class TopicItem(
    @SerializedName("id") val id: String,
    @SerializedName("title") val title: String,
    @SerializedName("desc") val desc: String,
    @SerializedName("icon") val icon: String,
    @SerializedName("category") val category: String,
    @SerializedName("hadith_count") val hadithCount: Int,
    @SerializedName("hadith_ids") val hadithIds: List<String>
)
