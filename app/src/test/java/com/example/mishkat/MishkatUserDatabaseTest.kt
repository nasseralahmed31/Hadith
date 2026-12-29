package com.example.mishkat

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.local.NoteRecord
import com.example.mishkat.data.local.SavedHadithRecord
import com.example.mishkat.data.local.userdb.*
import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MishkatUserDatabaseTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MishkatUserDatabase.resetForTests()
        context.deleteDatabase(MishkatUserDatabase.DATABASE_NAME)
        File(context.filesDir, "saved_hadiths.json").delete()
        File(context.filesDir, "hadith_notes.json").delete()
    }

    @Test
    fun `user data persists across database restart and enforces unique links`() {
        val db1 = MishkatUserDatabase.getInstance(context)
        val repo1 = UserDataRepository(db1)

        val tagRes = repo1.createTag("فوائد مختارة للصباح", colorKey = "gold", iconKey = "star")
        assertTrue(tagRes is TagMutationResult.Success)
        val tag = (tagRes as TagMutationResult.Success).tag

        assertTrue(repo1.attachTagToHadith("bukhari:1:0001:0", tag.tagId))
        // Duplicate attach must be ignored safely
        assertFalse(repo1.attachTagToHadith("bukhari:1:0001:0", tag.tagId))

        val colRes = repo1.createPersonalCollection(
            rawName = "أحاديث الصباح",
            description = "مجموعة مختارة",
            iconKey = "bookmark",
            colorKey = "teal",
            autoAddHadithUid = "bukhari:1:0001:0"
        )
        assertTrue(colRes is CollectionMutationResult.Success)
        val col = (colRes as CollectionMutationResult.Success).collection

        val dupAdd = repo1.addHadithToCollection(col.collectionId, "bukhari:1:0001:0")
        assertFalse(dupAdd.added)
        assertTrue(dupAdd.alreadyExists)

        repo1.saveNoteDb("bukhari:1:0001:0", "ملاحظة شخصية للتجربة")
        repo1.markHadithRead("bukhari:1:0001:0", collectionId = "bukhari", bookKey = "1")

        // Simulate app restart
        MishkatUserDatabase.resetForTests()
        val db2 = MishkatUserDatabase.getInstance(context)
        val repo2 = UserDataRepository(db2)

        assertTrue(repo2.tagsFlow.value.any { it.tagId == tag.tagId && it.hadithCount == 1 })
        assertEquals(listOf("bukhari:1:0001:0"), repo2.getHadithUidsInCollection(col.collectionId))
        assertEquals("ملاحظة شخصية للتجربة", repo2.notesFlow.value.find { it.hadithId == "bukhari:1:0001:0" }?.note)
        assertTrue(repo2.readStatesFlow.value.containsKey("bukhari:1:0001:0"))
    }

    @Test
    fun `legacy json files migrate automatically into sqlite once`() {
        val gson = Gson()
        val saved = listOf(
            SavedHadithRecord(
                id = "muslim:1:0001:0",
                collectionName = "صحيح مسلم",
                hadithJson = """{"uid":"muslim:1:0001:0","text_ar":"نص تجريبي"}""",
                savedAt = 123456L
            )
        )
        val notes = listOf(
            NoteRecord(
                hadithId = "muslim:1:0001:0",
                note = "ملاحظة من الإصدار القديم",
                updatedAt = 234567L
            )
        )
        File(context.filesDir, "saved_hadiths.json").writeText(gson.toJson(saved))
        File(context.filesDir, "hadith_notes.json").writeText(gson.toJson(notes))

        val db = MishkatUserDatabase.getInstance(context)
        val repo = UserDataRepository(db)

        assertTrue(repo.favoritesFlow.value.any { it.id == "muslim:1:0001:0" })
        assertEquals("ملاحظة من الإصدار القديم", repo.notesFlow.value.find { it.hadithId == "muslim:1:0001:0" }?.note)
    }

    @Test
    fun `database onUpgrade preserves existing user rows without data loss`() {
        val dbHelper = MishkatUserDatabase.createIsolatedForTests(context, "upgrade_test.db")
        try {
            val repo = UserDataRepository(dbHelper)
            repo.saveNoteDb("bukhari:2:0010:0", "ملاحظة قبل الترقية")
            val writable: SQLiteDatabase = dbHelper.writableDatabase
            dbHelper.onUpgrade(writable, 1, 2)

            val noteAfter = repo.notesFlow.value.find { it.hadithId == "bukhari:2:0010:0" }?.note
            assertEquals("ملاحظة قبل الترقية", noteAfter)
        } finally {
            dbHelper.close()
            context.deleteDatabase("upgrade_test.db")
        }
    }

    @Test
    fun `orphaned uids are detected without auto deletion and can be removed manually`() {
        val db = MishkatUserDatabase.getInstance(context)
        val repo = UserDataRepository(db)

        repo.saveNoteDb("valid:uid:1", "ملاحظة صالحة")
        repo.saveNoteDb("orphan:uid:999", "ملاحظة يتيمة يجب بقاؤها")
        repo.markHadithRead("orphan:uid:999", "old_col", "1")

        val summary = repo.detectOrphanedUids(knownValidUids = setOf("valid:uid:1"))
        assertTrue(summary.allUniqueOrphanedUids.contains("orphan:uid:999"))
        assertFalse(summary.allUniqueOrphanedUids.contains("valid:uid:1"))

        // Detection MUST NEVER delete orphaned data automatically
        assertNotNull(repo.notesFlow.value.find { it.hadithId == "orphan:uid:999" })

        // Manual removal clears it cleanly
        repo.removeOrphanedUidManually("orphan:uid:999")
        assertNull(repo.notesFlow.value.find { it.hadithId == "orphan:uid:999" })
        assertNotNull(repo.notesFlow.value.find { it.hadithId == "valid:uid:1" })
    }

    @Test
    fun `real sqlite v1 database upgrades to v2 and migrates notes idempotently`() {
        val dbName = "legacy_v1_migration_test.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        // Create a real v1 database with ONLY the legacy single-note table
        val legacyDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            legacyDb.execSQL(
                """
                CREATE TABLE notes (
                    hadith_uid TEXT PRIMARY KEY,
                    note_text TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                "INSERT INTO notes (hadith_uid, note_text, updated_at) VALUES (?, ?, ?)",
                arrayOf<Any>("bukhari:1:0001:0", "الملاحظة الأولى القديمة", 1000L)
            )
            legacyDb.execSQL(
                "INSERT INTO notes (hadith_uid, note_text, updated_at) VALUES (?, ?, ?)",
                arrayOf<Any>("muslim:1:0002:0", "الملاحظة الثانية القديمة", 2000L)
            )
            legacyDb.execSQL(
                "INSERT INTO notes (hadith_uid, note_text, updated_at) VALUES (?, ?, ?)",
                arrayOf<Any>("blank:1:0003:0", "   ", 3000L)
            )
            legacyDb.version = 1
        } finally {
            legacyDb.close()
        }

        // Open through MishkatUserDatabase (triggers onUpgrade 1 -> 2)
        val helper = MishkatUserDatabase.createIsolatedForTests(context, dbName)
        try {
            val repo = UserDataRepository(helper)
            val migrated = repo.hadithNotesFlow.value
            assertEquals("Only non-blank legacy notes should migrate", 2, migrated.size)
            assertEquals("الملاحظة الثانية القديمة", migrated.first { it.hadithId == "muslim:1:0002:0" }.note)
            assertEquals("الملاحظة الأولى القديمة", migrated.first { it.hadithId == "bukhari:1:0001:0" }.note)

            // Re-running migration explicitly must be strictly idempotent (zero duplicates)
            helper.onUpgrade(helper.writableDatabase, 1, 2)
            repo.refreshAll()
            assertEquals(2, repo.hadithNotesFlow.value.size)

            // Legacy table must still remain completely intact (raw count = 3; queryNotes filters blank = 2)
            assertEquals(2, repo.notesFlow.value.size)
            val rawLegacyCount = helper.readableDatabase.rawQuery("SELECT COUNT(*) FROM notes", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
            assertEquals(3, rawLegacyCount)
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `multiple independent notes per hadith support add edit delete and persist across restart`() {
        val db1 = MishkatUserDatabase.getInstance(context)
        val repo1 = UserDataRepository(db1)
        val uid = "bukhari:1:0001:0"

        val n1 = repo1.addHadithNoteDb(uid, "ملاحظة أولى", now = 1000L)
        val n2 = repo1.addHadithNoteDb(uid, "ملاحظة ثانية", now = 2000L)
        val n3 = repo1.addHadithNoteDb(uid, "ملاحظة ثالثة", now = 3000L)

        assertNotNull(n1)
        assertNotNull(n2)
        assertNotNull(n3)
        val afterAdd = repo1.hadithNotesFlow.value.filter { it.hadithId == uid }.sortedByDescending { it.createdAt }
        assertEquals(3, afterAdd.size)
        // Newest-first ordering
        assertEquals(listOf(n3!!.noteId, n2!!.noteId, n1!!.noteId), afterAdd.map { it.noteId })
        // Legacy notes table stays synced to latest
        assertEquals("ملاحظة ثالثة", repo1.notesFlow.value.find { it.hadithId == uid }?.note)

        // Edit middle note independently — others must remain untouched
        val edited = repo1.updateHadithNoteDb(n2.noteId, "ملاحظة ثانية معدّلة", now = 4000L)
        assertTrue(edited)
        val afterEdit = repo1.hadithNotesFlow.value.filter { it.hadithId == uid }
        assertEquals(3, afterEdit.size)
        assertEquals("ملاحظة ثانية معدّلة", afterEdit.first { it.noteId == n2.noteId }.note)
        assertEquals("ملاحظة أولى", afterEdit.first { it.noteId == n1.noteId }.note)
        assertEquals("ملاحظة ثالثة", afterEdit.first { it.noteId == n3.noteId }.note)
        assertEquals(4000L, afterEdit.first { it.noteId == n2.noteId }.updatedAt)

        // Delete third note independently — legacy notes table must sync to remaining latest
        val deleted = repo1.deleteHadithNoteDb(n3.noteId)
        assertTrue(deleted)
        assertEquals(2, repo1.hadithNotesFlow.value.count { it.hadithId == uid })
        assertEquals("ملاحظة ثانية معدّلة", repo1.notesFlow.value.find { it.hadithId == uid }?.note)

        // Simulate app restart
        MishkatUserDatabase.resetForTests()
        val db2 = MishkatUserDatabase.getInstance(context)
        val repo2 = UserDataRepository(db2)
        val persisted = repo2.hadithNotesFlow.value.filter { it.hadithId == uid }
        assertEquals(2, persisted.size)
        assertTrue(persisted.any { it.noteId == n1.noteId && it.note == "ملاحظة أولى" })
        assertTrue(persisted.any { it.noteId == n2.noteId && it.note == "ملاحظة ثانية معدّلة" })
    }
}
