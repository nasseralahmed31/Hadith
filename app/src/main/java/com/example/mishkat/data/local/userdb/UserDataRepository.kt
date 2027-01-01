package com.example.mishkat.data.local.userdb

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.example.mishkat.data.local.*
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

sealed class TagMutationResult {
    data class Success(val tag: HadithTag) : TagMutationResult()
    data class Error(val messageAr: String) : TagMutationResult()
}

sealed class CollectionMutationResult {
    data class Success(val collection: PersonalCollection) : CollectionMutationResult()
    data class Error(val messageAr: String) : CollectionMutationResult()
}

data class AddHadithToCollectionResult(
    val added: Boolean,
    val alreadyExists: Boolean,
    val collectionName: String
)

/**
 * Unified local-first repository backed by [MishkatUserDatabase] (SQLite).
 * Keeps reactive [StateFlow]s synchronized immediately after every committed DB transaction.
 * All hadith associations use the Stable Hadith ID (`hadith.uniqueId` / `uid`).
 */
class UserDataRepository(
    val dbHelper: MishkatUserDatabase,
    deferInitialLoad: Boolean = false
) {
    constructor(context: Context, deferInitialLoad: Boolean = false) : this(
        dbHelper = MishkatUserDatabase.getInstance(context),
        deferInitialLoad = deferInitialLoad
    )

    internal val gson = Gson()
    internal val dbLock get() = dbHelper.dbLock

    private val _tagsFlow = MutableStateFlow<List<HadithTag>>(emptyList())
    val tagsFlow: StateFlow<List<HadithTag>> = _tagsFlow.asStateFlow()

    private val _hadithTagsMapFlow = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val hadithTagsMapFlow: StateFlow<Map<String, List<String>>> = _hadithTagsMapFlow.asStateFlow()

    private val _collectionsFlow = MutableStateFlow<List<PersonalCollection>>(emptyList())
    val collectionsFlow: StateFlow<List<PersonalCollection>> = _collectionsFlow.asStateFlow()

    private val _collectionLinksMapFlow = MutableStateFlow<Map<String, List<CollectionHadithLink>>>(emptyMap())
    val collectionLinksMapFlow: StateFlow<Map<String, List<CollectionHadithLink>>> = _collectionLinksMapFlow.asStateFlow()

    private val _hadithCollectionsMapFlow = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val hadithCollectionsMapFlow: StateFlow<Map<String, List<String>>> = _hadithCollectionsMapFlow.asStateFlow()

    private val _readStatesFlow = MutableStateFlow<Map<String, ReadStateRecord>>(emptyMap())
    val readStatesFlow: StateFlow<Map<String, ReadStateRecord>> = _readStatesFlow.asStateFlow()

    private val _lastReadingPositionFlow = MutableStateFlow<LastReadingPosition?>(null)
    val lastReadingPositionFlow: StateFlow<LastReadingPosition?> = _lastReadingPositionFlow.asStateFlow()

    private val _bookBookmarksFlow = MutableStateFlow<Map<String, BookBookmarkRecord>>(emptyMap())
    val bookBookmarksFlow: StateFlow<Map<String, BookBookmarkRecord>> = _bookBookmarksFlow.asStateFlow()

    private val _memorizationFlow = MutableStateFlow<List<MemorizationItem>>(emptyList())
    val memorizationFlow: StateFlow<List<MemorizationItem>> = _memorizationFlow.asStateFlow()

    private val _reviewLogsFlow = MutableStateFlow<List<ReviewLogRecord>>(emptyList())
    val reviewLogsFlow: StateFlow<List<ReviewLogRecord>> = _reviewLogsFlow.asStateFlow()

    private val _searchHistoryFlow = MutableStateFlow<List<SearchHistoryRecord>>(emptyList())
    val searchHistoryFlow: StateFlow<List<SearchHistoryRecord>> = _searchHistoryFlow.asStateFlow()

    private val _backupLogsFlow = MutableStateFlow<List<BackupOperationLog>>(emptyList())
    val backupLogsFlow: StateFlow<List<BackupOperationLog>> = _backupLogsFlow.asStateFlow()

    private val _autoBackupConfigFlow = MutableStateFlow(AutoBackupConfig())
    val autoBackupConfigFlow: StateFlow<AutoBackupConfig> = _autoBackupConfigFlow.asStateFlow()

    // Core legacy-compatible flows also backed by SQLite
    private val _favoritesFlow = MutableStateFlow<List<SavedHadithRecord>>(emptyList())
    val favoritesFlow: StateFlow<List<SavedHadithRecord>> = _favoritesFlow.asStateFlow()

    private val _bookmarksFlow = MutableStateFlow<List<BookmarkRecord>>(emptyList())
    val bookmarksFlow: StateFlow<List<BookmarkRecord>> = _bookmarksFlow.asStateFlow()

    private val _notesFlow = MutableStateFlow<List<NoteRecord>>(emptyList())
    val notesFlow: StateFlow<List<NoteRecord>> = _notesFlow.asStateFlow()

    private val _hadithNotesFlow = MutableStateFlow<List<HadithNoteEntry>>(emptyList())
    val hadithNotesFlow: StateFlow<List<HadithNoteEntry>> = _hadithNotesFlow.asStateFlow()

    private val _historyFlow = MutableStateFlow<List<SavedHadithRecord>>(emptyList())
    val historyFlow: StateFlow<List<SavedHadithRecord>> = _historyFlow.asStateFlow()

    private val _progressFlow = MutableStateFlow<List<ReadingProgressRecord>>(emptyList())
    val progressFlow: StateFlow<List<ReadingProgressRecord>> = _progressFlow.asStateFlow()

    private val _scheduleFlow = MutableStateFlow<List<NotificationScheduleRecord>>(emptyList())
    val scheduleFlow: StateFlow<List<NotificationScheduleRecord>> = _scheduleFlow.asStateFlow()

    private val _prefsFlow = MutableStateFlow(AppPreferences())
    val prefsFlow: StateFlow<AppPreferences> = _prefsFlow.asStateFlow()

    private val _readingPlanFlow = MutableStateFlow(ReadingPlanStats())
    val readingPlanFlow: StateFlow<ReadingPlanStats> = _readingPlanFlow.asStateFlow()

    init {
        if (!deferInitialLoad) {
            refreshAll()
        }
    }

    fun refreshAll() {
        synchronized(dbLock) {
            val db = dbHelper.readableDatabase
            _tagsFlow.value = queryTags(db)
            _hadithTagsMapFlow.value = queryHadithTagsMap(db)
            _collectionsFlow.value = queryCollections(db)
            val colLinks = queryCollectionLinksMap(db)
            _collectionLinksMapFlow.value = colLinks
            _hadithCollectionsMapFlow.value = buildHadithToCollectionsMap(colLinks)
            _readStatesFlow.value = queryReadStates(db)
            _lastReadingPositionFlow.value = queryLastReadingPosition(db)
            _bookBookmarksFlow.value = queryBookBookmarks(db)
            _memorizationFlow.value = queryMemorizationItems(db)
            _reviewLogsFlow.value = queryReviewLogs(db)
            _searchHistoryFlow.value = querySearchHistory(db)
            _backupLogsFlow.value = queryBackupLogs(db)
            _autoBackupConfigFlow.value = queryAutoBackupConfig(db)
            _favoritesFlow.value = queryFavorites(db)
            _bookmarksFlow.value = queryBookmarks(db)
            _notesFlow.value = queryNotes(db)
            _hadithNotesFlow.value = queryHadithNotes(db)
            _historyFlow.value = queryHistory(db)
            _progressFlow.value = queryProgress(db)
            _scheduleFlow.value = querySchedules(db)
            _prefsFlow.value = queryAppPreferences(db)
            _readingPlanFlow.value = queryReadingPlanStats(db)
        }
    }

    // ==================== TAGS CRUD ====================

    fun createTag(rawName: String, colorKey: String = "emerald", iconKey: String = "tag"): TagMutationResult {
        val cleanName = rawName.trim().replace(Regex("\\s+"), " ")
        if (cleanName.isBlank()) return TagMutationResult.Error("يرجى إدخال اسم الوسم")
        val norm = normalizeUserLabel(cleanName)
        return synchronized(dbLock) {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                db.rawQuery("SELECT tag_id FROM tags WHERE normalized_name = ?", arrayOf(norm)).use { c ->
                    if (c.moveToFirst()) {
                        return@synchronized TagMutationResult.Error("يوجد وسم بهذا الاسم بالفعل")
                    }
                }
                val now = System.currentTimeMillis()
                val tag = HadithTag(
                    tagId = "tag_${UUID.randomUUID().toString().take(12)}",
                    name = cleanName,
                    normalizedName = norm,
                    colorKey = colorKey.ifBlank { "emerald" },
                    iconKey = iconKey.ifBlank { "tag" },
                    isPreset = false,
                    createdAt = now,
                    updatedAt = now,
                    hadithCount = 0
                )
                val cv = ContentValues().apply {
                    put("tag_id", tag.tagId)
                    put("name", tag.name)
                    put("normalized_name", tag.normalizedName)
                    put("color_key", tag.colorKey)
                    put("icon_key", tag.iconKey)
                    put("is_preset", 0)
                    put("created_at", now)
                    put("updated_at", now)
                }
                db.insertOrThrow("tags", null, cv)
                db.setTransactionSuccessful()
                refreshTagsInternal(db)
                TagMutationResult.Success(tag)
            } catch (e: Exception) {
                TagMutationResult.Error("تعذر إنشاء الوسم: ${e.localizedMessage ?: "خطأ"}")
            } finally {
                db.endTransaction()
            }
        }
    }

    fun updateTag(
        tagId: String,
        newRawName: String,
        colorKey: String,
        iconKey: String
    ): TagMutationResult {
        val cleanName = newRawName.trim().replace(Regex("\\s+"), " ")
        if (cleanName.isBlank()) return TagMutationResult.Error("اسم الوسم لا يمكن أن يكون فارغاً")
        val norm = normalizeUserLabel(cleanName)
        return synchronized(dbLock) {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                // Ensure no OTHER tag shares the normalized name
                db.rawQuery(
                    "SELECT tag_id FROM tags WHERE normalized_name = ? AND tag_id != ?",
                    arrayOf(norm, tagId)
                ).use { c ->
                    if (c.moveToFirst()) {
                        return@synchronized TagMutationResult.Error("يوجد وسم آخر بنفس الاسم بعد التوحيد")
                    }
                }
                val now = System.currentTimeMillis()
                val cv = ContentValues().apply {
                    put("name", cleanName)
                    put("normalized_name", norm)
                    put("color_key", colorKey)
                    put("icon_key", iconKey)
                    put("updated_at", now)
                }
                val rows = db.update("tags", cv, "tag_id = ?", arrayOf(tagId))
                if (rows == 0) return@synchronized TagMutationResult.Error("الوسم غير موجود")
                db.setTransactionSuccessful()
                refreshTagsInternal(db)
                val updated = _tagsFlow.value.find { it.tagId == tagId }
                    ?: return@synchronized TagMutationResult.Error("تعذر قراءة الوسم المحدّث")
                TagMutationResult.Success(updated)
            } catch (e: Exception) {
                TagMutationResult.Error("تعذر تحديث الوسم: ${e.localizedMessage ?: "خطأ"}")
            } finally {
                db.endTransaction()
            }
        }
    }

    fun deleteTag(tagId: String): Boolean = synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("hadith_tags", "tag_id = ?", arrayOf(tagId))
            val removed = db.delete("tags", "tag_id = ?", arrayOf(tagId)) > 0
            db.setTransactionSuccessful()
            refreshTagsInternal(db)
            removed
        } finally {
            db.endTransaction()
        }
    }

    fun attachTagToHadith(hadithUid: String, tagId: String): Boolean {
        if (hadithUid.isBlank() || tagId.isBlank()) return false
        return synchronized(dbLock) {
            val db = dbHelper.writableDatabase
            val cv = ContentValues().apply {
                put("tag_id", tagId)
                put("hadith_uid", hadithUid)
                put("created_at", System.currentTimeMillis())
            }
            val rowId = db.insertWithOnConflict("hadith_tags", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            refreshTagsInternal(db)
            rowId != -1L
        }
    }

    fun detachTagFromHadith(hadithUid: String, tagId: String): Boolean = synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        val removed = db.delete("hadith_tags", "tag_id = ? AND hadith_uid = ?", arrayOf(tagId, hadithUid)) > 0
        refreshTagsInternal(db)
        removed
    }

    fun toggleTagForHadith(hadithUid: String, tagId: String): Boolean {
        val current = _hadithTagsMapFlow.value[hadithUid].orEmpty()
        return if (tagId in current) {
            detachTagFromHadith(hadithUid, tagId)
            false
        } else {
            attachTagToHadith(hadithUid, tagId)
            true
        }
    }

    fun getHadithUidsForTags(tagIds: Set<String>, requireAll: Boolean = false): List<String> {
        if (tagIds.isEmpty()) return emptyList()
        return synchronized(dbLock) {
            val db = dbHelper.readableDatabase
            val placeholders = tagIds.joinToString(",") { "?" }
            val sql = if (requireAll) {
                "SELECT hadith_uid FROM hadith_tags WHERE tag_id IN ($placeholders) GROUP BY hadith_uid HAVING COUNT(DISTINCT tag_id) = ${tagIds.size}"
            } else {
                "SELECT DISTINCT hadith_uid FROM hadith_tags WHERE tag_id IN ($placeholders) ORDER BY created_at DESC"
            }
            val args = tagIds.toTypedArray()
            val out = mutableListOf<String>()
            db.rawQuery(sql, args).use { c ->
                while (c.moveToNext()) out.add(c.getString(0))
            }
            out
        }
    }

    // ==================== PERSONAL COLLECTIONS CRUD ====================

    fun createPersonalCollection(
        rawName: String,
        description: String = "",
        iconKey: String = "folder",
        colorKey: String = "emerald",
        autoAddHadithUid: String? = null
    ): CollectionMutationResult {
        val cleanName = rawName.trim()
        if (cleanName.isBlank()) return CollectionMutationResult.Error("يرجى إدخال اسم المجموعة")
        return synchronized(dbLock) {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val now = System.currentTimeMillis()
                val nextOrder = db.rawQuery("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM personal_collections", null).use { c ->
                    if (c.moveToFirst()) c.getInt(0) else 0
                }
                val id = "pcol_${UUID.randomUUID().toString().take(12)}"
                val cv = ContentValues().apply {
                    put("collection_id", id)
                    put("name", cleanName)
                    put("description", description.trim())
                    put("icon_key", iconKey.ifBlank { "folder" })
                    put("color_key", colorKey.ifBlank { "emerald" })
                    put("is_pinned", 0)
                    put("sort_order", nextOrder)
                    put("usage_count", if (!autoAddHadithUid.isNullOrBlank()) 1 else 0)
                    put("created_at", now)
                    put("updated_at", now)
                }
                db.insertOrThrow("personal_collections", null, cv)

                if (!autoAddHadithUid.isNullOrBlank()) {
                    val linkCv = ContentValues().apply {
                        put("collection_id", id)
                        put("hadith_uid", autoAddHadithUid)
                        put("sort_order", 0)
                        put("added_at", now)
                    }
                    db.insertWithOnConflict("collection_hadiths", null, linkCv, SQLiteDatabase.CONFLICT_IGNORE)
                }
                db.setTransactionSuccessful()
                refreshCollectionsInternal(db)
                val created = _collectionsFlow.value.find { it.collectionId == id }
                    ?: return@synchronized CollectionMutationResult.Error("تعذر قراءة المجموعة الجديدة")
                CollectionMutationResult.Success(created)
            } catch (e: Exception) {
                CollectionMutationResult.Error("تعذر إنشاء المجموعة: ${e.localizedMessage ?: "خطأ"}")
            } finally {
                db.endTransaction()
            }
        }
    }

    fun updatePersonalCollection(
        collectionId: String,
        newName: String,
        newDescription: String,
        iconKey: String,
        colorKey: String
    ): CollectionMutationResult {
        val cleanName = newName.trim()
        if (cleanName.isBlank()) return CollectionMutationResult.Error("اسم المجموعة لا يمكن أن يكون فارغاً")
        return synchronized(dbLock) {
            val db = dbHelper.writableDatabase
            val cv = ContentValues().apply {
                put("name", cleanName)
                put("description", newDescription.trim())
                put("icon_key", iconKey)
                put("color_key", colorKey)
                put("updated_at", System.currentTimeMillis())
            }
            val rows = db.update("personal_collections", cv, "collection_id = ?", arrayOf(collectionId))
            if (rows == 0) return@synchronized CollectionMutationResult.Error("المجموعة غير موجودة")
            refreshCollectionsInternal(db)
            val updated = _collectionsFlow.value.find { it.collectionId == collectionId }
                ?: return@synchronized CollectionMutationResult.Error("تعذر قراءة المجموعة")
            CollectionMutationResult.Success(updated)
        }
    }

    fun togglePinCollection(collectionId: String): Boolean = synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        val cur = db.rawQuery("SELECT is_pinned FROM personal_collections WHERE collection_id = ?", arrayOf(collectionId)).use { c ->
            if (c.moveToFirst()) c.getInt(0) == 1 else false
        }
        val next = !cur
        val cv = ContentValues().apply {
            put("is_pinned", if (next) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        db.update("personal_collections", cv, "collection_id = ?", arrayOf(collectionId))
        refreshCollectionsInternal(db)
        next
    }

    fun incrementCollectionUsage(collectionId: String) = synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        db.execSQL("UPDATE personal_collections SET usage_count = usage_count + 1 WHERE collection_id = ?", arrayOf(collectionId))
        refreshCollectionsInternal(db)
    }

    fun reorderPersonalCollections(orderedCollectionIds: List<String>) = synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            orderedCollectionIds.forEachIndexed { idx, id ->
                val cv = ContentValues().apply { put("sort_order", idx) }
                db.update("personal_collections", cv, "collection_id = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
            refreshCollectionsInternal(db)
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Deletes only the personal collection and its links — never touches hadiths, favorites, tags, or read history.
     */
    fun deletePersonalCollection(collectionId: String): Boolean = synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("collection_hadiths", "collection_id = ?", arrayOf(collectionId))
            val removed = db.delete("personal_collections", "collection_id = ?", arrayOf(collectionId)) > 0
            db.setTransactionSuccessful()
            refreshCollectionsInternal(db)
            removed
        } finally {
            db.endTransaction()
        }
    }

    fun addHadithToCollection(collectionId: String, hadithUid: String): AddHadithToCollectionResult {
        if (collectionId.isBlank() || hadithUid.isBlank()) {
            return AddHadithToCollectionResult(added = false, alreadyExists = false, collectionName = "")
        }
        return synchronized(dbLock) {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val colName = db.rawQuery(
                    "SELECT name FROM personal_collections WHERE collection_id = ?",
                    arrayOf(collectionId)
                ).use { c -> if (c.moveToFirst()) c.getString(0) else null }
                    ?: return@synchronized AddHadithToCollectionResult(false, false, "")

                val exists = db.rawQuery(
                    "SELECT 1 FROM collection_hadiths WHERE collection_id = ? AND hadith_uid = ?",
                    arrayOf(collectionId, hadithUid)
                ).use { it.moveToFirst() }
                if (exists) {
                    return@synchronized AddHadithToCollectionResult(added = false, alreadyExists = true, collectionName = colName)
                }

                val nextOrder = db.rawQuery(
                    "SELECT COALESCE(MAX(sort_order), -1) + 1 FROM collection_hadiths WHERE collection_id = ?",
                    arrayOf(collectionId)
                ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

                val cv = ContentValues().apply {
                    put("collection_id", collectionId)
                    put("hadith_uid", hadithUid)
                    put("sort_order", nextOrder)
                    put("added_at", System.currentTimeMillis())
                }
                db.insertOrThrow("collection_hadiths", null, cv)
                db.execSQL(
                    "UPDATE personal_collections SET usage_count = usage_count + 1, updated_at = ? WHERE collection_id = ?",
                    arrayOf<Any>(System.currentTimeMillis(), collectionId)
                )
                db.setTransactionSuccessful()
                refreshCollectionsInternal(db)
                AddHadithToCollectionResult(added = true, alreadyExists = false, collectionName = colName)
            } finally {
                db.endTransaction()
            }
        }
    }

    fun removeHadithFromCollection(collectionId: String, hadithUid: String): Boolean = synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            val removed = db.delete(
                "collection_hadiths",
                "collection_id = ? AND hadith_uid = ?",
                arrayOf(collectionId, hadithUid)
            ) > 0
            if (removed) {
                val cv = ContentValues().apply { put("updated_at", System.currentTimeMillis()) }
                db.update("personal_collections", cv, "collection_id = ?", arrayOf(collectionId))
            }
            db.setTransactionSuccessful()
            refreshCollectionsInternal(db)
            removed
        } finally {
            db.endTransaction()
        }
    }

    fun reorderHadithsInCollection(collectionId: String, orderedHadithUids: List<String>) = synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            orderedHadithUids.forEachIndexed { idx, uid ->
                val cv = ContentValues().apply { put("sort_order", idx) }
                db.update(
                    "collection_hadiths",
                    cv,
                    "collection_id = ? AND hadith_uid = ?",
                    arrayOf(collectionId, uid)
                )
            }
            val upd = ContentValues().apply { put("updated_at", System.currentTimeMillis()) }
            db.update("personal_collections", upd, "collection_id = ?", arrayOf(collectionId))
            db.setTransactionSuccessful()
            refreshCollectionsInternal(db)
        } finally {
            db.endTransaction()
        }
    }

    fun getHadithUidsInCollection(collectionId: String): List<String> =
        _collectionLinksMapFlow.value[collectionId]?.map { it.hadithUid }.orEmpty()

    // ==================== INTERNAL REFRESH & QUERIES ====================

    internal fun refreshTagsInternal(db: SQLiteDatabase) {
        _tagsFlow.value = queryTags(db)
        _hadithTagsMapFlow.value = queryHadithTagsMap(db)
    }

    internal fun refreshCollectionsInternal(db: SQLiteDatabase) {
        _collectionsFlow.value = queryCollections(db)
        val links = queryCollectionLinksMap(db)
        _collectionLinksMapFlow.value = links
        _hadithCollectionsMapFlow.value = buildHadithToCollectionsMap(links)
    }

    internal fun refreshReadStatesInternal(db: SQLiteDatabase) {
        _readStatesFlow.value = queryReadStates(db)
    }

    internal fun refreshBookBookmarksInternal(db: SQLiteDatabase) {
        _bookBookmarksFlow.value = queryBookBookmarks(db)
    }

    internal fun refreshMemorizationInternal(db: SQLiteDatabase) {
        _memorizationFlow.value = queryMemorizationItems(db)
        _reviewLogsFlow.value = queryReviewLogs(db)
    }

    internal fun refreshBackupLogsInternal(db: SQLiteDatabase) {
        _backupLogsFlow.value = queryBackupLogs(db)
    }

    internal fun setFavoritesCache(list: List<SavedHadithRecord>) { _favoritesFlow.value = list }
    internal fun setBookmarksCache(list: List<BookmarkRecord>) { _bookmarksFlow.value = list }
    internal fun setNotesCache(list: List<NoteRecord>) { _notesFlow.value = list }
    internal fun setHadithNotesCache(list: List<HadithNoteEntry>) { _hadithNotesFlow.value = list }
    internal fun setHistoryCache(list: List<SavedHadithRecord>) { _historyFlow.value = list }
    internal fun setProgressCache(list: List<ReadingProgressRecord>) { _progressFlow.value = list }
    internal fun setSchedulesCache(list: List<NotificationScheduleRecord>) { _scheduleFlow.value = list }
    internal fun setPrefsCache(prefs: AppPreferences) { _prefsFlow.value = prefs }
    internal fun setReadingPlanCache(stats: ReadingPlanStats) { _readingPlanFlow.value = stats }
    internal fun setLastReadingPositionCache(pos: LastReadingPosition?) { _lastReadingPositionFlow.value = pos }
    internal fun setSearchHistoryCache(list: List<SearchHistoryRecord>) { _searchHistoryFlow.value = list }
    internal fun setAutoBackupConfigCache(cfg: AutoBackupConfig) { _autoBackupConfigFlow.value = cfg }

    internal fun buildHadithToCollectionsMap(links: Map<String, List<CollectionHadithLink>>): Map<String, List<String>> {
        val out = mutableMapOf<String, MutableList<String>>()
        links.forEach { (colId, colLinks) ->
            colLinks.forEach { link ->
                out.getOrPut(link.hadithUid) { mutableListOf() }.add(colId)
            }
        }
        return out
    }
}
