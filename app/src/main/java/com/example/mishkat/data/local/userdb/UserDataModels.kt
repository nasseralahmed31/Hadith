package com.example.mishkat.data.local.userdb

import com.example.mishkat.data.search.ArabicNormalizer

/**
 * Shared identifier normalization for unique tag names (collapses whitespace, trims, normalizes Arabic forms).
 */
fun normalizeUserLabel(raw: String): String {
    val collapsed = raw.trim().replace(Regex("\\s+"), " ")
    return ArabicNormalizer.normalize(collapsed).ifBlank { collapsed.lowercase() }
}

/**
 * Palette keys for personal collections and tags. Concrete colors are resolved in UI theme for light & dark modes.
 */
object UserPalette {
    val colorKeys = listOf(
        "emerald",
        "gold",
        "teal",
        "indigo",
        "amber",
        "rose",
        "plum",
        "slate"
    )

    val iconKeys = listOf(
        "folder",
        "bookmark",
        "heart",
        "star",
        "book",
        "flag",
        "tag",
        "sparkles",
        "shield",
        "layers"
    )

    val colorLabels = mapOf(
        "emerald" to "زمردي",
        "gold" to "ذهبي",
        "teal" to "فيروزي",
        "indigo" to "نيلي",
        "amber" to "كهرماني",
        "rose" to "وردي داكن",
        "plum" to "بنفسجي",
        "slate" to "رمادي أزرق"
    )

    val iconLabels = mapOf(
        "folder" to "مجلد",
        "bookmark" to "علامة",
        "heart" to "قلب",
        "star" to "نجمة",
        "book" to "كتاب",
        "flag" to "راية",
        "tag" to "وسم",
        "sparkles" to "مميز",
        "shield" to "حفظ",
        "layers" to "مجموعة"
    )
}

data class HadithTag(
    val tagId: String,
    val name: String,
    val normalizedName: String,
    val colorKey: String = "emerald",
    val iconKey: String = "tag",
    val isPreset: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val hadithCount: Int = 0
)

