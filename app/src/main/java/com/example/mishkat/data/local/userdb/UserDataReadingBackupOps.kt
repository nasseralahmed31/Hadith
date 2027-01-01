package com.example.mishkat.data.local.userdb

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.example.mishkat.data.local.*
import java.util.UUID

// ==================== QUERY HELPERS ====================

private fun Cursor.safeString(index: Int): String =
    if (isNull(index)) "" else (getString(index) ?: "")

internal fun UserDataRepository.queryTags(db: SQLiteDatabase): List<HadithTag> {
    val sql = """
        SELECT t.tag_id, t.name, t.normalized_name, t.color_key, t.icon_key, t.is_preset, t.created_at, t.updated_at,
               COUNT(ht.hadith_uid) AS cnt
        FROM tags t
        LEFT JOIN hadith_tags ht ON ht.tag_id = t.tag_id
        GROUP BY t.tag_id
        ORDER BY t.is_preset DESC, cnt DESC, t.name ASC
    """.trimIndent()
    val out = mutableListOf<HadithTag>()
    db.rawQuery(sql, null).use { c ->
        while (c.moveToNext()) {
            val tagId = c.safeString(0)
            if (tagId.isBlank()) continue
            out.add(
                HadithTag(
                    tagId = tagId,
                    name = c.safeString(1),
                    normalizedName = c.safeString(2),
                    colorKey = c.safeString(3).ifBlank { "emerald" },
                    iconKey = c.safeString(4).ifBlank { "tag" },
                    isPreset = c.getInt(5) == 1,
                    createdAt = c.getLong(6),
                    updatedAt = c.getLong(7),
                    hadithCount = c.getInt(8)
                )
            )
        }
    }
    return out
}

internal fun UserDataRepository.queryHadithTagsMap(db: SQLiteDatabase): Map<String, List<String>> {
    val map = mutableMapOf<String, MutableList<String>>()
    db.rawQuery("SELECT hadith_uid, tag_id FROM hadith_tags ORDER BY created_at ASC", null).use { c ->
        while (c.moveToNext()) {
            val uid = c.safeString(0)
            val tagId = c.safeString(1)
            if (uid.isNotBlank() && tagId.isNotBlank()) {
                map.getOrPut(uid) { mutableListOf() }.add(tagId)
            }
        }
    }
    return map
}

internal fun UserDataRepository.queryCollections(db: SQLiteDatabase): List<PersonalCollection> {
    val sql = """
        SELECT c.collection_id, c.name, c.description, c.icon_key, c.color_key, c.is_pinned,
               c.sort_order, c.usage_count, c.created_at, c.updated_at,
               COUNT(ch.hadith_uid) AS cnt
        FROM personal_collections c
        LEFT JOIN collection_hadiths ch ON ch.collection_id = c.collection_id
        GROUP BY c.collection_id
        ORDER BY c.is_pinned DESC, c.sort_order ASC, c.usage_count DESC, c.created_at DESC
    """.trimIndent()
    val out = mutableListOf<PersonalCollection>()
    db.rawQuery(sql, null).use { c ->
        while (c.moveToNext()) {
            val colId = c.safeString(0)
            if (colId.isBlank()) continue
            out.add(
                PersonalCollection(
                    collectionId = colId,
                    name = c.safeString(1),
                    description = c.safeString(2),
                    iconKey = c.safeString(3).ifBlank { "folder" },
                    colorKey = c.safeString(4).ifBlank { "emerald" },
                    isPinned = c.getInt(5) == 1,
                    sortOrder = c.getInt(6),
                    usageCount = c.getInt(7),
                    createdAt = c.getLong(8),
                    updatedAt = c.getLong(9),
                    hadithCount = c.getInt(10)
                )
            )
        }
    }
    return out
}

internal fun UserDataRepository.queryCollectionLinksMap(db: SQLiteDatabase): Map<String, List<CollectionHadithLink>> {
    val map = mutableMapOf<String, MutableList<CollectionHadithLink>>()
    db.rawQuery(
        "SELECT collection_id, hadith_uid, sort_order, added_at FROM collection_hadiths ORDER BY sort_order ASC, added_at ASC",
        null
    ).use { c ->
        while (c.moveToNext()) {
            val colId = c.safeString(0)
            val uid = c.safeString(1)
            if (colId.isNotBlank() && uid.isNotBlank()) {
                map.getOrPut(colId) { mutableListOf() }.add(
                    CollectionHadithLink(
                        collectionId = colId,
                        hadithUid = uid,
                        sortOrder = c.getInt(2),
                        addedAt = c.getLong(3)
                    )
                )
            }
        }
    }
    return map
}

internal fun UserDataRepository.queryReadStates(db: SQLiteDatabase): Map<String, ReadStateRecord> {
    val map = mutableMapOf<String, ReadStateRecord>()
    db.rawQuery(
        "SELECT hadith_uid, first_read_at, last_read_at, read_count, collection_id, book_key FROM read_states",
        null
    ).use { c ->
        while (c.moveToNext()) {
            val uid = c.safeString(0)
            if (uid.isBlank()) continue
            map[uid] = ReadStateRecord(
                hadithUid = uid,
                firstReadAt = c.getLong(1),
                lastReadAt = c.getLong(2),
                readCount = c.getInt(3),
                collectionId = if (c.isNull(4)) null else c.getString(4),
                bookKey = if (c.isNull(5)) null else c.getString(5)
            )
        }
    }
    return map
}

