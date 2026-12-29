package com.example.mishkat.data.backup

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.example.mishkat.data.local.BookmarkRecord
import com.example.mishkat.data.local.ReadingProgressRecord
import com.example.mishkat.data.local.SavedHadithRecord
import com.example.mishkat.data.local.userdb.MemorizationItem
import com.example.mishkat.data.local.userdb.ReadStateRecord

internal data class TagRowSnapshot(
    val updatedAt: Long,
    val name: String,
    val colorKey: String,
    val iconKey: String
)

internal data class CollectionRowSnapshot(
    val first: String, // name
    val second: String, // description
    val third: String, // iconKey
    val fourth: String, // colorKey
    val fifth: Boolean, // isPinned
    val sixth: Int, // sortOrder
    val updatedAt: Long
)

internal fun queryLong(db: SQLiteDatabase, sql: String, args: Array<String>?): Long? {
    db.rawQuery(sql, args).use { c ->
        return if (c.moveToFirst()) c.getLong(0) else null
    }
}

internal fun queryString(db: SQLiteDatabase, sql: String, args: Array<String>?): String? {
    db.rawQuery(sql, args).use { c ->
        return if (c.moveToFirst()) c.getString(0) else null
    }
}

internal fun queryNote(db: SQLiteDatabase, hadithUid: String): Pair<String, Long>? {
    db.rawQuery("SELECT note_text, updated_at FROM notes WHERE hadith_uid = ?", arrayOf(hadithUid)).use { c ->
        return if (c.moveToFirst()) c.getString(0) to c.getLong(1) else null
    }
}

internal fun queryTagRow(db: SQLiteDatabase, sql: String, args: Array<String>): TagRowSnapshot? {
    db.rawQuery(sql, args).use { c ->
        return if (c.moveToFirst()) TagRowSnapshot(c.getLong(1), c.getString(2), c.getString(3), c.getString(4)) else null
    }
}

internal fun queryCollectionRow(db: SQLiteDatabase, colId: String): CollectionRowSnapshot? {
    db.rawQuery(
        "SELECT name, description, icon_key, color_key, is_pinned, sort_order, updated_at FROM personal_collections WHERE collection_id = ?",
        arrayOf(colId)
    ).use { c ->
        return if (c.moveToFirst()) {
            CollectionRowSnapshot(
                first = c.getString(0),
                second = c.getString(1),
                third = c.getString(2),
                fourth = c.getString(3),
                fifth = c.getInt(4) == 1,
                sixth = c.getInt(5),
                updatedAt = c.getLong(6)
            )
        } else null
    }
}

internal fun queryReadState(db: SQLiteDatabase, hadithUid: String): ReadStateRecord? {
    db.rawQuery(
        "SELECT hadith_uid, first_read_at, last_read_at, read_count, collection_id, book_key FROM read_states WHERE hadith_uid = ?",
        arrayOf(hadithUid)
    ).use { c ->
        return if (c.moveToFirst()) {
            ReadStateRecord(
                hadithUid = c.getString(0),
                firstReadAt = c.getLong(1),
                lastReadAt = c.getLong(2),
                readCount = c.getInt(3),
                collectionId = if (c.isNull(4)) null else c.getString(4),
                bookKey = if (c.isNull(5)) null else c.getString(5)
            )
        } else null
    }
}

internal fun insertFavorite(db: SQLiteDatabase, rec: SavedHadithRecord) {
    val cv = ContentValues().apply {
        put("hadith_uid", rec.id)
        put("collection_name", rec.collectionName)
        put("hadith_json", rec.hadithJson)
        put("saved_at", rec.savedAt)
    }
    db.insertWithOnConflict("favorites", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
}

internal fun insertBookmark(db: SQLiteDatabase, rec: BookmarkRecord) {
    val cv = ContentValues().apply {
        put("hadith_uid", rec.id)
        put("collection_name", rec.collectionName)
        put("book_name", rec.bookName)
        put("hadith_json", rec.hadithJson)
        put("label", rec.label)
        put("created_at", rec.createdAt)
    }
    db.insertWithOnConflict("bookmarks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
}

internal fun insertNote(db: SQLiteDatabase, hadithUid: String, note: String, updatedAt: Long) {
    val cv = ContentValues().apply {
        put("hadith_uid", hadithUid)
        put("note_text", note.trim())
        put("updated_at", updatedAt)
    }
    db.insertWithOnConflict("notes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    val multiCv = ContentValues().apply {
        put("note_id", "migrated_$hadithUid")
        put("hadith_uid", hadithUid)
        put("note_text", note.trim())
        put("created_at", updatedAt)
        put("updated_at", updatedAt)
    }
    db.insertWithOnConflict("hadith_notes", null, multiCv, SQLiteDatabase.CONFLICT_REPLACE)
}

internal fun insertHadithNote(
    db: SQLiteDatabase,
    noteId: String,
    hadithUid: String,
    note: String,
    createdAt: Long,
    updatedAt: Long
) {
    val cv = ContentValues().apply {
        put("note_id", noteId)
        put("hadith_uid", hadithUid)
        put("note_text", note.trim())
        put("created_at", createdAt)
        put("updated_at", updatedAt)
    }
    db.insertWithOnConflict("hadith_notes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
}

internal fun insertCollection(db: SQLiteDatabase, col: BackupCollectionRecord) {
    val cv = ContentValues().apply {
        put("collection_id", col.collectionId)
        put("name", col.name)
        put("description", col.description)
        put("icon_key", col.iconKey)
        put("color_key", col.colorKey)
        put("is_pinned", if (col.isPinned) 1 else 0)
        put("sort_order", col.sortOrder)
        put("usage_count", col.usageCount)
        put("created_at", col.createdAt)
        put("updated_at", col.updatedAt)
    }
    db.insertWithOnConflict("personal_collections", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
}

internal fun insertReadState(db: SQLiteDatabase, rs: ReadStateRecord) {
    val cv = ContentValues().apply {
        put("hadith_uid", rs.hadithUid)
        put("first_read_at", rs.firstReadAt)
        put("last_read_at", rs.lastReadAt)
        put("read_count", rs.readCount)
        put("collection_id", rs.collectionId)
        put("book_key", rs.bookKey)
    }
    db.insertWithOnConflict("read_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
}

internal fun insertProgress(db: SQLiteDatabase, pr: ReadingProgressRecord) {
    val cv = ContentValues().apply {
        put("collection_id", pr.collectionId)
        put("collection_name", pr.collectionName)
        put("book_key", pr.bookKey)
        put("book_name", pr.bookName)
        put("page_index", pr.pageIndex)
        put("updated_at", pr.updatedAt)
    }
    db.insertWithOnConflict("reading_progress", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
}

internal fun insertMemorization(db: SQLiteDatabase, m: MemorizationItem) {
    val cv = ContentValues().apply {
        put("hadith_uid", m.hadithUid)
        put("collection_name", m.collectionName)
        put("status", m.status.key)
        put("mastery_level", m.masteryLevel)
        put("review_count", m.reviewCount)
        put("correct_count", m.correctCount)
        put("next_review_at", m.nextReviewAt)
        put("last_reviewed_at", m.lastReviewedAt)
        put("created_at", m.createdAt)
        put("updated_at", m.updatedAt)
    }
    db.insertWithOnConflict("memorization_items", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
}
