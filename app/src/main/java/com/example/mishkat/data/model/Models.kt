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
    @SerializedName("id") val id: String?,
    @SerializedName("hadith_id") val hadithId: String?,
    @SerializedName("reference") val reference: String?,
    @SerializedName("in_book_reference") val inBookReference: String?,
    @SerializedName("hadith_number") val hadithNumber: Any?,
    @SerializedName("narrator") val narrator: String?,
    @SerializedName("text_ar") val textAr: String?,
    @SerializedName("matn_ar") val matnAr: String?,
    @SerializedName("grade_ar") val gradeAr: String?,
    @SerializedName("hadeethenc_id") val hadeethencId1: String?,
    @SerializedName("explanation_id") val explanationId: String?,
    @SerializedName("hadeethencId") val hadeethencId2: String?
) {
    val uniqueId: String get() = id ?: hadithId ?: reference ?: (textAr?.hashCode()?.toString() ?: "0")
    val fullText: String get() = textAr ?: matnAr ?: "النص غير متاح"
    val resolvedHadeethEncId: String? get() = hadeethencId1 ?: explanationId ?: hadeethencId2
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