internal fun UserDataRepository.queryLastReadingPosition(db: SQLiteDatabase): LastReadingPosition? {
    db.rawQuery(
        "SELECT collection_id, collection_name, book_key, book_name, page_index, hadith_uid, scroll_offset, updated_at FROM last_reading_position WHERE id = 1",
        null
    ).use { c ->
        if (!c.moveToFirst()) return null
        val colId = c.safeString(0)
        if (colId.isBlank()) return null
        return LastReadingPosition(
            collectionId = colId,
            collectionName = c.safeString(1),
            bookKey = c.safeString(2),
            bookName = c.safeString(3),
            pageIndex = c.getInt(4),
            hadithUid = if (c.isNull(5)) null else c.getString(5),
            scrollOffset = c.getInt(6),
            updatedAt = c.getLong(7)
        )
    }
}

internal fun UserDataRepository.queryMemorizationItems(db: SQLiteDatabase): List<MemorizationItem> {
    val out = mutableListOf<MemorizationItem>()
    db.rawQuery(
        "SELECT hadith_uid, collection_name, status, mastery_level, review_count, correct_count, next_review_at, last_reviewed_at, created_at, updated_at FROM memorization_items ORDER BY next_review_at ASC, updated_at DESC",
        null
    ).use { c ->
        while (c.moveToNext()) {
            val uid = c.safeString(0)
            if (uid.isBlank()) continue
            out.add(
                MemorizationItem(
                    hadithUid = uid,
                    collectionName = c.safeString(1),
                    status = MemorizationStatus.fromKey(c.safeString(2)),
                    masteryLevel = c.getInt(3),
                    reviewCount = c.getInt(4),
                    correctCount = c.getInt(5),
                    nextReviewAt = c.getLong(6),
                    lastReviewedAt = c.getLong(7),
                    createdAt = c.getLong(8),
                    updatedAt = c.getLong(9)
                )
            )
        }
    }
    return out
}

internal fun UserDataRepository.queryReviewLogs(db: SQLiteDatabase): List<ReviewLogRecord> {
    val out = mutableListOf<ReviewLogRecord>()
    db.rawQuery(
        "SELECT log_id, hadith_uid, result, mastery_after, notes, reviewed_at FROM review_logs ORDER BY reviewed_at DESC LIMIT 300",
        null
    ).use { c ->
        while (c.moveToNext()) {
            val logId = c.safeString(0)
            val uid = c.safeString(1)
            if (logId.isBlank() || uid.isBlank()) continue
            out.add(
                ReviewLogRecord(
                    logId = logId,
                    hadithUid = uid,
                    result = ReviewResult.fromKey(c.safeString(2)),
                    masteryAfter = c.getInt(3),
                    notes = c.safeString(4),
                    reviewedAt = c.getLong(5)
                )
            )
        }
    }
    return out
}

internal fun UserDataRepository.querySearchHistory(db: SQLiteDatabase): List<SearchHistoryRecord> {
    val out = mutableListOf<SearchHistoryRecord>()
    db.rawQuery(
        "SELECT query_norm, query_text, searched_at FROM search_history ORDER BY searched_at DESC LIMIT 30",
        null
    ).use { c ->
        while (c.moveToNext()) {
            val norm = c.safeString(0)
            val text = c.safeString(1)
            if (norm.isNotBlank() && text.isNotBlank()) {
                out.add(SearchHistoryRecord(norm, text, c.getLong(2)))
            }
        }
    }
    return out
}

internal fun UserDataRepository.queryBackupLogs(db: SQLiteDatabase): List<BackupOperationLog> {
    val out = mutableListOf<BackupOperationLog>()
    db.rawQuery(
        "SELECT log_id, timestamp, operation_type, file_name, file_size_bytes, affected_count, status, error_details, details_summary FROM backup_history ORDER BY timestamp DESC LIMIT 100",
        null
    ).use { c ->
        while (c.moveToNext()) {
            val logId = c.safeString(0)
            if (logId.isBlank()) continue
            out.add(
                BackupOperationLog(
                    logId = logId,
                    timestamp = c.getLong(1),
                    operationType = c.safeString(2),
                    fileName = c.safeString(3),
                    fileSizeBytes = c.getLong(4),
                    affectedCount = c.getInt(5),
                    status = c.safeString(6),
                    errorDetails = c.safeString(7),
                    detailsSummary = c.safeString(8)
                )
            )
        }
    }
    return out
}

