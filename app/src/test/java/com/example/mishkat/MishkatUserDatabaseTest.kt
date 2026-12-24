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
}
