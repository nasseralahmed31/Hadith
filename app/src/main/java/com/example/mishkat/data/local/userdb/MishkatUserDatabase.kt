package com.example.mishkat.data.local.userdb

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.mishkat.data.local.AppPreferences
import com.example.mishkat.data.local.BookmarkRecord
import com.example.mishkat.data.local.NoteRecord
import com.example.mishkat.data.local.NotificationScheduleRecord
import com.example.mishkat.data.local.ReadingPlanStats
import com.example.mishkat.data.local.ReadingProgressRecord
import com.example.mishkat.data.local.SavedHadithRecord
import com.google.gson.Gson
import com.google.gson.JsonParser
import java.io.File

/**
 * Independent local-first SQLite database for all user-authored and reading-state data.
 * Strictly separated from the read-only original hadith dataset in `assets/data/`.
 * Keyed everywhere by Stable Hadith ID (`hadith.uniqueId` / `uid`).
 */
class MishkatUserDatabase private constructor(
    context: Context,
    dbName: String = DATABASE_NAME
) : SQLiteOpenHelper(context.applicationContext, dbName, null, DATABASE_VERSION) {

    private val appContext = context.applicationContext
    private val gson = Gson()
    internal val dbLock = Any()

    init {
        migrateLegacyJsonIfNeeded()
        ensureMultiNotesMigrated()
        seedPresetTagsIfNeeded()
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        createSchema(db)
        setMeta(db, META_SCHEMA_VERSION, DATABASE_VERSION.toString())
        setMeta(db, META_MULTI_NOTES_MIGRATED, "true")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Non-destructive versioned migration hook preserving every existing user record.
        db.beginTransaction()
        try {
            createSchema(db)
            if (oldVersion < 2) {
                migrateSingleNotesToMultiNotes(db)
            }
            setMeta(db, META_LAST_UPGRADED_FROM, oldVersion.toString())
            setMeta(db, META_SCHEMA_VERSION, newVersion.toString())
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun createSchema(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS meta (
                meta_key TEXT PRIMARY KEY,
                meta_value TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS favorites (
                hadith_uid TEXT PRIMARY KEY,
                collection_name TEXT NOT NULL,
                hadith_json TEXT NOT NULL,
                saved_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS bookmarks (
                hadith_uid TEXT PRIMARY KEY,
                collection_name TEXT NOT NULL,
                book_name TEXT NOT NULL,
                hadith_json TEXT NOT NULL,
                label TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS tags (
                tag_id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                normalized_name TEXT NOT NULL UNIQUE,
                color_key TEXT NOT NULL,
                icon_key TEXT NOT NULL,
                is_preset INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS hadith_tags (
                tag_id TEXT NOT NULL,
                hadith_uid TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                PRIMARY KEY (tag_id, hadith_uid),
                FOREIGN KEY (tag_id) REFERENCES tags(tag_id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_hadith_tags_uid ON hadith_tags(hadith_uid)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS notes (
                hadith_uid TEXT PRIMARY KEY,
                note_text TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS hadith_notes (
                note_id TEXT PRIMARY KEY,
                hadith_uid TEXT NOT NULL,
                note_text TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_hadith_notes_uid_time ON hadith_notes(hadith_uid, created_at DESC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS personal_collections (
                collection_id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                icon_key TEXT NOT NULL,
                color_key TEXT NOT NULL,
                is_pinned INTEGER NOT NULL DEFAULT 0,
                sort_order INTEGER NOT NULL DEFAULT 0,
                usage_count INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS collection_hadiths (
                collection_id TEXT NOT NULL,
                hadith_uid TEXT NOT NULL,
                sort_order INTEGER NOT NULL DEFAULT 0,
                added_at INTEGER NOT NULL,
                PRIMARY KEY (collection_id, hadith_uid),
                FOREIGN KEY (collection_id) REFERENCES personal_collections(collection_id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_collection_hadiths_uid ON collection_hadiths(hadith_uid)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS read_states (
                hadith_uid TEXT PRIMARY KEY,
                first_read_at INTEGER NOT NULL,
                last_read_at INTEGER NOT NULL,
                read_count INTEGER NOT NULL DEFAULT 1,
                collection_id TEXT,
                book_key TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_read_states_col_book ON read_states(collection_id, book_key)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS reading_history (
                hadith_uid TEXT PRIMARY KEY,
                collection_name TEXT NOT NULL,
                hadith_json TEXT NOT NULL,
                viewed_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS last_reading_position (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                collection_id TEXT NOT NULL,
                collection_name TEXT NOT NULL,
                book_key TEXT NOT NULL,
                book_name TEXT NOT NULL,
                page_index INTEGER NOT NULL DEFAULT 0,
                hadith_uid TEXT,
                scroll_offset INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS reading_progress (
                collection_id TEXT PRIMARY KEY,
                collection_name TEXT NOT NULL,
                book_key TEXT NOT NULL,
                book_name TEXT NOT NULL,
                page_index INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS book_bookmarks (
                scope_key TEXT PRIMARY KEY,
                scope_type TEXT NOT NULL,
                last_hadith_id TEXT NOT NULL,
                last_index INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS memorization_items (
                hadith_uid TEXT PRIMARY KEY,
                collection_name TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL,
                mastery_level INTEGER NOT NULL DEFAULT 0,
                review_count INTEGER NOT NULL DEFAULT 0,
                correct_count INTEGER NOT NULL DEFAULT 0,
                next_review_at INTEGER NOT NULL,
                last_reviewed_at INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS review_logs (
                log_id TEXT PRIMARY KEY,
                hadith_uid TEXT NOT NULL,
                result TEXT NOT NULL,
                mastery_after INTEGER NOT NULL,
                notes TEXT NOT NULL DEFAULT '',
                reviewed_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_review_logs_uid ON review_logs(hadith_uid)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS search_history (
                query_norm TEXT PRIMARY KEY,
                query_text TEXT NOT NULL,
                searched_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS app_preferences (
                pref_key TEXT PRIMARY KEY,
                pref_value TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS notification_schedules (
                id TEXT PRIMARY KEY,
                time_str TEXT NOT NULL,
                hour INTEGER NOT NULL,
                minute INTEGER NOT NULL,
                mode TEXT NOT NULL,
                target_value TEXT NOT NULL,
                enabled INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS backup_history (
                log_id TEXT PRIMARY KEY,
                timestamp INTEGER NOT NULL,
                operation_type TEXT NOT NULL,
                file_name TEXT NOT NULL,
                file_size_bytes INTEGER NOT NULL,
                affected_count INTEGER NOT NULL,
                status TEXT NOT NULL,
                error_details TEXT NOT NULL DEFAULT '',
                details_summary TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
    }

    internal fun getMeta(db: SQLiteDatabase, key: String): String? {
        db.rawQuery("SELECT meta_value FROM meta WHERE meta_key = ?", arrayOf(key)).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    internal fun setMeta(db: SQLiteDatabase, key: String, value: String) {
        val cv = ContentValues().apply {
            put("meta_key", key)
            put("meta_value", value)
        }
        db.insertWithOnConflict("meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getCurrentSchemaVersion(): Int = DATABASE_VERSION

    fun getLastUpgradedFromVersion(): Int? = synchronized(dbLock) {
        getMeta(readableDatabase, META_LAST_UPGRADED_FROM)?.toIntOrNull()
    }

    /**
     * Copies every non-blank row from the legacy single-note `notes` table into `hadith_notes`
     * using deterministic IDs (`migrated_<uid>`) and CONFLICT_IGNORE so repeated runs never duplicate.
     * Leaves the legacy `notes` table completely untouched.
     */
    internal fun migrateSingleNotesToMultiNotes(db: SQLiteDatabase) {
        val hasLegacyTable = db.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'notes'",
            null
        ).use { it.moveToFirst() }
        if (hasLegacyTable) {
            db.rawQuery("SELECT hadith_uid, note_text, updated_at FROM notes", null).use { c ->
                while (c.moveToNext()) {
                    val uid = if (c.isNull(0)) "" else c.getString(0).orEmpty()
                    val text = if (c.isNull(1)) "" else c.getString(1).orEmpty().trim()
                    val ts = if (c.isNull(2)) System.currentTimeMillis() else c.getLong(2)
                    if (uid.isNotBlank() && text.isNotBlank()) {
                        val cv = ContentValues().apply {
                            put("note_id", "migrated_$uid")
                            put("hadith_uid", uid)
                            put("note_text", text)
                            put("created_at", ts)
                            put("updated_at", ts)
                        }
                        db.insertWithOnConflict("hadith_notes", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                }
            }
        }
        setMeta(db, META_MULTI_NOTES_MIGRATED, "true")
    }

    private fun ensureMultiNotesMigrated() {
        synchronized(dbLock) {
            val db = writableDatabase
            if (getMeta(db, META_MULTI_NOTES_MIGRATED) == "true") return
            db.beginTransaction()
            try {
                migrateSingleNotesToMultiNotes(db)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    private fun seedPresetTagsIfNeeded() {
        synchronized(dbLock) {
            val db = writableDatabase
            if (getMeta(db, META_PRESET_TAGS_SEEDED) == "true") return
            db.beginTransaction()
            try {
                val now = System.currentTimeMillis()
                PresetTags.defaults.forEach { tag ->
                    val cv = ContentValues().apply {
                        put("tag_id", tag.tagId)
                        put("name", tag.name)
                        put("normalized_name", tag.normalizedName)
                        put("color_key", tag.colorKey)
                        put("icon_key", tag.iconKey)
                        put("is_preset", 1)
                        put("created_at", now)
                        put("updated_at", now)
                    }
                    db.insertWithOnConflict("tags", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                }
                setMeta(db, META_PRESET_TAGS_SEEDED, "true")
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    /**
     * One-time, idempotent migration from legacy JSON files in filesDir into SQLite.
     * Leaves original JSON files intact as an extra safety net.
     */
    @Suppress("USELESS_ELVIS")
    internal fun migrateLegacyJsonIfNeeded(forceCheck: Boolean = false) {
        synchronized(dbLock) {
            val db = writableDatabase
            if (!forceCheck && getMeta(db, META_LEGACY_JSON_MIGRATED) == "true") return

            val dir = appContext.filesDir
            db.beginTransaction()
            try {
                // 1. Favorites
                runCatching {
                    readJsonList<SavedHadithRecord>(File(dir, "saved_hadiths.json")).forEach { rec ->
                        val id = (rec.id as String?).orEmpty()
                        if (id.isNotBlank()) {
                            val cv = ContentValues().apply {
                                put("hadith_uid", id)
                                put("collection_name", (rec.collectionName as String?).orEmpty())
                                put("hadith_json", (rec.hadithJson as String?).orEmpty())
                                put("saved_at", rec.savedAt)
                            }
                            db.insertWithOnConflict("favorites", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        }
                    }
                }
                // 2. Bookmarks
                runCatching {
                    readJsonList<BookmarkRecord>(File(dir, "bookmarks.json")).forEach { rec ->
                        val id = (rec.id as String?).orEmpty()
                        if (id.isNotBlank()) {
                            val cv = ContentValues().apply {
                                put("hadith_uid", id)
                                put("collection_name", (rec.collectionName as String?).orEmpty())
                                put("book_name", (rec.bookName as String?).orEmpty())
                                put("hadith_json", (rec.hadithJson as String?).orEmpty())
                                put("label", (rec.label as String?).orEmpty())
                                put("created_at", rec.createdAt)
                            }
                            db.insertWithOnConflict("bookmarks", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        }
                    }
                }
                // 3. Notes
                runCatching {
                    readJsonList<NoteRecord>(File(dir, "hadith_notes.json")).forEach { rec ->
                        val hadithId = (rec.hadithId as String?).orEmpty()
                        val note = (rec.note as String?).orEmpty()
                        if (hadithId.isNotBlank() && note.isNotBlank()) {
                            val cv = ContentValues().apply {
                                put("hadith_uid", hadithId)
                                put("note_text", note)
                                put("updated_at", rec.updatedAt)
                            }
                            db.insertWithOnConflict("notes", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                            val multiCv = ContentValues().apply {
                                put("note_id", "migrated_$hadithId")
                                put("hadith_uid", hadithId)
                                put("note_text", note.trim())
                                put("created_at", rec.updatedAt)
                                put("updated_at", rec.updatedAt)
                            }
                            db.insertWithOnConflict("hadith_notes", null, multiCv, SQLiteDatabase.CONFLICT_IGNORE)
                        }
                    }
                }
                // 4. Reading History
                runCatching {
                    readJsonList<SavedHadithRecord>(File(dir, "reading_history.json")).forEach { rec ->
                        val id = (rec.id as String?).orEmpty()
                        if (id.isNotBlank()) {
                            val cv = ContentValues().apply {
                                put("hadith_uid", id)
                                put("collection_name", (rec.collectionName as String?).orEmpty())
                                put("hadith_json", (rec.hadithJson as String?).orEmpty())
                                put("viewed_at", rec.savedAt)
                            }
                            db.insertWithOnConflict("reading_history", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        }
                    }
                }
                // 5. Reading Progress
                runCatching {
                    readJsonList<ReadingProgressRecord>(File(dir, "reading_progress.json")).forEach { rec ->
                        val colId = (rec.collectionId as String?).orEmpty()
                        if (colId.isNotBlank()) {
                            val cv = ContentValues().apply {
                                put("collection_id", colId)
                                put("collection_name", (rec.collectionName as String?).orEmpty())
                                put("book_key", (rec.bookKey as String?).orEmpty())
                                put("book_name", (rec.bookName as String?).orEmpty())
                                put("page_index", rec.pageIndex)
                                put("updated_at", rec.updatedAt)
                            }
                            db.insertWithOnConflict("reading_progress", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        }
                    }
                }
                // 6. Notification Schedules
                runCatching {
                    readJsonList<NotificationScheduleRecord>(File(dir, "notification_schedules.json")).forEach { rec ->
                        val id = (rec.id as String?).orEmpty()
                        if (id.isNotBlank()) {
                            val safeHour = rec.hour.coerceIn(0, 23)
                            val safeMinute = rec.minute.coerceIn(0, 59)
                            val safeTimeStr = (rec.timeStr as String?)?.takeIf { it.isNotBlank() }
                                ?: String.format(java.util.Locale.US, "%02d:%02d", safeHour, safeMinute)
                            val safeMode = (rec.mode as String?)?.takeIf { it.isNotBlank() } ?: "random"
                            val safeTarget = (rec.targetValue as String?).orEmpty()
                            val cv = ContentValues().apply {
                                put("id", id)
                                put("time_str", safeTimeStr)
                                put("hour", safeHour)
                                put("minute", safeMinute)
                                put("mode", safeMode)
                                put("target_value", safeTarget)
                                put("enabled", if (rec.enabled) 1 else 0)
                            }
                            db.insertWithOnConflict("notification_schedules", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        }
                    }
                }
                // 7. App Preferences
                val prefsFile = File(dir, "app_preferences_v2.json")
                if (prefsFile.exists()) {
                    runCatching {
                        val rawPrefs = gson.fromJson(prefsFile.readText(), AppPreferences::class.java)
                        if (rawPrefs != null) {
                            val prefs = sanitizeAppPreferences(rawPrefs)
                            val cv = ContentValues().apply {
                                put("pref_key", PREF_KEY_APP_PREFS_JSON)
                                put("pref_value", gson.toJson(prefs))
                            }
                            db.insertWithOnConflict("app_preferences", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                            prefs.recentSearches.forEachIndexed { idx, q ->
                                val norm = normalizeUserLabel(q)
                                if (norm.isNotBlank()) {
                                    val sq = ContentValues().apply {
                                        put("query_norm", norm)
                                        put("query_text", q.trim())
                                        put("searched_at", System.currentTimeMillis() - idx * 1000L)
                                    }
                                    db.insertWithOnConflict("search_history", null, sq, SQLiteDatabase.CONFLICT_IGNORE)
                                }
                            }
                        }
                    }
                }
                // 8. Reading Plan Stats -> read_states & app_preferences
                val planFile = File(dir, "reading_plan_stats.json")
                if (planFile.exists()) {
                    runCatching {
                        val rawStats = gson.fromJson(planFile.readText(), ReadingPlanStats::class.java)
                        if (rawStats != null) {
                            val stats = sanitizeReadingPlanStats(rawStats)
                            val cv = ContentValues().apply {
                                put("pref_key", PREF_KEY_READING_PLAN_JSON)
                                put("pref_value", gson.toJson(stats))
                            }
                            db.insertWithOnConflict("app_preferences", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                            val now = System.currentTimeMillis()
                            stats.collectionReadUids.forEach { (colId, uids) ->
                                uids.forEach { uid ->
                                    if (uid.isNotBlank()) {
                                        val rs = ContentValues().apply {
                                            put("hadith_uid", uid)
                                            put("first_read_at", now)
                                            put("last_read_at", now)
                                            put("read_count", 1)
                                            put("collection_id", colId)
                                        }
                                        db.insertWithOnConflict("read_states", null, rs, SQLiteDatabase.CONFLICT_IGNORE)
                                    }
                                }
                            }
                        }
                    }
                }
                setMeta(db, META_LEGACY_JSON_MIGRATED, "true")
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    private inline fun <reified T> readJsonList(file: File): List<T> {
        return try {
            if (!file.exists()) return emptyList()
            val raw = file.readText()
            if (raw.isBlank()) return emptyList()
            val root = JsonParser.parseString(raw)
            if (!root.isJsonArray) return emptyList()
            val array = root.asJsonArray
            val result = ArrayList<T>(array.size())
            for (elem in array) {
                if (elem == null || elem.isJsonNull || !elem.isJsonObject) continue
                val parsed = runCatching { gson.fromJson(elem, T::class.java) }.getOrNull()
                if (parsed != null) {
                    result.add(parsed)
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        const val DATABASE_NAME = "mishkat_user_data.db"
        const val DATABASE_VERSION = 3

        const val META_SCHEMA_VERSION = "schema_version"
        const val META_LAST_UPGRADED_FROM = "last_upgraded_from"
        const val META_LEGACY_JSON_MIGRATED = "legacy_json_migrated_v1"
        const val META_MULTI_NOTES_MIGRATED = "multi_notes_migrated_v2"
        const val META_PRESET_TAGS_SEEDED = "preset_tags_seeded_v1"
        const val META_READ_STATES_SANITIZED_SIG = "read_states_sanitized_sig_v3"

        const val PREF_KEY_APP_PREFS_JSON = "app_preferences_json"
        const val PREF_KEY_READING_PLAN_JSON = "reading_plan_stats_json"
        const val PREF_KEY_AUTO_BACKUP_JSON = "auto_backup_config_json"

        @Volatile
        private var instance: MishkatUserDatabase? = null

        fun getInstance(context: Context): MishkatUserDatabase {
            val app = context.applicationContext
            val current = instance
            if (current != null && current.appContext === app) return current
            return synchronized(this) {
                val existing = instance
                if (existing != null && existing.appContext === app) {
                    existing
                } else {
                    existing?.close()
                    MishkatUserDatabase(app).also { instance = it }
                }
            }
        }

        /**
         * Resets the singleton cleanly (used by unit/Robolectric tests for fresh DB restart checks).
         */
        fun resetForTests() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
        }

        /**
         * Opens an isolated database instance for migration/restart tests without colliding with default singleton.
         */
        fun createIsolatedForTests(context: Context, dbName: String): MishkatUserDatabase {
            return MishkatUserDatabase(context.applicationContext, dbName)
        }
    }
}