@Suppress("USELESS_ELVIS", "UNCHECKED_CAST")
internal fun sanitizeAppPreferences(raw: AppPreferences): AppPreferences {
    val safeTheme = (raw.themeMode as String?)?.takeIf { it in setOf("system", "light", "dark") } ?: "system"
    val safeFont = (raw.readingFontFamily as String?)?.takeIf { it in setOf("cairo", "almarai", "amiri", "naskh") } ?: "cairo"
    val safeFontSize = if (raw.readingFontSize <= 0f || raw.readingFontSize.isNaN()) 18f else raw.readingFontSize.coerceIn(14f, 26f)
    val safeLineSpacing = if (raw.readingLineSpacing <= 0f || raw.readingLineSpacing.isNaN()) 1.75f else raw.readingLineSpacing.coerceIn(1.45f, 2.25f)
    val safeGoal = if (raw.dailyGoalTarget <= 0) 5 else raw.dailyGoalTarget.coerceIn(1, 50)
    val safeFavTopics = (raw.favoriteTopicIds as List<String?>?).orEmpty().filterNotNull().filter { it.isNotBlank() }.distinct()
    val safeRecentSearches = (raw.recentSearches as List<String?>?).orEmpty().filterNotNull().filter { it.isNotBlank() }.distinct()
    val safeRandomGrade = (raw.randomHadithGradeFilter as String?)
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?: com.example.mishkat.data.grades.HadithGradeFilters.SAHIH
    return raw.copy(
        themeMode = safeTheme,
        notificationHour = raw.notificationHour.coerceIn(0, 23),
        notificationMinute = raw.notificationMinute.coerceIn(0, 59),
        readingFontSize = safeFontSize,
        readingFontFamily = safeFont,
        readingLineSpacing = safeLineSpacing,
        dailyGoalTarget = safeGoal,
        favoriteTopicIds = safeFavTopics,
        recentSearches = safeRecentSearches,
        randomHadithGradeFilter = safeRandomGrade
    )
}

@Suppress("USELESS_ELVIS", "UNCHECKED_CAST")
internal fun sanitizeReadingPlanStats(raw: ReadingPlanStats): ReadingPlanStats {
    val safeTodayUids = (raw.todayReadUids as List<String?>?).orEmpty().filterNotNull().filter { it.isNotBlank() }.distinct()
    val rawMap = (raw.collectionReadUids as Map<String?, List<String?>?>?).orEmpty()
    val safeMap = LinkedHashMap<String, List<String>>(rawMap.size)
    rawMap.forEach { (k, v) ->
        val key = k?.takeIf { it.isNotBlank() } ?: return@forEach
        safeMap[key] = v.orEmpty().filterNotNull().filter { it.isNotBlank() }.distinct()
    }
    return raw.copy(
        streakDays = raw.streakDays.coerceAtLeast(0),
        lastActiveDate = (raw.lastActiveDate as String?).orEmpty(),
        todayDate = (raw.todayDate as String?).orEmpty(),
        todayReadUids = safeTodayUids,
        totalReadCount = raw.totalReadCount.coerceAtLeast(0),
        collectionReadUids = safeMap
    )
}

internal fun sanitizeAutoBackupConfig(raw: AutoBackupConfig): AutoBackupConfig {
    return raw.copy(
        intervalDays = if (raw.intervalDays <= 0) 7 else raw.intervalDays.coerceIn(1, 90),
        maxBackupsToKeep = if (raw.maxBackupsToKeep <= 0) 5 else raw.maxBackupsToKeep.coerceIn(1, 30)
    )
}

internal fun UserDataRepository.queryAutoBackupConfig(db: SQLiteDatabase): AutoBackupConfig {
    db.rawQuery(
        "SELECT pref_value FROM app_preferences WHERE pref_key = ?",
        arrayOf(MishkatUserDatabase.PREF_KEY_AUTO_BACKUP_JSON)
    ).use { c ->
        if (!c.moveToFirst()) return AutoBackupConfig()
        return runCatching { gson.fromJson(c.safeString(0), AutoBackupConfig::class.java) }
            .getOrNull()
            ?.let(::sanitizeAutoBackupConfig)
            ?: AutoBackupConfig()
    }
}

internal fun UserDataRepository.queryFavorites(db: SQLiteDatabase): List<SavedHadithRecord> {
    val out = mutableListOf<SavedHadithRecord>()
    db.rawQuery("SELECT hadith_uid, collection_name, hadith_json, saved_at FROM favorites ORDER BY saved_at DESC", null).use { c ->
        while (c.moveToNext()) {
            val uid = c.safeString(0)
            if (uid.isNotBlank()) out.add(SavedHadithRecord(uid, c.safeString(1), c.safeString(2), c.getLong(3)))
        }
    }
    return out
}

internal fun UserDataRepository.queryBookmarks(db: SQLiteDatabase): List<BookmarkRecord> {
    val out = mutableListOf<BookmarkRecord>()
    db.rawQuery("SELECT hadith_uid, collection_name, book_name, hadith_json, label, created_at FROM bookmarks ORDER BY created_at DESC", null).use { c ->
        while (c.moveToNext()) {
            val uid = c.safeString(0)
            if (uid.isNotBlank()) out.add(BookmarkRecord(uid, c.safeString(1), c.safeString(2), c.safeString(3), c.safeString(4), c.getLong(5)))
        }
    }
    return out
}

