package com.example.mishkat.data.backup

import com.example.mishkat.data.local.*
import com.example.mishkat.data.local.userdb.*

data class BackupTagRecord(
    val tagId: String,
    val name: String,
    val normalizedName: String,
    val colorKey: String = "emerald",
    val iconKey: String = "tag",
    val isPreset: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class BackupCollectionRecord(
    val collectionId: String,
    val name: String,
    val description: String = "",
    val iconKey: String = "folder",
    val colorKey: String = "emerald",
    val isPinned: Boolean = false,
    val sortOrder: Int = 0,
    val usageCount: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class BackupPayload(
    val favorites: List<SavedHadithRecord> = emptyList(),
    val bookmarks: List<BookmarkRecord> = emptyList(),
    val notes: List<NoteRecord> = emptyList(),
    val hadithNotes: List<HadithNoteEntry> = emptyList(),
    val tags: List<BackupTagRecord> = emptyList(),
    val tagLinks: List<HadithTagLink> = emptyList(),
    val collections: List<BackupCollectionRecord> = emptyList(),
    val collectionLinks: List<CollectionHadithLink> = emptyList(),
    val readStates: List<ReadStateRecord> = emptyList(),
    val readingHistory: List<SavedHadithRecord> = emptyList(),
    val readingProgress: List<ReadingProgressRecord> = emptyList(),
    val lastReadingPosition: LastReadingPosition? = null,
    val memorizationItems: List<MemorizationItem> = emptyList(),
    val reviewLogs: List<ReviewLogRecord> = emptyList(),
    val searchHistory: List<SearchHistoryRecord> = emptyList(),
    val preferences: AppPreferences? = null,
    val readingPlanStats: ReadingPlanStats? = null,
    val schedules: List<NotificationScheduleRecord> = emptyList()
)

data class BackupEnvelope(
    val format: String = BACKUP_FORMAT_ID,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val scope: String = BackupScope.ALL.key,
    val appVersion: String = "1.0",
    val createdAt: Long = System.currentTimeMillis(),
    val checksum: String = "",
    val payload: BackupPayload = BackupPayload()
) {
    companion object {
        const val BACKUP_FORMAT_ID = "mishkat_user_backup"
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class BackupPreview(
    val fileName: String,
    val fileSizeBytes: Long,
    val schemaVersion: Int,
    val scope: BackupScope,
    val createdAt: Long,
    val favoritesCount: Int,
    val bookmarksCount: Int,
    val notesCount: Int,
    val tagsCount: Int,
    val tagLinksCount: Int,
    val collectionsCount: Int,
    val collectionLinksCount: Int,
    val memorizationCount: Int,
    val reviewLogsCount: Int,
    val readStatesCount: Int,
    val readingHistoryCount: Int,
    val hasPreferences: Boolean,
    val hasLastPosition: Boolean,
    val searchHistoryCount: Int,
    val integrityValid: Boolean,
    val conflicts: List<ConflictItem> = emptyList(),
    val newItemsEstimate: Int = 0,
    val existingItemsEstimate: Int = 0
) {
    val totalEntities: Int
        get() = favoritesCount + bookmarksCount + notesCount + tagsCount + tagLinksCount +
            collectionsCount + collectionLinksCount + memorizationCount + reviewLogsCount +
            readStatesCount + readingHistoryCount + searchHistoryCount + (if (hasPreferences) 1 else 0)
}

data class ConflictItem(
    val entityType: String, // note, tag, collection, memorization, preference
    val entityLabel: String,
    val localSummary: String,
    val backupSummary: String,
    val resolutionRule: String
)

sealed class BackupValidationResult {
    data class Valid(
        val envelope: BackupEnvelope,
        val preview: BackupPreview
    ) : BackupValidationResult()

    data class Invalid(
        val reasonAr: String,
        val details: String = ""
    ) : BackupValidationResult()
}

data class ImportReport(
    val mode: BackupRestoreMode,
    val scope: BackupScope,
    val fileName: String,
    val addedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int,
    val unlinkedOrphanCount: Int,
    val conflictsKeptLocalCount: Int,
    val success: Boolean,
    val messageAr: String
)

data class BackupFileInfo(
    val fileName: String,
    val absolutePath: String,
    val createdAt: Long,
    val fileSizeBytes: Long,
    val schemaVersion: Int,
    val scope: BackupScope,
    val favoritesCount: Int,
    val notesCount: Int,
    val tagsCount: Int,
    val collectionsCount: Int,
    val readStatesCount: Int,
    val memorizationCount: Int,
    val reviewLogsCount: Int,
    val integrityValid: Boolean,
    val isAutoBackup: Boolean
)