data class HadithTagLink(
    val tagId: String,
    val hadithUid: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class PersonalCollection(
    val collectionId: String,
    val name: String,
    val description: String = "",
    val iconKey: String = "folder",
    val colorKey: String = "emerald",
    val isPinned: Boolean = false,
    val sortOrder: Int = 0,
    val usageCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val hadithCount: Int = 0
)

data class CollectionHadithLink(
    val collectionId: String,
    val hadithUid: String,
    val sortOrder: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
)

data class ReadStateRecord(
    val hadithUid: String,
    val firstReadAt: Long,
    val lastReadAt: Long,
    val readCount: Int = 1,
    val collectionId: String? = null,
    val bookKey: String? = null
)

data class LastReadingPosition(
    val collectionId: String,
    val collectionName: String,
    val bookKey: String,
    val bookName: String,
    val pageIndex: Int = 0,
    val hadithUid: String? = null,
    val scrollOffset: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

data class BookBookmarkRecord(
    val scopeKey: String,
    val scopeType: String, // collection, book, qudsi, topic, narrator
    val lastHadithId: String,
    val lastIndex: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

data class ClampedProgress(
    val safeReadCount: Int,
    val totalCount: Int,
    val percentage: Int
) {
    val fraction: Float
        get() = if (totalCount <= 0) 0f else (safeReadCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    val isCompleted: Boolean
        get() = totalCount > 0 && safeReadCount >= totalCount
}

data class ResumeTarget(
    val targetIndex: Int,
    val targetHadithId: String?,
    val isFirstTime: Boolean,
    val isCompleted: Boolean
)

data class BookReadStats(
    val collectionId: String,
    val bookKey: String,
    val totalCount: Int,
    val readCount: Int,
    val lastReadHadithUid: String? = null,
    val lastReadAt: Long = 0L
) {
    val safeTotalCount: Int
        get() = totalCount.coerceAtLeast(0)
    val safeReadCount: Int
        get() = readCount.coerceIn(0, safeTotalCount)
    val percentage: Int
        get() = if (safeTotalCount <= 0) 0 else kotlin.math.round((safeReadCount.toFloat() / safeTotalCount.toFloat()) * 100f).toInt().coerceIn(0, 100)
    val fraction: Float
        get() = if (safeTotalCount <= 0) 0f else (safeReadCount.toFloat() / safeTotalCount.toFloat()).coerceIn(0f, 1f)
    val unreadCount: Int
        get() = (safeTotalCount - safeReadCount).coerceAtLeast(0)
}

enum class MemorizationStatus(val key: String, val labelAr: String) {
    IN_PROGRESS("in_progress", "قيد الحفظ"),
    REVIEWING("reviewing", "قيد المراجعة"),
    MASTERED("mastered", "متقن");

    companion object {
        fun fromKey(key: String?): MemorizationStatus =
            entries.find { it.key == key } ?: IN_PROGRESS
    }
}

enum class ReviewResult(val key: String, val labelAr: String) {
    EASY("easy", "سهل ومتقن"),
    GOOD("good", "جيد"),
    HARD("hard", "يحتاج مراجعة"),
    FORGOT("forgot", "نسيت / إعادة");

    companion object {
        fun fromKey(key: String?): ReviewResult =
            entries.find { it.key == key } ?: GOOD
    }
}

data class MemorizationItem(
    val hadithUid: String,
    val collectionName: String = "",
    val status: MemorizationStatus = MemorizationStatus.IN_PROGRESS,
    val masteryLevel: Int = 0, // 0..100
    val reviewCount: Int = 0,
    val correctCount: Int = 0,
    val nextReviewAt: Long = System.currentTimeMillis() + 86_400_000L,
    val lastReviewedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isDue: Boolean
        get() = nextReviewAt <= System.currentTimeMillis()
}

data class ReviewLogRecord(
    val logId: String,
    val hadithUid: String,
    val result: ReviewResult,
    val masteryAfter: Int,
    val notes: String = "",
    val reviewedAt: Long = System.currentTimeMillis()
)

data class SearchHistoryRecord(
    val queryNorm: String,
    val queryText: String,
    val searchedAt: Long = System.currentTimeMillis()
)

enum class BackupScope(val key: String, val labelAr: String) {
    ALL("all", "نسخة كاملة لبيانات المستخدم"),
    FAVORITES("favorites", "المفضلة فقط"),
    NOTES("notes", "الملاحظات الشخصية فقط"),
    TAGS("tags", "الوسوم وروابطها فقط"),
    COLLECTIONS("collections", "المجموعات الشخصية فقط"),
    MEMORIZATION("memorization", "الحفظ وسجل المراجعة فقط");

    companion object {
        fun fromKey(key: String?): BackupScope =
            entries.find { it.key == key } ?: ALL
    }
}

enum class BackupRestoreMode(val key: String, val labelAr: String) {
    MERGE("merge", "دمج مع البيانات الحالية"),
    REPLACE("replace", "استبدال البيانات الحالية")
}

data class AutoBackupConfig(
    val enabled: Boolean = false,
    val intervalDays: Int = 7,
    val maxBackupsToKeep: Int = 5
)

data class BackupOperationLog(
    val logId: String,
    val timestamp: Long,
    val operationType: String, // create, export, import, restore, delete, auto_backup
    val fileName: String,
    val fileSizeBytes: Long,
    val affectedCount: Int,
    val status: String, // success, failed, rejected
    val errorDetails: String = "",
    val detailsSummary: String = ""
)

data class OrphanedUserDataSummary(
    val orphanedFavoriteUids: List<String> = emptyList(),
    val orphanedBookmarkUids: List<String> = emptyList(),
    val orphanedNoteUids: List<String> = emptyList(),
    val orphanedTagLinkUids: List<String> = emptyList(),
    val orphanedCollectionLinkUids: List<String> = emptyList(),
    val orphanedReadStateUids: List<String> = emptyList(),
    val orphanedMemorizationUids: List<String> = emptyList()
) {
    val allUniqueOrphanedUids: Set<String>
        get() = buildSet {
            addAll(orphanedFavoriteUids)
            addAll(orphanedBookmarkUids)
            addAll(orphanedNoteUids)
            addAll(orphanedTagLinkUids)
            addAll(orphanedCollectionLinkUids)
            addAll(orphanedReadStateUids)
            addAll(orphanedMemorizationUids)
        }
    val totalCount: Int get() = allUniqueOrphanedUids.size
}

object PresetTags {
    val defaults: List<HadithTag> = listOf(
        HadithTag("preset_aqeedah", "العقيدة والإيمان", normalizeUserLabel("العقيدة والإيمان"), "emerald", "shield", isPreset = true),
        HadithTag("preset_akhlaq", "الأخلاق والآداب", normalizeUserLabel("الأخلاق والآداب"), "gold", "heart", isPreset = true),
        HadithTag("preset_ibadah", "العبادات", normalizeUserLabel("العبادات"), "teal", "sparkles", isPreset = true),
        HadithTag("preset_muamalat", "المعاملات", normalizeUserLabel("المعاملات"), "indigo", "layers", isPreset = true),
        HadithTag("preset_dua", "الأذكار والدعاء", normalizeUserLabel("الأذكار والدعاء"), "amber", "star", isPreset = true),
        HadithTag("preset_tazkiyah", "الرقائق والتزكية", normalizeUserLabel("الرقائق والتزكية"), "plum", "book", isPreset = true),
        HadithTag("preset_ilm", "العلم وطلب الفائدة", normalizeUserLabel("العلم وطلب الفائدة"), "slate", "bookmark", isPreset = true),
        HadithTag("preset_family", "الأسرة وبر الوالدين", normalizeUserLabel("الأسرة وبر الوالدين"), "rose", "flag", isPreset = true)
    )
}