internal fun UserDataRepository.queryNotes(db: SQLiteDatabase): List<NoteRecord> {
    val out = mutableListOf<NoteRecord>()
    db.rawQuery("SELECT hadith_uid, note_text, updated_at FROM notes ORDER BY updated_at DESC", null).use { c ->
        while (c.moveToNext()) {
            val uid = c.safeString(0)
            val note = c.safeString(1)
            if (uid.isNotBlank() && note.isNotBlank()) out.add(NoteRecord(uid, note, c.getLong(2)))
        }
    }
    return out
}

internal fun UserDataRepository.queryHadithNotes(db: SQLiteDatabase): List<HadithNoteEntry> {
    val out = mutableListOf<HadithNoteEntry>()
    db.rawQuery(
        "SELECT note_id, hadith_uid, note_text, created_at, updated_at FROM hadith_notes ORDER BY created_at DESC, updated_at DESC",
        null
    ).use { c ->
        while (c.moveToNext()) {
            val noteId = c.safeString(0)
            val uid = c.safeString(1)
            val note = c.safeString(2)
            if (noteId.isNotBlank() && uid.isNotBlank() && note.isNotBlank()) {
                out.add(HadithNoteEntry(noteId, uid, note, c.getLong(3), c.getLong(4)))
            }
        }
    }
    return out
}

