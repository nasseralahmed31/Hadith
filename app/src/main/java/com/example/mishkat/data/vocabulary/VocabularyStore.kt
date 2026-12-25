package com.example.mishkat.data.vocabulary

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.Immutable
import com.example.mishkat.data.search.ArabicNormalizer
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

/**
 * Isolated offline database (`mishkat_vocabulary_store.db`) for rare/difficult hadith word meanings (`enc`).
 *
 * Design guarantees:
 *  - Completely separate from `mishkat_user_data.db` and read-only hadith assets.
 *  - Stores ZERO fabricated/AI-generated definitions; ships empty until trusted scholarly entries
 *    are imported or manually authored and reviewed.
 *  - Supports multiple meanings per word by context, exact char span positions, source citation,
 *    review lifecycle (draft -> approved / rejected), revisions history, and undo.
 */
@Immutable
data class VocabularyEntry(
    val entryId: String = "voc_${UUID.randomUUID().toString().take(12)}",
    val hadithUid: String,
    val wordOriginal: String,
    val wordNormalized: String = ArabicNormalizer.normalize(wordOriginal),
    val charStart: Int = -1,
    val charEnd: Int = -1,
    val contextExcerpt: String = "",
    val shortMeaning: String,
    val sourceName: String,
    val sourceRef: String = "",
    val reviewStatus: String = "draft", // draft | approved | rejected
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
data class VocabularyRevision(
    val revisionId: String,
    val entryId: String,
    val previousMeaning: String,
    val newMeaning: String,
    val previousStatus: String,
    val newStatus: String,
    val timestamp: Long
)

@Immutable
data class VocabularyStats(
    val totalEntries: Int = 0,
    val approvedEntries: Int = 0,
    val draftEntries: Int = 0,
    val rejectedEntries: Int = 0,
    val linkedHadithsCount: Int = 0,
    val distinctSourcesCount: Int = 0
)

class VocabularyStore private constructor(
    context: Context,
    dbName: String = DB_NAME
) : SQLiteOpenHelper(context.applicationContext, dbName, null, DB_VERSION) {

    private val lock = Any()
    private val gson = Gson()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS vocab_entries (
                entry_id TEXT PRIMARY KEY,
                hadith_uid TEXT NOT NULL,
                word_original TEXT NOT NULL,
                word_normalized TEXT NOT NULL,
                char_start INTEGER NOT NULL DEFAULT -1,
                char_end INTEGER NOT NULL DEFAULT -1,
                context_excerpt TEXT NOT NULL DEFAULT '',
                short_meaning TEXT NOT NULL,
                source_name TEXT NOT NULL,
                source_ref TEXT NOT NULL DEFAULT '',
                review_status TEXT NOT NULL DEFAULT 'draft',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_vocab_hadith ON vocab_entries(hadith_uid)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_vocab_norm ON vocab_entries(word_normalized)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_vocab_status ON vocab_entries(review_status)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS vocab_revisions (
                revision_id TEXT PRIMARY KEY,
                entry_id TEXT NOT NULL,
                previous_meaning TEXT NOT NULL,
                new_meaning TEXT NOT NULL,
                previous_status TEXT NOT NULL,
                new_status TEXT NOT NULL,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_vocab_rev_entry ON vocab_revisions(entry_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    fun upsertEntry(entry: VocabularyEntry): Boolean = synchronized(lock) {
        // Strict quality guard: refuse entries without word, concise meaning, or cited source.
        if (entry.hadithUid.isBlank() ||
            entry.wordOriginal.isBlank() ||
            entry.shortMeaning.isBlank() ||
            entry.sourceName.isBlank()
        ) {
            return false
        }
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val normWord = ArabicNormalizer.normalize(entry.wordOriginal)
        db.beginTransaction()
        try {
            val prev = getEntryByIdLocked(db, entry.entryId)
            val cv = ContentValues().apply {
                put("entry_id", entry.entryId)
                put("hadith_uid", entry.hadithUid.trim())
                put("word_original", entry.wordOriginal.trim())
                put("word_normalized", normWord)
                put("char_start", entry.charStart)
                put("char_end", entry.charEnd)
                put("context_excerpt", entry.contextExcerpt.trim())
                put("short_meaning", entry.shortMeaning.trim())
                put("source_name", entry.sourceName.trim())
                put("source_ref", entry.sourceRef.trim())
                put("review_status", entry.reviewStatus)
                put("created_at", prev?.createdAt ?: now)
                put("updated_at", now)
            }
            db.insertWithOnConflict("vocab_entries", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            if (prev != null && (prev.shortMeaning != entry.shortMeaning.trim() || prev.reviewStatus != entry.reviewStatus)) {
                appendRevisionLocked(db, entry.entryId, prev.shortMeaning, entry.shortMeaning.trim(), prev.reviewStatus, entry.reviewStatus, now)
            }
            db.setTransactionSuccessful()
            true
        } finally {
            db.endTransaction()
        }
    }

    fun updateReviewStatus(entryId: String, newStatus: String): Boolean = synchronized(lock) {
        if (newStatus !in setOf("draft", "approved", "rejected")) return false
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val prev = getEntryByIdLocked(db, entryId) ?: return false
            val cv = ContentValues().apply {
                put("review_status", newStatus)
                put("updated_at", now)
            }
            db.update("vocab_entries", cv, "entry_id = ?", arrayOf(entryId))
            appendRevisionLocked(db, entryId, prev.shortMeaning, prev.shortMeaning, prev.reviewStatus, newStatus, now)
            db.setTransactionSuccessful()
            true
        } finally {
            db.endTransaction()
        }
    }

    fun revertLastRevision(entryId: String): Boolean = synchronized(lock) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val rev = db.rawQuery(
                "SELECT revision_id, previous_meaning, previous_status FROM vocab_revisions WHERE entry_id = ? ORDER BY timestamp DESC LIMIT 1",
                arrayOf(entryId)
            ).use { c ->
                if (c.moveToFirst()) Triple(c.getString(0), c.getString(1), c.getString(2)) else null
            } ?: return false

            val cv = ContentValues().apply {
                put("short_meaning", rev.second)
                put("review_status", rev.third)
                put("updated_at", now)
            }
            db.update("vocab_entries", cv, "entry_id = ?", arrayOf(entryId))
            db.delete("vocab_revisions", "revision_id = ?", arrayOf(rev.first))
            db.setTransactionSuccessful()
            true
        } finally {
            db.endTransaction()
        }
    }

    fun getEntriesForHadith(hadithUid: String, approvedOnly: Boolean = true): List<VocabularyEntry> = synchronized(lock) {
        val sql = if (approvedOnly) {
            "SELECT * FROM vocab_entries WHERE hadith_uid = ? AND review_status = 'approved' ORDER BY char_start ASC, word_original ASC"
        } else {
            "SELECT * FROM vocab_entries WHERE hadith_uid = ? ORDER BY char_start ASC, word_original ASC"
        }
        val list = ArrayList<VocabularyEntry>()
        readableDatabase.rawQuery(sql, arrayOf(hadithUid)).use { c ->
            while (c.moveToNext()) list.add(readEntry(c))
        }
        list
    }

    fun searchHadithUidsByTerm(rawQuery: String, approvedOnly: Boolean = true): Set<String> = synchronized(lock) {
        val norm = ArabicNormalizer.normalize(rawQuery)
        if (norm.length < 2) return emptySet()
        val pattern = "%$norm%"
        val sql = if (approvedOnly) {
            "SELECT DISTINCT hadith_uid FROM vocab_entries WHERE review_status = 'approved' AND (word_normalized LIKE ? OR short_meaning LIKE ?)"
        } else {
            "SELECT DISTINCT hadith_uid FROM vocab_entries WHERE word_normalized LIKE ? OR short_meaning LIKE ?"
        }
        val set = HashSet<String>()
        readableDatabase.rawQuery(sql, arrayOf(pattern, "%${rawQuery.trim()}%")).use { c ->
            while (c.moveToNext()) set.add(c.getString(0))
        }
        set
    }

    fun getStats(): VocabularyStats = synchronized(lock) {
        val db = readableDatabase
        fun scalar(sql: String): Int = db.rawQuery(sql, null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        VocabularyStats(
            totalEntries = scalar("SELECT COUNT(*) FROM vocab_entries"),
            approvedEntries = scalar("SELECT COUNT(*) FROM vocab_entries WHERE review_status = 'approved'"),
            draftEntries = scalar("SELECT COUNT(*) FROM vocab_entries WHERE review_status = 'draft'"),
            rejectedEntries = scalar("SELECT COUNT(*) FROM vocab_entries WHERE review_status = 'rejected'"),
            linkedHadithsCount = scalar("SELECT COUNT(DISTINCT hadith_uid) FROM vocab_entries"),
            distinctSourcesCount = scalar("SELECT COUNT(DISTINCT source_name) FROM vocab_entries")
        )
    }

    fun getAllEntries(limit: Int = 200): List<VocabularyEntry> = synchronized(lock) {
        val list = ArrayList<VocabularyEntry>()
        readableDatabase.rawQuery(
            "SELECT * FROM vocab_entries ORDER BY updated_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) list.add(readEntry(c))
        }
        list
    }

    fun getRevisions(entryId: String): List<VocabularyRevision> = synchronized(lock) {
        val list = ArrayList<VocabularyRevision>()
        readableDatabase.rawQuery(
            "SELECT revision_id, entry_id, previous_meaning, new_meaning, previous_status, new_status, timestamp FROM vocab_revisions WHERE entry_id = ? ORDER BY timestamp DESC",
            arrayOf(entryId)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    VocabularyRevision(
                        revisionId = c.getString(0),
                        entryId = c.getString(1),
                        previousMeaning = c.getString(2),
                        newMeaning = c.getString(3),
                        previousStatus = c.getString(4),
                        newStatus = c.getString(5),
                        timestamp = c.getLong(6)
                    )
                )
            }
        }
        list
    }

    /**
     * Imports a trusted JSON array of [VocabularyEntry] items; skips any entry missing
     * source citation or meaning so unverified glosses never enter the database.
     * Imported entries default to `draft` pending scholarly/admin approval unless explicitly approved.
     */
    private data class RawVocabularyImport(
        val entryId: String? = null,
        val hadithUid: String? = null,
        val wordOriginal: String? = null,
        val wordNormalized: String? = null,
        val charStart: Int? = null,
        val charEnd: Int? = null,
        val contextExcerpt: String? = null,
        val shortMeaning: String? = null,
        val sourceName: String? = null,
        val sourceRef: String? = null,
        val reviewStatus: String? = null,
        val createdAt: Long? = null,
        val updatedAt: Long? = null
    )

    fun importFromJson(json: String): Pair<Int, Int> = synchronized(lock) {
        val type = object : TypeToken<List<RawVocabularyImport>>() {}.type
        val parsed = runCatching { gson.fromJson<List<RawVocabularyImport>>(json, type) }.getOrNull() ?: return 0 to 0
        var imported = 0
        var skipped = 0
        val now = System.currentTimeMillis()
        for (item in parsed) {
            val hadithUid = item.hadithUid?.trim().orEmpty()
            val wordOriginal = item.wordOriginal?.trim().orEmpty()
            val shortMeaning = item.shortMeaning?.trim().orEmpty()
            val sourceName = item.sourceName?.trim().orEmpty()
            if (hadithUid.isEmpty() || wordOriginal.isEmpty() || shortMeaning.isEmpty() || sourceName.isEmpty()) {
                skipped++
                continue
            }
            val wordNormalized = item.wordNormalized?.trim()?.takeIf { it.isNotEmpty() }
                ?: ArabicNormalizer.normalize(wordOriginal)
            val status = item.reviewStatus?.trim()?.takeIf { it in setOf("draft", "approved", "rejected") } ?: "draft"
            val sanitized = VocabularyEntry(
                entryId = item.entryId?.trim()?.takeIf { it.isNotEmpty() } ?: "voc_${UUID.randomUUID().toString().take(12)}",
                hadithUid = hadithUid,
                wordOriginal = wordOriginal,
                wordNormalized = wordNormalized,
                charStart = item.charStart ?: -1,
                charEnd = item.charEnd ?: -1,
                contextExcerpt = item.contextExcerpt.orEmpty(),
                shortMeaning = shortMeaning,
                sourceName = sourceName,
                sourceRef = item.sourceRef.orEmpty(),
                reviewStatus = status,
                createdAt = item.createdAt ?: now,
                updatedAt = item.updatedAt ?: now
            )
            if (upsertEntry(sanitized)) imported++ else skipped++
        }
        imported to skipped
    }

    private fun getEntryByIdLocked(db: SQLiteDatabase, entryId: String): VocabularyEntry? {
        return db.rawQuery("SELECT * FROM vocab_entries WHERE entry_id = ?", arrayOf(entryId)).use { c ->
            if (c.moveToFirst()) readEntry(c) else null
        }
    }

    private fun appendRevisionLocked(
        db: SQLiteDatabase,
        entryId: String,
        prevMeaning: String,
        newMeaning: String,
        prevStatus: String,
        newStatus: String,
        ts: Long
    ) {
        val cv = ContentValues().apply {
            put("revision_id", "vrev_${UUID.randomUUID().toString().take(12)}")
            put("entry_id", entryId)
            put("previous_meaning", prevMeaning)
            put("new_meaning", newMeaning)
            put("previous_status", prevStatus)
            put("new_status", newStatus)
            put("timestamp", ts)
        }
        db.insert("vocab_revisions", null, cv)
    }

    private fun readEntry(c: android.database.Cursor): VocabularyEntry = VocabularyEntry(
        entryId = c.getString(c.getColumnIndexOrThrow("entry_id")),
        hadithUid = c.getString(c.getColumnIndexOrThrow("hadith_uid")),
        wordOriginal = c.getString(c.getColumnIndexOrThrow("word_original")),
        wordNormalized = c.getString(c.getColumnIndexOrThrow("word_normalized")),
        charStart = c.getInt(c.getColumnIndexOrThrow("char_start")),
        charEnd = c.getInt(c.getColumnIndexOrThrow("char_end")),
        contextExcerpt = c.getString(c.getColumnIndexOrThrow("context_excerpt")),
        shortMeaning = c.getString(c.getColumnIndexOrThrow("short_meaning")),
        sourceName = c.getString(c.getColumnIndexOrThrow("source_name")),
        sourceRef = c.getString(c.getColumnIndexOrThrow("source_ref")),
        reviewStatus = c.getString(c.getColumnIndexOrThrow("review_status")),
        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
    )

    companion object {
        const val DB_NAME = "mishkat_vocabulary_store.db"
        private const val DB_VERSION = 1
        @Volatile private var instance: VocabularyStore? = null

        fun getInstance(context: Context): VocabularyStore {
            val app = context.applicationContext
            return instance ?: synchronized(this) {
                instance ?: VocabularyStore(app).also { instance = it }
            }
        }

        fun createIsolatedForTests(context: Context, dbName: String): VocabularyStore =
            VocabularyStore(context.applicationContext, dbName)
    }
}
