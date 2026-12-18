package com.example.mishkat.data.model

import com.example.mishkat.data.search.ArabicNormalizer
import com.google.gson.annotations.SerializedName

enum class HadithType(val label: String) {
    PROPHETIC("حديث نبوي"),
    QUDSI("حديث قدسي"),
    ATHAR("أثر / موقوف"),
    DHIKR("ذكر ودعاء"),
    CHAPTER_HEADING("عنوان باب")
}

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

    /**
     * Clean Isnad chain when present and distinct from Matn.
     * Handles legacy records where isnad_ar erroneously duplicated fullText alongside a valid matn_ar.
     */
    val resolvedIsnad: String?
        get() {
            val rawIsnad = isnadAr?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val rawText = textAr?.trim().orEmpty()
            val rawMatn = matnAr?.trim().orEmpty()
            if (rawText.isNotEmpty() && rawIsnad == rawText && rawMatn.isNotEmpty()) {
                val matnIdx = rawText.indexOf(rawMatn)
                if (matnIdx > 0) {
                    return rawText.substring(0, matnIdx).trimEnd(' ', '\t', '"', '«', '“', '{').trim().takeIf { it.isNotBlank() }
                }
                return null
            }
            return rawIsnad
        }

    /**
     * Clean prophetic Matn when available. Never falls back to a standalone Isnad chain
     * when matnAr is blank and fullText contains nothing beyond resolvedIsnad.
     */
    val resolvedMatn: String?
        get() {
            val rawMatn = matnAr?.trim()?.takeIf { it.isNotBlank() }
            val isnad = resolvedIsnad
            val rawText = textAr?.trim()?.takeIf { it.isNotBlank() && it != "النص غير متاح" }
            if (rawMatn != null) {
                if (isnad != null && rawText != null && rawMatn == rawText && rawText.startsWith(isnad)) {
                    val stripped = rawText.removePrefix(isnad).trimStart(' ', ':', '«', '“', '"', '-', '—').trim()
                    if (stripped.isNotBlank()) return stripped
                }
                return rawMatn
            }
            if (rawText == null) return null
            if (isnad == null) return rawText
            if (rawText == isnad) return null
            if (rawText.startsWith(isnad)) {
                val remainder = rawText.removePrefix(isnad).trimStart(' ', ':', '،', '.', '-', '—').trim()
                return remainder.takeIf { it.length >= 6 }
            }
            return rawText
        }

    val hasSeparateIsnadAndMatn: Boolean
        get() {
            val i = resolvedIsnad ?: return false
            val m = resolvedMatn ?: return false
            return i != m
        }

    val hasMissingMatn: Boolean
        get() = resolvedMatn.isNullOrBlank()

    val isChapterHeadingOnly: Boolean
        get() {
            val norm = ArabicNormalizer.normalize(fullText)
            return isnadAr.isNullOrBlank() && norm.startsWith("باب ") && norm.length < 100
        }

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

    val hadithType: HadithType
        get() {
            if (isChapterHeadingOnly) return HadithType.CHAPTER_HEADING
            if (collectionId == "hisn") return HadithType.DHIKR

            val rawFull = "$fullText ${isnadAr.orEmpty()} ${closingAr.orEmpty()}"
            val normFull = ArabicNormalizer.normalize(rawFull)
            val normGrade = ArabicNormalizer.normalize(gradeAr)

            val isQudsi = collectionId == "qudsi40" ||
                (topicIds?.any { it == "qudsi" } == true) ||
                normFull.contains("قال الله تعالي") ||
                normFull.contains("قال الله عز وجل") ||
                normFull.contains("يقول الله تعالي") ||
                normFull.contains("يقول الله عز وجل") ||
                normFull.contains("يقول ربكم")
            if (isQudsi) return HadithType.QUDSI

            val explicitlyMawquf = normGrade.contains("موقوف") || normGrade.contains("مقطوع")
            if (explicitlyMawquf) return HadithType.ATHAR

            val hasProphet = rawFull.contains('ﷺ') ||
                collectionId == "nawawi40" ||
                collectionId == "shamail" ||
                normFull.contains("رسول الله") ||
                normFull.contains("صلي الله عليه وسلم") ||
                normFull.contains("قال النبي") ||
                normFull.contains("عن النبي") ||
                normFull.contains("ان النبي") ||
                normFull.contains("الي النبي") ||
                normFull.contains("مع النبي") ||
                normFull.contains("سمعت النبي") ||
                normFull.contains("رايت النبي") ||
                normFull.contains("اتي النبي") ||
                normFull.contains("سيل النبي") ||
                normFull.contains("سئل النبي") ||
                normFull.contains("نبي الله") ||
                normFull.contains("ابو القاسم")
            if (hasProphet) return HadithType.PROPHETIC

            val companionPrefixes = listOf(
                "قال عمر", "عن عمر", "قال ابن عمر", "عن ابن عمر",
                "قال ابن عباس", "عن ابن عباس", "قال ابن مسعود", "عن ابن مسعود",
                "قال علي", "عن علي", "قال ابو بكر", "عن ابي بكر",
                "قال عثمان", "عن عثمان", "قالت عايشه", "عن عايشه",
                "قال ابو هريره", "عن ابي هريره", "قال مالك", "عن مالك",
                "قال الحسن", "عن الحسن", "قال عطاء", "قال مجاهد",
                "قال قتاده", "قال ابراهيم النخعي", "قال سعيد بن المسيب",
                "عن نافع", "قال انس", "عن انس", "قال جابر", "عن جابر",
                "موقوف", "مقطوع"
            )
            val normStart = ArabicNormalizer.normalize(matnAr?.takeIf { it.isNotBlank() } ?: fullText)
            val isCompanionStatement = companionPrefixes.any { marker ->
                normStart.startsWith(marker) || normFull.contains(" $marker ")
            }
            return if (isCompanionStatement) HadithType.ATHAR else HadithType.PROPHETIC
        }

    val isAthar: Boolean
        get() = hadithType == HadithType.ATHAR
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