private fun syncLegacyNoteRow(db: SQLiteDatabase, hadithUid: String) {
    db.rawQuery(
        "SELECT note_text, updated_at FROM hadith_notes WHERE hadith_uid = ? ORDER BY updated_at DESC, created_at DESC LIMIT 1",
        arrayOf(hadithUid)
    ).use { c ->
        if (c.moveToFirst()) {
            val text = c.safeString(0)
            val ts = c.getLong(1)
            if (text.isNotBlank()) {
                val cv = ContentValues().apply {
                    put("hadith_uid", hadithUid)
                    put("note_text", text)
                    put("updated_at", ts)
                }
                db.insertWithOnConflict("notes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                return
            }
        }
    }
    db.delete("notes", "hadith_uid = ?", arrayOf(hadithUid))
}

internal fun UserDataRepository.queryHistory(db: SQLiteDatabase): List<SavedHadithRecord> {
    val out = mutableListOf<SavedHadithRecord>()
    db.rawQuery("SELECT hadith_uid, collection_name, hadith_json, viewed_at FROM reading_history ORDER BY viewed_at DESC LIMIT 80", null).use { c ->
        while (c.moveToNext()) {
            val uid = c.safeString(0)
            if (uid.isNotBlank()) out.add(SavedHadithRecord(uid, c.safeString(1), c.safeString(2), c.getLong(3)))
        }
    }
    return out
}

internal fun UserDataRepository.queryProgress(db: SQLiteDatabase): List<ReadingProgressRecord> {
    val out = mutableListOf<ReadingProgressRecord>()
    db.rawQuery("SELECT collection_id, collection_name, book_key, book_name, page_index, updated_at FROM reading_progress ORDER BY updated_at DESC", null).use { c ->
        while (c.moveToNext()) {
            val colId = c.safeString(0)
            if (colId.isNotBlank()) out.add(ReadingProgressRecord(colId, c.safeString(1), c.safeString(2), c.safeString(3), c.getInt(4), c.getLong(5)))
        }
    }
    return out
}

internal fun UserDataRepository.querySchedules(db: SQLiteDatabase): List<NotificationScheduleRecord> {
    val out = mutableListOf<NotificationScheduleRecord>()
    db.rawQuery("SELECT id, time_str, hour, minute, mode, target_value, enabled FROM notification_schedules", null).use { c ->
        while (c.moveToNext()) {
            val id = c.safeString(0)
            if (id.isNotBlank()) {
                val safeHour = c.getInt(2).coerceIn(0, 23)
                val safeMinute = c.getInt(3).coerceIn(0, 59)
                val safeTime = c.safeString(1).ifBlank { String.format(java.util.Locale.US, "%02d:%02d", safeHour, safeMinute) }
                val safeMode = c.safeString(4).ifBlank { "random" }
                out.add(NotificationScheduleRecord(id, safeTime, safeHour, safeMinute, safeMode, c.safeString(5), c.getInt(6) == 1))
            }
        }
    }
    return out
}

internal fun UserDataRepository.queryAppPreferences(db: SQLiteDatabase): AppPreferences {
    db.rawQuery(
        "SELECT pref_value FROM app_preferences WHERE pref_key = ?",
        arrayOf(MishkatUserDatabase.PREF_KEY_APP_PREFS_JSON)
    ).use { c ->
        if (!c.moveToFirst()) return AppPreferences()
        return runCatching { gson.fromJson(c.safeString(0), AppPreferences::class.java) }
            .getOrNull()
            ?.let(::sanitizeAppPreferences)
            ?: AppPreferences()
    }
}

internal fun UserDataRepository.queryReadingPlanStats(db: SQLiteDatabase): ReadingPlanStats {
    db.rawQuery(
        "SELECT pref_value FROM app_preferences WHERE pref_key = ?",
        arrayOf(MishkatUserDatabase.PREF_KEY_READING_PLAN_JSON)
    ).use { c ->
        if (!c.moveToFirst()) return ReadingPlanStats()
        return runCatching { gson.fromJson(c.getString(0), ReadingPlanStats::class.java) }
            .getOrNull()
            ?.let(::sanitizeReadingPlanStats)
            ?: ReadingPlanStats()
    }
}

// ==================== READING, MEMORIZATION, SEARCH, BACKUP LOG OPS ====================

/**
 * Universally records that the user opened and viewed [hadithUid], independent of entry source
 * (Search, Favorites, Tag, Personal Collection, Book, or Related Hadith).
 * Preserves `first_read_at`, updates `last_read_at`, increments `read_count` without double-counting unique hadiths.
 */
fun UserDataRepository.markHadithRead(
    hadithUid: String,
    collectionId: String? = null,
    bookKey: String? = null
): ReadStateRecord? {
    if (hadithUid.isBlank()) return null
    return synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        var existing: ReadStateRecord? = null
        db.rawQuery(
            "SELECT first_read_at, last_read_at, read_count, collection_id, book_key FROM read_states WHERE hadith_uid = ?",
            arrayOf(hadithUid)
        ).use { c ->
            if (c.moveToFirst()) {
                existing = ReadStateRecord(
                    hadithUid = hadithUid,
                    firstReadAt = c.getLong(0),
                    lastReadAt = c.getLong(1),
                    readCount = c.getInt(2),
                    collectionId = if (c.isNull(3)) null else c.getString(3),
                    bookKey = if (c.isNull(4)) null else c.getString(4)
                )
            }
        }
        val next = if (existing == null) {
            ReadStateRecord(
                hadithUid = hadithUid,
                firstReadAt = now,
                lastReadAt = now,
                readCount = 1,
                collectionId = collectionId?.takeIf { it.isNotBlank() },
                bookKey = bookKey?.takeIf { it.isNotBlank() }
            )
        } else {
            existing!!.copy(
                lastReadAt = now,
                readCount = existing!!.readCount + 1,
                collectionId = existing!!.collectionId ?: collectionId?.takeIf { it.isNotBlank() },
                bookKey = existing!!.bookKey ?: bookKey?.takeIf { it.isNotBlank() }
            )
        }
        val cv = ContentValues().apply {
            put("hadith_uid", next.hadithUid)
            put("first_read_at", next.firstReadAt)
            put("last_read_at", next.lastReadAt)
            put("read_count", next.readCount)
            put("collection_id", next.collectionId)
            put("book_key", next.bookKey)
        }
        db.insertWithOnConflict("read_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        refreshReadStatesInternal(db)
        next
    }
}

fun UserDataRepository.isHadithRead(hadithUid: String): Boolean =
    readStatesFlow.value.containsKey(hadithUid)

fun UserDataRepository.computeBookReadStats(
    collectionId: String,
    bookKey: String,
    bookHadithUids: Collection<String>
): BookReadStats {
    val states = readStatesFlow.value
    val uniqueValidUids = bookHadithUids.filterTo(LinkedHashSet()) { it.isNotBlank() }
    var readCount = 0
    var lastUid: String? = null
    var lastAt = 0L
    uniqueValidUids.forEach { uid ->
        val rs = states[uid]
        if (rs != null) {
            readCount++
            if (rs.lastReadAt >= lastAt) {
                lastAt = rs.lastReadAt
                lastUid = uid
            }
        }
    }
    return BookReadStats(
        collectionId = collectionId,
        bookKey = bookKey,
        totalCount = uniqueValidUids.size,
        readCount = readCount.coerceIn(0, uniqueValidUids.size),
        lastReadHadithUid = lastUid,
        lastReadAt = lastAt
    )
}

fun UserDataRepository.saveLastReadingPosition(pos: LastReadingPosition) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("id", 1)
        put("collection_id", pos.collectionId)
        put("collection_name", pos.collectionName)
        put("book_key", pos.bookKey)
        put("book_name", pos.bookName)
        put("page_index", pos.pageIndex)
        put("hadith_uid", pos.hadithUid)
        put("scroll_offset", pos.scrollOffset)
        put("updated_at", pos.updatedAt)
    }
    db.insertWithOnConflict("last_reading_position", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    setLastReadingPositionCache(pos)
}

// ==================== MEMORIZATION & REVIEW ====================

