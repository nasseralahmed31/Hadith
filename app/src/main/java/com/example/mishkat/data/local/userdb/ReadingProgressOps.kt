package com.example.mishkat.data.local.userdb

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.example.mishkat.data.local.ReadingPlanStats
import kotlin.math.roundToInt

private fun Cursor.safeBookmarkStr(index: Int): String =
    if (isNull(index)) "" else (getString(index) ?: "")

/**
 * Defensive UI clamping formula guaranteeing read count never exceeds total count
 * and percentage stays strictly within 0..100.
 */
fun computeClampedProgress(actualReadCount: Int, totalCount: Int): ClampedProgress {
    val safeTotal = totalCount.coerceAtLeast(0)
    val safeRead = actualReadCount.coerceIn(0, safeTotal)
    val pct = if (safeTotal > 0) {
        ((safeRead.toFloat() / safeTotal.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    } else {
        0
    }
    return ClampedProgress(
        safeReadCount = safeRead,
        totalCount = safeTotal,
        percentage = pct
    )
}

/**
 * Computes strict scope intersection between the user's unique read IDs and the section's
 * actual valid hadith IDs. Never counts duplicates or out-of-scope records.
 */
fun computeScopedReadProgress(
    userReadUids: Set<String>,
    validScopeHadithIds: Set<String>,
    displayTotalOverride: Int? = null
): ClampedProgress {
    val total = displayTotalOverride?.coerceAtLeast(0) ?: validScopeHadithIds.size
    if (validScopeHadithIds.isEmpty()) {
        return computeClampedProgress(0, total)
    }
    var count = 0
    for (uid in validScopeHadithIds) {
        if (uid in userReadUids) count++
    }
    return computeClampedProgress(count, total)
}

/**
 * Resolves the exact resume index inside [currentHadithIds] using the per-scope bookmark.
 * 1. Exact lookup by `lastHadithId` in the current list.
 * 2. Fallback to `lastIndex` clamped to valid bounds if the ID changed/missing.
 * 3. First-time open returns index 0 with `isFirstTime = true`.
 */
fun resolveResumeTarget(
    bookmark: BookBookmarkRecord?,
    currentHadithIds: List<String>,
    readUids: Set<String>
): ResumeTarget {
    if (currentHadithIds.isEmpty()) {
        return ResumeTarget(targetIndex = 0, targetHadithId = null, isFirstTime = true, isCompleted = false)
    }
    val allIdsSet = currentHadithIds.toSet()
    val readCount = allIdsSet.count { it in readUids }
    val allRead = readCount >= allIdsSet.size

    if (bookmark == null || bookmark.lastHadithId.isBlank()) {
        return ResumeTarget(
            targetIndex = 0,
            targetHadithId = currentHadithIds.first(),
            isFirstTime = readCount == 0,
            isCompleted = allRead
        )
    }

    val byIdIdx = currentHadithIds.indexOf(bookmark.lastHadithId)
    val resolvedIdx = if (byIdIdx >= 0) {
        byIdIdx
    } else {
        bookmark.lastIndex.coerceIn(0, currentHadithIds.lastIndex)
    }
    val isAtEnd = resolvedIdx >= currentHadithIds.lastIndex
    return ResumeTarget(
        targetIndex = resolvedIdx,
        targetHadithId = currentHadithIds[resolvedIdx],
        isFirstTime = false,
        isCompleted = allRead || (isAtEnd && currentHadithIds[resolvedIdx] in readUids)
    )
}

object BookBookmarkKeys {
    fun collection(collectionId: String): String = "collection:$collectionId"
    fun book(collectionId: String, bookKey: String): String = "book:$collectionId:$bookKey"
    fun qudsi(): String = "qudsi:all"
    fun topic(topicId: String): String = "topic:$topicId"
    fun narrator(normalizedName: String): String = "narrator:$normalizedName"
}

internal fun UserDataRepository.queryBookBookmarks(db: SQLiteDatabase): Map<String, BookBookmarkRecord> {
    val map = LinkedHashMap<String, BookBookmarkRecord>()
    val hasTable = db.rawQuery(
        "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'book_bookmarks'",
        null
    ).use { it.moveToFirst() }
    if (!hasTable) return map
    db.rawQuery(
        "SELECT scope_key, scope_type, last_hadith_id, last_index, updated_at FROM book_bookmarks",
        null
    ).use { c ->
        while (c.moveToNext()) {
            val key = c.safeBookmarkStr(0)
            val lastId = c.safeBookmarkStr(2)
            if (key.isBlank() || lastId.isBlank()) continue
            map[key] = BookBookmarkRecord(
                scopeKey = key,
                scopeType = c.safeBookmarkStr(1).ifBlank { "book" },
                lastHadithId = lastId,
                lastIndex = c.getInt(3).coerceAtLeast(0),
                updatedAt = c.getLong(4)
            )
        }
    }
    return map
}

fun UserDataRepository.saveBookBookmarkDb(
    scopeKey: String,
    scopeType: String,
    lastHadithId: String,
    lastIndex: Int,
    updatedAt: Long = System.currentTimeMillis()
) = synchronized(dbLock) {
    if (scopeKey.isBlank() || lastHadithId.isBlank()) return@synchronized
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
        put("scope_key", scopeKey)
        put("scope_type", scopeType.ifBlank { "book" })
        put("last_hadith_id", lastHadithId)
        put("last_index", lastIndex.coerceAtLeast(0))
        put("updated_at", updatedAt)
    }
    db.insertWithOnConflict("book_bookmarks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    refreshBookBookmarksInternal(db)
}

fun UserDataRepository.clearBookBookmarkDb(scopeKey: String) = synchronized(dbLock) {
    if (scopeKey.isBlank()) return@synchronized
    val db = dbHelper.writableDatabase
    db.delete("book_bookmarks", "scope_key = ?", arrayOf(scopeKey))
    refreshBookBookmarksInternal(db)
}

/**
 * One-time migration & sanitization pass keyed by [catalogSignature].
 * Removes stale/orphaned hadith IDs not present in [validUids] and strictly deduplicates
 * both `read_states` and `reading_plan_stats_json.collectionReadUids` without touching valid progress.
 */
fun UserDataRepository.sanitizeReadStatesAgainstValidUids(
    validUids: Set<String>,
    catalogSignature: String
): Int = synchronized(dbLock) {
    if (validUids.isEmpty() || catalogSignature.isBlank()) return@synchronized 0
    val db = dbHelper.writableDatabase
    val alreadyDone = dbHelper.getMeta(db, MishkatUserDatabase.META_READ_STATES_SANITIZED_SIG) == catalogSignature
    if (alreadyDone) return@synchronized 0

    var removedCount = 0
    db.beginTransaction()
    try {
        // 1. Prune stale/orphaned read_states entries
        val staleReadUids = mutableListOf<String>()
        db.rawQuery("SELECT hadith_uid FROM read_states", null).use { c ->
            while (c.moveToNext()) {
                val uid = c.safeBookmarkStr(0)
                if (uid.isBlank() || uid !in validUids) {
                    staleReadUids.add(uid)
                }
            }
        }
        staleReadUids.forEach { uid ->
            removedCount += db.delete("read_states", "hadith_uid = ?", arrayOf(uid))
        }

        // 2. Clean & deduplicate legacy ReadingPlanStats cache against validUids and keep in sync with read_states
        val currentPlan = queryReadingPlanStats(db)
        val cleanToday = currentPlan.todayReadUids.filter { it.isNotBlank() && it in validUids }.distinct()
        val cleanCollections = LinkedHashMap<String, List<String>>()
        val allUniquePlanUids = LinkedHashSet<String>()
        currentPlan.collectionReadUids.forEach { (colId, uids) ->
            if (colId.isNotBlank()) {
                val cleaned = uids.filter { it.isNotBlank() && it in validUids }.distinct()
                if (cleaned.isNotEmpty()) {
                    cleanCollections[colId] = cleaned
                    allUniquePlanUids.addAll(cleaned)
                }
            }
        }
        // Backfill read_states with any valid UID from legacy collectionReadUids that wasn't already recorded
        val now = System.currentTimeMillis()
        cleanCollections.forEach { (colId, uids) ->
            uids.forEach { uid ->
                val cv = ContentValues().apply {
                    put("hadith_uid", uid)
                    put("first_read_at", now)
                    put("last_read_at", now)
                    put("read_count", 1)
                    put("collection_id", colId)
                }
                db.insertWithOnConflict("read_states", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
        val cleanReadStatesCount = db.rawQuery("SELECT COUNT(*) FROM read_states", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        val cleanedPlan = ReadingPlanStats(
            streakDays = currentPlan.streakDays.coerceAtLeast(0),
            lastActiveDate = currentPlan.lastActiveDate,
            todayDate = currentPlan.todayDate,
            todayReadUids = cleanToday,
            totalReadCount = cleanReadStatesCount.coerceAtLeast(allUniquePlanUids.size),
            collectionReadUids = cleanCollections
        )
        val prefCv = ContentValues().apply {
            put("pref_key", MishkatUserDatabase.PREF_KEY_READING_PLAN_JSON)
            put("pref_value", gson.toJson(cleanedPlan))
        }
        db.insertWithOnConflict("app_preferences", null, prefCv, SQLiteDatabase.CONFLICT_REPLACE)

        dbHelper.setMeta(db, MishkatUserDatabase.META_READ_STATES_SANITIZED_SIG, catalogSignature)
        db.setTransactionSuccessful()
    } finally {
        db.endTransaction()
    }
    refreshReadStatesInternal(db)
    setReadingPlanCache(queryReadingPlanStats(db))
    removedCount
}
