package com.example.mishkat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.backup.*
import com.example.mishkat.data.local.userdb.*
import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupRestoreTest {

    private lateinit var context: Context
    private lateinit var repo: UserDataRepository
    private lateinit var backupManager: BackupManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MishkatUserDatabase.resetForTests()
        context.deleteDatabase(MishkatUserDatabase.DATABASE_NAME)
        File(context.filesDir, "auto_backups").deleteRecursively()
        File(context.filesDir, "backup_exports").deleteRecursively()
        repo = UserDataRepository(MishkatUserDatabase.getInstance(context))
        backupManager = BackupManager(context, repo)
    }

    @Test
    fun `full and scoped exports serialize cleanly with valid sha256 checksum`() {
        val tag = (repo.createTag("وسم تصدير") as TagMutationResult.Success).tag
        repo.attachTagToHadith("bukhari:1:1:0", tag.tagId)
        val col = (repo.createPersonalCollection("مجموعة تصدير", autoAddHadithUid = "bukhari:1:1:0") as CollectionMutationResult.Success).collection
        repo.saveNoteDb("bukhari:1:1:0", "فائدة مهمة")

        val fullJson = backupManager.serializeEnvelope(backupManager.buildSnapshot(BackupScope.ALL))
        val fullCheck = backupManager.validateAndPreview(fullJson, "full.json")
        assertTrue(fullCheck is BackupValidationResult.Valid)
        val fullPreview = (fullCheck as BackupValidationResult.Valid).preview
        assertTrue(fullPreview.integrityValid)
        assertEquals(1, fullPreview.notesCount)
        assertEquals(1, fullPreview.collectionsCount)
        assertTrue(fullPreview.tagsCount >= 1)

        // Scoped export: NOTES only
        val notesJson = backupManager.serializeEnvelope(backupManager.buildSnapshot(BackupScope.NOTES))
        val notesCheck = backupManager.validateAndPreview(notesJson, "notes.json")
        assertTrue(notesCheck is BackupValidationResult.Valid)
        val notesPreview = (notesCheck as BackupValidationResult.Valid).preview
        assertEquals(BackupScope.NOTES, notesPreview.scope)
        assertEquals(1, notesPreview.notesCount)
        assertEquals(0, notesPreview.collectionsCount)
        assertEquals(0, notesPreview.tagsCount)
    }

    @Test
    fun `corrupted tampered and unsupported schema backups are rejected without mutating db`() {
        repo.saveNoteDb("bukhari:1:1:0", "البيانات الأصلية المحمية")

        val validJson = backupManager.serializeEnvelope(backupManager.buildSnapshot(BackupScope.ALL))

        // 1. Corrupted JSON
        assertTrue(backupManager.validateAndPreview("{broken json", "bad.json") is BackupValidationResult.Invalid)

        // 2. Tampered checksum / payload
        val obj = JsonParser.parseString(validJson).asJsonObject
        obj.addProperty("checksum", "0000000000000000000000000000000000000000000000000000000000000000")
        assertTrue(backupManager.validateAndPreview(obj.toString(), "tampered.json") is BackupValidationResult.Invalid)

        // 3. Unsupported schema version
        val objSchema = JsonParser.parseString(validJson).asJsonObject
        objSchema.addProperty("schemaVersion", 999)
        assertTrue(backupManager.validateAndPreview(objSchema.toString(), "future.json") is BackupValidationResult.Invalid)

        // 4. Wrong format ID
        val objFormat = JsonParser.parseString(validJson).asJsonObject
        objFormat.addProperty("format", "other_app_backup")
        assertTrue(backupManager.validateAndPreview(objFormat.toString(), "other.json") is BackupValidationResult.Invalid)

        // Verify original data completely untouched
        assertEquals("البيانات الأصلية المحمية", repo.notesFlow.value.find { it.hadithId == "bukhari:1:1:0" }?.note)
    }

    @Test
    fun `merge detects conflicts resolves newer wins and unions links without duplicates`() {
        repo.saveNoteDb("uid:conflict:old_local", "ملاحظة قديمة محلياً")
        val col = (repo.createPersonalCollection("مجموعة مشتركة", autoAddHadithUid = "uid:A") as CollectionMutationResult.Success).collection

        // Snapshot represents backup state containing newer note + extra link uid:B + duplicate link uid:A
        val baseSnapshot = backupManager.buildSnapshot(BackupScope.ALL)
        val futureTime = System.currentTimeMillis() + 60_000L
        val modifiedNotes = baseSnapshot.payload.notes.map {
            if (it.hadithId == "uid:conflict:old_local") it.copy(note = "ملاحظة أحدث من النسخة", updatedAt = futureTime) else it
        } + com.example.mishkat.data.local.NoteRecord("uid:new:from_backup", "ملاحظة جديدة", futureTime)

        val modifiedLinks = baseSnapshot.payload.collectionLinks + CollectionHadithLink(
            collectionId = col.collectionId,
            hadithUid = "uid:B",
            sortOrder = 1,
            addedAt = futureTime
        )
        val backupPayload = baseSnapshot.payload.copy(notes = modifiedNotes, collectionLinks = modifiedLinks)
        val envelope = BackupEnvelope(
            format = BackupEnvelope.BACKUP_FORMAT_ID,
            schemaVersion = BackupEnvelope.CURRENT_SCHEMA_VERSION,
            scope = BackupScope.ALL.key,
            appVersion = "1.0",
            createdAt = futureTime,
            checksum = testSha256Hex(com.google.gson.GsonBuilder().disableHtmlEscaping().create().toJson(backupPayload)),
            payload = backupPayload
        )
        val serialized = backupManager.serializeEnvelope(envelope)

        // Mutate local with a strictly newer note that must NOT be overwritten by older backup
        val previewRes = backupManager.validateAndPreview(serialized, "merge.json")
        assertTrue(previewRes is BackupValidationResult.Valid)
        val preview = (previewRes as BackupValidationResult.Valid).preview
        assertTrue(preview.conflicts.isNotEmpty())

        val report = backupManager.restoreBackup(envelope, BackupRestoreMode.MERGE, "merge.json")
        assertTrue(report.success)
        assertTrue(report.addedCount >= 1)
        assertTrue(report.updatedCount >= 1)

        assertEquals("ملاحظة أحدث من النسخة", repo.notesFlow.value.find { it.hadithId == "uid:conflict:old_local" }?.note)
        assertEquals("ملاحظة جديدة", repo.notesFlow.value.find { it.hadithId == "uid:new:from_backup" }?.note)
        val colUids = repo.getHadithUidsInCollection(col.collectionId)
        assertEquals(listOf("uid:A", "uid:B"), colUids)
    }

    @Test
    fun `replace restores exact snapshot and logs backup history`() {
        repo.saveNoteDb("uid:keep", "باقية في النسخة")
        val snap = backupManager.buildSnapshot(BackupScope.ALL)

        // Add temporary record after backup
        repo.saveNoteDb("uid:temp", "مؤقتة يجب أن تختفي عند الاستبدال")
        assertEquals(2, repo.notesFlow.value.size)

        val report = backupManager.restoreBackup(snap, BackupRestoreMode.REPLACE, "replace.json")
        assertTrue(report.success)
        assertEquals(1, repo.notesFlow.value.size)
        assertEquals("باقية في النسخة", repo.notesFlow.value.first().note)
        assertTrue(repo.backupLogsFlow.value.any { it.operationType == "restore" && it.status == "success" })
    }

    @Test
    fun `internal auto backup respects retention limit`() {
        repo.saveAutoBackupConfig(AutoBackupConfig(enabled = true, intervalDays = 1, maxBackupsToKeep = 2))
        backupManager.createInternalBackup(BackupScope.ALL, isAuto = true)
        Thread.sleep(20)
        backupManager.createInternalBackup(BackupScope.ALL, isAuto = true)
        Thread.sleep(20)
        backupManager.createInternalBackup(BackupScope.ALL, isAuto = true)

        val autoFiles = backupManager.listSavedBackups().filter { it.isAutoBackup }
        assertTrue("Expected at most 2 retained auto backups, got ${autoFiles.size}", autoFiles.size <= 2)
    }

    private fun testSha256Hex(input: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