fun UserDataRepository.addOrUpdateMemorization(
    hadithUid: String,
    collectionName: String,
    status: MemorizationStatus = MemorizationStatus.IN_PROGRESS
) = synchronized(dbLock) {
    if (hadithUid.isBlank()) return@synchronized
    val db = dbHelper.writableDatabase
    val now = System.currentTimeMillis()
    val existing = memorizationFlow.value.find { it.hadithUid == hadithUid }
    val item = existing?.copy(
        collectionName = collectionName.ifBlank { existing.collectionName },
        status = status,
        updatedAt = now
    ) ?: MemorizationItem(
        hadithUid = hadithUid,
        collectionName = collectionName,
        status = status,
        masteryLevel = if (status == MemorizationStatus.MASTERED) 100 else 0,
        nextReviewAt = now + 86_400_000L,
        createdAt = now,
        updatedAt = now
    )
    val cv = ContentValues().apply {
        put("hadith_uid", item.hadithUid)
        put("collection_name", item.collectionName)
        put("status", item.status.key)
        put("mastery_level", item.masteryLevel)
        put("review_count", item.reviewCount)
        put("correct_count", item.correctCount)
        put("next_review_at", item.nextReviewAt)
        put("last_reviewed_at", item.lastReviewedAt)
        put("created_at", item.createdAt)
        put("updated_at", item.updatedAt)
    }
    db.insertWithOnConflict("memorization_items", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    refreshMemorizationInternal(db)
}

fun UserDataRepository.removeMemorizationItem(hadithUid: String) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    db.beginTransaction()
    try {
        db.delete("memorization_items", "hadith_uid = ?", arrayOf(hadithUid))
        db.delete("review_logs", "hadith_uid = ?", arrayOf(hadithUid))
        db.setTransactionSuccessful()
        refreshMemorizationInternal(db)
    } finally {
        db.endTransaction()
    }
}

fun UserDataRepository.recordMemorizationReview(
    hadithUid: String,
    collectionName: String,
    result: ReviewResult,
    notes: String = ""
): MemorizationItem = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    val now = System.currentTimeMillis()
    val dayMs = 86_400_000L
    db.beginTransaction()
    try {
        val existing = memorizationFlow.value.find { it.hadithUid == hadithUid }
            ?: MemorizationItem(hadithUid = hadithUid, collectionName = collectionName, createdAt = now, updatedAt = now)
        val delta = when (result) {
            ReviewResult.EASY -> 25
            ReviewResult.GOOD -> 15
            ReviewResult.HARD -> 5
            ReviewResult.FORGOT -> -20
        }
        val newMastery = (existing.masteryLevel + delta).coerceIn(0, 100)
        val isCorrect = result == ReviewResult.EASY || result == ReviewResult.GOOD
        val intervalDays = when (result) {
            ReviewResult.EASY -> (4 + existing.correctCount * 2).coerceAtMost(30)
            ReviewResult.GOOD -> (2 + existing.correctCount).coerceAtMost(14)
            ReviewResult.HARD -> 1
            ReviewResult.FORGOT -> 0
        }
        val newStatus = when {
            newMastery >= 85 -> MemorizationStatus.MASTERED
            existing.reviewCount + 1 >= 2 -> MemorizationStatus.REVIEWING
            else -> MemorizationStatus.IN_PROGRESS
        }
        val updated = existing.copy(
            collectionName = collectionName.ifBlank { existing.collectionName },
            status = newStatus,
            masteryLevel = newMastery,
            reviewCount = existing.reviewCount + 1,
            correctCount = existing.correctCount + if (isCorrect) 1 else 0,
            nextReviewAt = if (intervalDays == 0) now + 3_600_000L else now + intervalDays * dayMs,
            lastReviewedAt = now,
            updatedAt = now
        )
        val mCv = ContentValues().apply {
            put("hadith_uid", updated.hadithUid)
            put("collection_name", updated.collectionName)
            put("status", updated.status.key)
            put("mastery_level", updated.masteryLevel)
            put("review_count", updated.reviewCount)
            put("correct_count", updated.correctCount)
            put("next_review_at", updated.nextReviewAt)
            put("last_reviewed_at", updated.lastReviewedAt)
            put("created_at", updated.createdAt)
            put("updated_at", updated.updatedAt)
        }
        db.insertWithOnConflict("memorization_items", null, mCv, SQLiteDatabase.CONFLICT_REPLACE)

        val logCv = ContentValues().apply {
            put("log_id", "rev_${UUID.randomUUID().toString().take(12)}")
            put("hadith_uid", hadithUid)
            put("result", result.key)
            put("mastery_after", newMastery)
            put("notes", notes.trim())
            put("reviewed_at", now)
        }
        db.insertOrThrow("review_logs", null, logCv)
        db.setTransactionSuccessful()
        refreshMemorizationInternal(db)
        updated
    } finally {
        db.endTransaction()
    }
}

// ==================== SEARCH HISTORY, BACKUP LOGS, AUTO-BACKUP CONFIG ====================

fun UserDataRepository.recordSearchQuery(query: String) = synchronized(dbLock) {
    val clean = query.trim()
    if (clean.length < 2) return@synchronized
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("query_norm", normalizeUserLabel(clean))
        put("query_text", clean)
        put("searched_at", System.currentTimeMillis())
    }
    db.insertWithOnConflict("search_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    setSearchHistoryCache(querySearchHistory(db))
}

fun UserDataRepository.clearSearchHistoryDb() = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    db.delete("search_history", null, null)
    setSearchHistoryCache(emptyList())
}

fun UserDataRepository.appendBackupLog(log: BackupOperationLog) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("log_id", log.logId)
        put("timestamp", log.timestamp)
        put("operation_type", log.operationType)
        put("file_name", log.fileName)
        put("file_size_bytes", log.fileSizeBytes)
        put("affected_count", log.affectedCount)
        put("status", log.status)
        put("error_details", log.errorDetails)
        put("details_summary", log.detailsSummary)
    }
    db.insertWithOnConflict("backup_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    refreshBackupLogsInternal(db)
}

