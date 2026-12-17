package com.example.mishkat.data.model

import com.google.gson.annotations.SerializedName

data class ManifestResponse(
    @SerializedName("total_hadiths") val totalHadiths: Int = 0,
    @SerializedName("collections") val collections: List<CollectionItem> = emptyList()
)

data class CollectionItem(
    @SerializedName("id") val id: String,
    @SerializedName("name_ar") val nameAr: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("hadith_count") val hadithCount: Int = 0,
    @SerializedName("book_count") val bookCount: Int = 0
) {
    val displayName: String get() = nameAr ?: name ?: id
}

data class CollectionDetail(
    @SerializedName("id") val id: String,
    @SerializedName("name_ar") val nameAr: String?,
    @SerializedName("hadith_count") val hadithCount: Int = 0,
    @SerializedName("books") val books: List<BookItem> = emptyList()
)

data class BookItem(
    @SerializedName("key") val key: String,
    @SerializedName("name_ar") val nameAr: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("hadith_count") val hadithCount: Int = 0,
    @SerializedName("pages") val pages: List<String> = emptyList()
) {
    val displayName: String get() = nameAr ?: name ?: "الكتاب $key"
}

data class Hadith(
    @SerializedName("uid") val uid: String? = null,
    @SerializedName("id") val id: String? = null,
    @SerializedName("hadith_id") val hadithId: String? = null,
    @SerializedName("collection_id") val collectionId: String? = null,
    @SerializedName("book_number") val bookNumber: String? = null,
    @SerializedName("book_name_ar") val bookNameAr: String? = null,
    @SerializedName("reference") val reference: String? = null,
    @SerializedName("in_book_reference") val inBookReference: String? = null,
    @SerializedName("hadith_number") val hadithNumber: Any? = null,
    @SerializedName("narrator") val narrator: String? = null,
    @SerializedName("text_ar") val textAr: String? = null,
    @SerializedName("isnad_ar") val isnadAr: String? = null,
    @SerializedName("matn_ar") val matnAr: String? = null,
    @SerializedName("closing_ar") val closingAr: String? = null,
    @SerializedName("grade_ar") val gradeAr: String? = null,
    @SerializedName("hadeethenc_id") val hadeethencId1: String? = null,
    @SerializedName("explanation_id") val explanationId: String? = null,
    @SerializedName("hadeethencId") val hadeethencId2: String? = null,
    @SerializedName("topic_ids") val topicIds: List<String>? = null
) {
    val uniqueId: String
        get() = uid?.takeIf { it.isNotBlank() }
            ?: id?.takeIf { it.isNotBlank() }
            ?: hadithId?.takeIf { it.isNotBlank() }
            ?: reference?.takeIf { it.isNotBlank() }
            ?: (textAr?.hashCode()?.toString() ?: "0")

    val fullText: String
        get() = textAr?.takeIf { it.isNotBlank() }
            ?: matnAr?.takeIf { it.isNotBlank() }
            ?: "النص غير متاح"

    val cleanGrade: String?
        get() {
            val g = gradeAr?.trim().orEmpty()
            return if (g.isBlank() || g == "حكم :" || g == "حكم:" || g == "-") null else g
        }

    val cleanNarrator: String?
        get() {
            val raw = narrator?.trim().orEmpty()
            val lower = raw.lowercase()
            val junk = setOf("", "it is", "it was", "narrated", "the prophet", "none")
            if (lower !in junk && raw.isNotBlank()) return raw
            return null
        }

    val displayNumber: String?
        get() = hadithNumber?.toString()?.trim()?.takeIf { it.isNotBlank() && it != "null" }

    val resolvedHadeethEncId: String?
        get() = hadeethencId1?.takeIf { it.isNotBlank() }
            ?: explanationId?.takeIf { it.isNotBlank() }
            ?: hadeethencId2?.takeIf { it.isNotBlank() }
}

data class ExplanationResponse(
    @SerializedName("id") val id: String?,
    @SerializedName("title") val title: String?,
    @SerializedName("explanation") val explanation: String?,
    @SerializedName("words_meanings") val wordsMeanings: List<WordMeaning>? = null,
    @SerializedName("hints") val hints: List<String>? = null,
    @SerializedName("reference") val reference: String?,
    @SerializedName("grade") val grade: String?,
    @SerializedName("attribution") val attribution: String?
)

data class WordMeaning(
    @SerializedName("word") val word: String?,
    @SerializedName("meaning") val meaning: String?
)