fun UserDataRepository.saveAutoBackupConfig(config: AutoBackupConfig) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("pref_key", MishkatUserDatabase.PREF_KEY_AUTO_BACKUP_JSON)
        put("pref_value", gson.toJson(config))
    }
    db.insertWithOnConflict("app_preferences", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    setAutoBackupConfigCache(config)
}

// ==================== CORE LEGACY-COMPATIBLE SQLITE OPS ====================

fun UserDataRepository.saveFavoriteDb(rec: SavedHadithRecord) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("hadith_uid", rec.id)
        put("collection_name", rec.collectionName)
        put("hadith_json", rec.hadithJson)
        put("saved_at", rec.savedAt)
    }
    db.insertWithOnConflict("favorites", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    setFavoritesCache(queryFavorites(db))
}

fun UserDataRepository.removeFavoriteDb(hadithUid: String) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    db.delete("favorites", "hadith_uid = ?", arrayOf(hadithUid))
    setFavoritesCache(queryFavorites(db))
}

fun UserDataRepository.saveBookmarkDb(rec: BookmarkRecord) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("hadith_uid", rec.id)
        put("collection_name", rec.collectionName)
        put("book_name", rec.bookName)
        put("hadith_json", rec.hadithJson)
        put("label", rec.label)
        put("created_at", rec.createdAt)
    }
    db.insertWithOnConflict("bookmarks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    setBookmarksCache(queryBookmarks(db))
}

fun UserDataRepository.removeBookmarkDb(hadithUid: String) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    db.delete("bookmarks", "hadith_uid = ?", arrayOf(hadithUid))
    setBookmarksCache(queryBookmarks(db))
}

fun UserDataRepository.saveNoteDb(hadithUid: String, note: String, updatedAt: Long = System.currentTimeMillis()) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    db.beginTransaction()
    try {
        if (note.isBlank()) {
            db.delete("hadith_notes", "hadith_uid = ?", arrayOf(hadithUid))
            db.delete("notes", "hadith_uid = ?", arrayOf(hadithUid))
        } else {
            val clean = note.trim()
            val multiCv = ContentValues().apply {
                put("note_id", "migrated_$hadithUid")
                put("hadith_uid", hadithUid)
                put("note_text", clean)
                put("created_at", updatedAt)
                put("updated_at", updatedAt)
            }
            db.insertWithOnConflict("hadith_notes", null, multiCv, SQLiteDatabase.CONFLICT_REPLACE)
            syncLegacyNoteRow(db, hadithUid)
        }
        db.setTransactionSuccessful()
    } finally {
        db.endTransaction()
    }
    setNotesCache(queryNotes(db))
    setHadithNotesCache(queryHadithNotes(db))
}

fun UserDataRepository.addHadithNoteDb(
    hadithUid: String,
    note: String,
    now: Long = System.currentTimeMillis()
): HadithNoteEntry? {
    val clean = note.trim()
    if (hadithUid.isBlank() || clean.isBlank()) return null
    return synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        val entry = HadithNoteEntry(
            noteId = "note_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            hadithId = hadithUid,
            note = clean,
            createdAt = now,
            updatedAt = now
        )
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("note_id", entry.noteId)
                put("hadith_uid", entry.hadithId)
                put("note_text", entry.note)
                put("created_at", entry.createdAt)
                put("updated_at", entry.updatedAt)
            }
            db.insertOrThrow("hadith_notes", null, cv)
            syncLegacyNoteRow(db, hadithUid)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        setNotesCache(queryNotes(db))
        setHadithNotesCache(queryHadithNotes(db))
        entry
    }
}

fun UserDataRepository.updateHadithNoteDb(
    noteId: String,
    newText: String,
    now: Long = System.currentTimeMillis()
): Boolean {
    val clean = newText.trim()
    if (noteId.isBlank() || clean.isBlank()) return false
    return synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        var updated = false
        db.beginTransaction()
        try {
            val hadithUid = db.rawQuery(
                "SELECT hadith_uid FROM hadith_notes WHERE note_id = ?",
                arrayOf(noteId)
            ).use { c -> if (c.moveToFirst()) c.safeString(0) else "" }
            if (hadithUid.isNotBlank()) {
                val cv = ContentValues().apply {
                    put("note_text", clean)
                    put("updated_at", now)
                }
                updated = db.update("hadith_notes", cv, "note_id = ?", arrayOf(noteId)) > 0
                if (updated) {
                    syncLegacyNoteRow(db, hadithUid)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (updated) {
            setNotesCache(queryNotes(db))
            setHadithNotesCache(queryHadithNotes(db))
        }
        updated
    }
}

fun UserDataRepository.deleteHadithNoteDb(noteId: String): Boolean {
    if (noteId.isBlank()) return false
    return synchronized(dbLock) {
        val db = dbHelper.writableDatabase
        var deleted = false
        db.beginTransaction()
        try {
            val hadithUid = db.rawQuery(
                "SELECT hadith_uid FROM hadith_notes WHERE note_id = ?",
                arrayOf(noteId)
            ).use { c -> if (c.moveToFirst()) c.safeString(0) else "" }
            deleted = db.delete("hadith_notes", "note_id = ?", arrayOf(noteId)) > 0
            if (hadithUid.isNotBlank()) {
                syncLegacyNoteRow(db, hadithUid)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (deleted) {
            setNotesCache(queryNotes(db))
            setHadithNotesCache(queryHadithNotes(db))
        }
        deleted
    }
}

fun UserDataRepository.saveHistoryDb(rec: SavedHadithRecord) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("hadith_uid", rec.id)
        put("collection_name", rec.collectionName)
        put("hadith_json", rec.hadithJson)
        put("viewed_at", rec.savedAt)
    }
    db.insertWithOnConflict("reading_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    setHistoryCache(queryHistory(db))
}

fun UserDataRepository.clearHistoryDb() = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    db.delete("reading_history", null, null)
    setHistoryCache(emptyList())
}

fun UserDataRepository.saveProgressDb(rec: ReadingProgressRecord) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("collection_id", rec.collectionId)
        put("collection_name", rec.collectionName)
        put("book_key", rec.bookKey)
        put("book_name", rec.bookName)
        put("page_index", rec.pageIndex)
        put("updated_at", rec.updatedAt)
    }
    db.insertWithOnConflict("reading_progress", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    setProgressCache(queryProgress(db))
}

fun UserDataRepository.saveScheduleDb(rec: NotificationScheduleRecord) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("id", rec.id)
        put("time_str", rec.timeStr)
        put("hour", rec.hour)
        put("minute", rec.minute)
        put("mode", rec.mode)
        put("target_value", rec.targetValue)
        put("enabled", if (rec.enabled) 1 else 0)
    }
    db.insertWithOnConflict("notification_schedules", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    setSchedulesCache(querySchedules(db))
}

fun UserDataRepository.removeScheduleDb(id: String) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    db.delete("notification_schedules", "id = ?", arrayOf(id))
    setSchedulesCache(querySchedules(db))
}

fun UserDataRepository.saveAppPreferencesDb(prefs: AppPreferences) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("pref_key", MishkatUserDatabase.PREF_KEY_APP_PREFS_JSON)
        put("pref_value", gson.toJson(prefs))
    }
    db.insertWithOnConflict("app_preferences", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    setPrefsCache(prefs)
}

fun UserDataRepository.saveReadingPlanStatsDb(stats: ReadingPlanStats) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("pref_key", MishkatUserDatabase.PREF_KEY_READING_PLAN_JSON)
        put("pref_value", gson.toJson(stats))
    }
    db.insertWithOnConflict("app_preferences", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    setReadingPlanCache(stats)
}

/**
 * Detects user records whose Stable Hadith ID (`uid`) is absent from [knownValidUids].
 * Never deletes any record automatically!
 */
fun UserDataRepository.detectOrphanedUids(knownValidUids: Set<String>): OrphanedUserDataSummary {
    fun missing(uids: Iterable<String>): List<String> = uids.filter { it !in knownValidUids }.distinct()
    val allTagUids = hadithTagsMapFlow.value.keys
    val allColUids = hadithCollectionsMapFlow.value.keys
    return OrphanedUserDataSummary(
        orphanedFavoriteUids = missing(favoritesFlow.value.map { it.id }),
        orphanedBookmarkUids = missing(bookmarksFlow.value.map { it.id }),
        orphanedNoteUids = missing(
            notesFlow.value.map { it.hadithId } + hadithNotesFlow.value.map { it.hadithId }
        ),
        orphanedTagLinkUids = missing(allTagUids),
        orphanedCollectionLinkUids = missing(allColUids),
        orphanedReadStateUids = missing(readStatesFlow.value.keys),
        orphanedMemorizationUids = missing(memorizationFlow.value.map { it.hadithUid })
    )
}

/**
 * Explicitly removes a single orphaned UID ONLY when the user manually confirms.
 */
fun UserDataRepository.removeOrphanedUidManually(uid: String) = synchronized(dbLock) {
    val db = dbHelper.writableDatabase
    db.beginTransaction()
    try {
        db.delete("favorites", "hadith_uid = ?", arrayOf(uid))
        db.delete("bookmarks", "hadith_uid = ?", arrayOf(uid))
        db.delete("notes", "hadith_uid = ?", arrayOf(uid))
        db.delete("hadith_notes", "hadith_uid = ?", arrayOf(uid))
        db.delete("hadith_tags", "hadith_uid = ?", arrayOf(uid))
        db.delete("collection_hadiths", "hadith_uid = ?", arrayOf(uid))
        db.delete("read_states", "hadith_uid = ?", arrayOf(uid))
        db.delete("memorization_items", "hadith_uid = ?", arrayOf(uid))
        db.delete("review_logs", "hadith_uid = ?", arrayOf(uid))
        db.setTransactionSuccessful()
    } finally {
        db.endTransaction()
    }
    refreshAll()
}
