package com.example.mishkat.data.backup

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.example.BuildConfig
import com.example.mishkat.data.local.userdb.*
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Full Local-First JSON Backup & Restore engine.
 * - Exports user data ONLY (never the original hadith database).
 * - Protects integrity with SHA-256 checksum over canonical payload JSON.
 * - Validates JSON syntax, schema version, required fields, types, relations & checksum before ANY mutation.
 * - Detects conflicts and executes Merge/Replace inside a single SQLite transaction.
 */
class BackupManager(
    private val context: Context,
    private val userRepo: UserDataRepository
) {
    private val gson: Gson = GsonBuilder().disableHtmlEscaping().create()
    private val autoBackupDir = File(context.filesDir, "auto_backups").apply { mkdirs() }
    private val exportCacheDir = File(context.filesDir, "backup_exports").apply { mkdirs() }

    fun buildSnapshot(scope: BackupScope = BackupScope.ALL): BackupEnvelope {
        val includeAll = scope == BackupScope.ALL
        val payload = BackupPayload(
            favorites = if (includeAll || scope == BackupScope.FAVORITES) userRepo.favoritesFlow.value else emptyList(),
            bookmarks = if (includeAll) userRepo.bookmarksFlow.value else emptyList(),
            notes = if (includeAll || scope == BackupScope.NOTES) userRepo.notesFlow.value else emptyList(),
            hadithNotes = if (includeAll || scope == BackupScope.NOTES) userRepo.hadithNotesFlow.value else emptyList(),
            tags = if (includeAll || scope == BackupScope.TAGS) {
                userRepo.tagsFlow.value.map {
                    BackupTagRecord(
                        tagId = it.tagId,
                        name = it.name,
                        normalizedName = it.normalizedName,
                        colorKey = it.colorKey,
                        iconKey = it.iconKey,
                        isPreset = it.isPreset,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt
                    )
                }
            } else emptyList(),
            tagLinks = if (includeAll || scope == BackupScope.TAGS) {
                userRepo.hadithTagsMapFlow.value.flatMap { (uid, tagIds) ->
                    tagIds.map { tid -> HadithTagLink(tagId = tid, hadithUid = uid) }
                }
            } else emptyList(),
            collections = if (includeAll || scope == BackupScope.COLLECTIONS) {
                userRepo.collectionsFlow.value.map {
                    BackupCollectionRecord(
                        collectionId = it.collectionId,
                        name = it.name,
                        description = it.description,
                        iconKey = it.iconKey,
                        colorKey = it.colorKey,
                        isPinned = it.isPinned,
                        sortOrder = it.sortOrder,
                        usageCount = it.usageCount,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt
                    )
                }
            } else emptyList(),
            collectionLinks = if (includeAll || scope == BackupScope.COLLECTIONS) {
                userRepo.collectionLinksMapFlow.value.values.flatten()
            } else emptyList(),
            readStates = if (includeAll) userRepo.readStatesFlow.value.values.toList() else emptyList(),
            readingHistory = if (includeAll) userRepo.historyFlow.value else emptyList(),
            readingProgress = if (includeAll) userRepo.progressFlow.value else emptyList(),
            lastReadingPosition = if (includeAll) userRepo.lastReadingPositionFlow.value else null,
            memorizationItems = if (includeAll || scope == BackupScope.MEMORIZATION) userRepo.memorizationFlow.value else emptyList(),
            reviewLogs = if (includeAll || scope == BackupScope.MEMORIZATION) userRepo.reviewLogsFlow.value else emptyList(),
            searchHistory = if (includeAll) userRepo.searchHistoryFlow.value else emptyList(),
            preferences = if (includeAll) userRepo.prefsFlow.value else null,
            readingPlanStats = if (includeAll) userRepo.readingPlanFlow.value else null,
            schedules = if (includeAll) userRepo.scheduleFlow.value else emptyList()
        )
        val payloadJson = gson.toJson(payload)
        return BackupEnvelope(
            format = BackupEnvelope.BACKUP_FORMAT_ID,
            schemaVersion = BackupEnvelope.CURRENT_SCHEMA_VERSION,
            scope = scope.key,
            appVersion = BuildConfig.VERSION_NAME,
            createdAt = System.currentTimeMillis(),
            checksum = sha256Hex(payloadJson),
            payload = payload
        )
    }

    fun serializeEnvelope(envelope: BackupEnvelope): String = gson.toJson(envelope)

    fun generateBackupFileName(scope: BackupScope, isAuto: Boolean = false): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val prefix = if (isAuto) "mishkat_auto" else "mishkat_backup"
        val scopePart = if (scope == BackupScope.ALL) "full" else scope.key
        return "${prefix}_${scopePart}_$stamp.json"
    }

    fun createInternalBackup(
        scope: BackupScope = BackupScope.ALL,
        isAuto: Boolean = false
    ): BackupFileInfo {
        val envelope = buildSnapshot(scope)
        val json = serializeEnvelope(envelope)
        val fileName = generateBackupFileName(scope, isAuto)
        val targetDir = if (isAuto) autoBackupDir else exportCacheDir
        val file = File(targetDir, fileName)
        file.writeText(json, Charsets.UTF_8)

        if (isAuto) {
            pruneAutoBackups(userRepo.autoBackupConfigFlow.value.maxBackupsToKeep.coerceAtLeast(1))
        }

        val count = envelope.payload.totalRecordCount()
        userRepo.appendBackupLog(
            BackupOperationLog(
                logId = "blog_${UUID.randomUUID().toString().take(12)}",
                timestamp = System.currentTimeMillis(),
                operationType = if (isAuto) "auto_backup" else "create",
                fileName = fileName,
                fileSizeBytes = file.length(),
                affectedCount = count,
                status = "success",
                detailsSummary = scope.labelAr
            )
        )
        return inspectBackupFile(file, isAuto)
    }

    fun exportToUri(uri: Uri, fileName: String, scope: BackupScope = BackupScope.ALL): Result<Long> {
        return try {
            val envelope = buildSnapshot(scope)
            val bytes = serializeEnvelope(envelope).toByteArray(Charsets.UTF_8)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return Result.failure(IllegalStateException("تعذر فتح ملف التصدير للكتابة"))
            userRepo.appendBackupLog(
                BackupOperationLog(
                    logId = "blog_${UUID.randomUUID().toString().take(12)}",
                    timestamp = System.currentTimeMillis(),
                    operationType = "export",
                    fileName = fileName,
                    fileSizeBytes = bytes.size.toLong(),
                    affectedCount = envelope.payload.totalRecordCount(),
                    status = "success",
                    detailsSummary = scope.labelAr
                )
            )
            Result.success(bytes.size.toLong())
        } catch (e: Exception) {
            userRepo.appendBackupLog(
                BackupOperationLog(
                    logId = "blog_${UUID.randomUUID().toString().take(12)}",
                    timestamp = System.currentTimeMillis(),
                    operationType = "export",
                    fileName = fileName,
                    fileSizeBytes = 0L,
                    affectedCount = 0,
                    status = "failed",
                    errorDetails = e.localizedMessage ?: "خطأ أثناء التصدير"
                )
            )
            Result.failure(e)
        }
    }

    fun readTextFromUri(uri: Uri): Result<String> {
        return try {
            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: return Result.failure(IllegalStateException("تعذر قراءة الملف المختار"))
            Result.success(text)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun listSavedBackups(): List<BackupFileInfo> {
        val autoFiles = autoBackupDir.listFiles { f -> f.isFile && f.extension.equals("json", true) }
            ?.map { inspectBackupFile(it, isAuto = true) }.orEmpty()
        val manualFiles = exportCacheDir.listFiles { f -> f.isFile && f.extension.equals("json", true) }
            ?.map { inspectBackupFile(it, isAuto = false) }.orEmpty()
        return (autoFiles + manualFiles).sortedByDescending { it.createdAt }
    }

    fun deleteSavedBackup(fileInfo: BackupFileInfo): Boolean {
        val f = File(fileInfo.absolutePath)
        val deleted = f.exists() && f.delete()
        userRepo.appendBackupLog(
            BackupOperationLog(
                logId = "blog_${UUID.randomUUID().toString().take(12)}",
                timestamp = System.currentTimeMillis(),
                operationType = "delete",
                fileName = fileInfo.fileName,
                fileSizeBytes = fileInfo.fileSizeBytes,
                affectedCount = 0,
                status = if (deleted) "success" else "failed",
                errorDetails = if (deleted) "" else "الملف غير موجود"
            )
        )
        return deleted
    }

    fun pruneAutoBackups(maxKeep: Int) {
        val files = autoBackupDir.listFiles { f -> f.isFile && f.extension.equals("json", true) }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
        if (files.size > maxKeep) {
            files.drop(maxKeep).forEach { it.delete() }
        }
    }

    fun createShareableExportFile(scope: BackupScope = BackupScope.ALL): File {
        val envelope = buildSnapshot(scope)
        val fileName = generateBackupFileName(scope, isAuto = false)
        val file = File(exportCacheDir, fileName)
        file.writeText(serializeEnvelope(envelope), Charsets.UTF_8)
        userRepo.appendBackupLog(
            BackupOperationLog(
                logId = "blog_${UUID.randomUUID().toString().take(12)}",
                timestamp = System.currentTimeMillis(),
                operationType = "create",
                fileName = fileName,
                fileSizeBytes = file.length(),
                affectedCount = envelope.payload.totalRecordCount(),
                status = "success",
                detailsSummary = "تجهيز للمشاركة · ${scope.labelAr}"
            )
        )
        return file
    }

    private fun inspectBackupFile(file: File, isAuto: Boolean): BackupFileInfo {
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
        val validation = validateAndPreview(raw, file.name, file.length())
        return when (validation) {
            is BackupValidationResult.Valid -> {
                val p = validation.preview
                BackupFileInfo(
                    fileName = file.name,
                    absolutePath = file.absolutePath,
                    createdAt = p.createdAt,
                    fileSizeBytes = file.length(),
                    schemaVersion = p.schemaVersion,
                    scope = p.scope,
                    favoritesCount = p.favoritesCount,
                    notesCount = p.notesCount,
                    tagsCount = p.tagsCount,
                    collectionsCount = p.collectionsCount,
                    readStatesCount = p.readStatesCount,
                    memorizationCount = p.memorizationCount,
                    reviewLogsCount = p.reviewLogsCount,
                    integrityValid = p.integrityValid,
                    isAutoBackup = isAuto
                )
            }
            is BackupValidationResult.Invalid -> {
                BackupFileInfo(
                    fileName = file.name,
                    absolutePath = file.absolutePath,
                    createdAt = file.lastModified(),
                    fileSizeBytes = file.length(),
                    schemaVersion = 0,
                    scope = BackupScope.ALL,
                    favoritesCount = 0,
                    notesCount = 0,
                    tagsCount = 0,
                    collectionsCount = 0,
                    readStatesCount = 0,
                    memorizationCount = 0,
                    reviewLogsCount = 0,
                    integrityValid = false,
                    isAutoBackup = isAuto
                )
            }
        }
    }

    /**
     * Strict validation & conflict preview BEFORE touching any DB table.
     */
    fun validateAndPreview(
        rawJson: String,
        fileName: String,
        fileSizeBytes: Long = rawJson.toByteArray(Charsets.UTF_8).size.toLong()
    ): BackupValidationResult {
        if (rawJson.isBlank()) {
            return BackupValidationResult.Invalid("الملف فارغ ولا يحتوي على بيانات صالحة.")
        }
        val rootObj: JsonObject = try {
            val parsed = JsonParser.parseString(rawJson)
            if (!parsed.isJsonObject) {
                return BackupValidationResult.Invalid("صيغة الملف غير مدعومة (يجب أن يكون كائن JSON).")
            }
            parsed.asJsonObject
        } catch (e: Exception) {
            return BackupValidationResult.Invalid("ملف JSON تالف أو غير قابل للقراءة.", e.localizedMessage.orEmpty())
        }

        // Required envelope fields check
        val format = rootObj.get("format")?.takeIf { it.isJsonPrimitive }?.asString
        if (format != BackupEnvelope.BACKUP_FORMAT_ID) {
            return BackupValidationResult.Invalid("هذا الملف ليس نسخة احتياطية خاصة بتطبيق مِشكاة.")
        }
        val schemaVersion = rootObj.get("schemaVersion")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt
            ?: return BackupValidationResult.Invalid("الملف يفتقد رقم إصدار المخطط (schemaVersion).")
        if (schemaVersion < 1 || schemaVersion > BackupEnvelope.CURRENT_SCHEMA_VERSION) {
            return BackupValidationResult.Invalid("إصدار مخطط النسخة ($schemaVersion) غير مدعوم في هذا الإصدار من التطبيق.")
        }
        val checksum = rootObj.get("checksum")?.takeIf { it.isJsonPrimitive }?.asString
            ?: return BackupValidationResult.Invalid("الملف يفتقد بصمة التحقق من السلامة (checksum).")
        val payloadElem = rootObj.get("payload")
        if (payloadElem == null || !payloadElem.isJsonObject) {
            return BackupValidationResult.Invalid("قسم البيانات (payload) مفقود أو تالف.")
        }

        val envelope = try {
            gson.fromJson(rootObj, BackupEnvelope::class.java)
        } catch (e: Exception) {
            return BackupValidationResult.Invalid("تعذر تحليل محتويات النسخة الاحتياطية.", e.localizedMessage.orEmpty())
        } ?: return BackupValidationResult.Invalid("تعذر تحليل محتويات النسخة الاحتياطية.")

        // Verify SHA-256 checksum over canonical payload JSON
        val expectedChecksum = sha256Hex(gson.toJson(envelope.payload))
        if (!checksum.equals(expectedChecksum, ignoreCase = true)) {
            return BackupValidationResult.Invalid(
                "فشل التحقق من سلامة الملف (checksum غير مطابق) — قد يكون الملف تالفاً أو معدّلاً."
            )
        }

        // Validate relational integrity (tagLinks referencing known tagIds, collectionLinks referencing known collectionIds)
        val p = envelope.payload
        val scope = BackupScope.fromKey(envelope.scope)
        val tagIds = p.tags.map { it.tagId }.toSet()
        val colIds = p.collections.map { it.collectionId }.toSet()

        if (p.tags.any { it.tagId.isBlank() || it.name.isBlank() }) {
            return BackupValidationResult.Invalid("بعض الوسوم في النسخة تحتوي على معرف أو اسم غير صالح.")
        }
        if (p.collections.any { it.collectionId.isBlank() || it.name.isBlank() }) {
            return BackupValidationResult.Invalid("بعض المجموعات في النسخة تحتوي على معرف أو اسم غير صالح.")
        }
        if (p.favorites.any { it.id.isBlank() } || p.notes.any { it.hadithId.isBlank() }) {
            return BackupValidationResult.Invalid("بعض السجلات في النسخة تفتقد المعرف الثابت للحديث.")
        }

        // Ensure no link crashes foreign keys — count unlinked cleanly during conflict preview
        val validTagLinksCount = p.tagLinks.count { it.tagId in tagIds && it.hadithUid.isNotBlank() }
        val validColLinksCount = p.collectionLinks.count { it.collectionId in colIds && it.hadithUid.isNotBlank() }

        // Detect conflicts against current local SQLite state
        val (conflicts, newCount, existingCount) = detectConflicts(p)

        val preview = BackupPreview(
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            schemaVersion = schemaVersion,
            scope = scope,
            createdAt = envelope.createdAt,
            favoritesCount = p.favorites.size,
            bookmarksCount = p.bookmarks.size,
            notesCount = p.notes.size,
            tagsCount = p.tags.size,
            tagLinksCount = validTagLinksCount,
            collectionsCount = p.collections.size,
            collectionLinksCount = validColLinksCount,
            memorizationCount = p.memorizationItems.size,
            reviewLogsCount = p.reviewLogs.size,
            readStatesCount = p.readStates.size,
            readingHistoryCount = p.readingHistory.size,
            hasPreferences = p.preferences != null,
            hasLastPosition = p.lastReadingPosition != null,
            searchHistoryCount = p.searchHistory.size,
            integrityValid = true,
            conflicts = conflicts,
            newItemsEstimate = newCount,
            existingItemsEstimate = existingCount
        )
        return BackupValidationResult.Valid(envelope, preview)
    }

    private fun detectConflicts(p: BackupPayload): Triple<List<ConflictItem>, Int, Int> {
        val conflicts = mutableListOf<ConflictItem>()
        var newCount = 0
        var existingCount = 0

        val localNotes = userRepo.notesFlow.value.associateBy { it.hadithId }
        p.notes.forEach { n ->
            val local = localNotes[n.hadithId]
            when {
                local == null -> newCount++
                local.note == n.note -> existingCount++
                else -> {
                    existingCount++
                    val rule = if (n.updatedAt > local.updatedAt) "النسخة أحدث — سيتم تحديث الملاحظة"
                    else "المحلية أحدث — سيتم الاحتفاظ بالملاحظة المحلية"
                    conflicts.add(
                        ConflictItem(
                            entityType = "ملاحظة",
                            entityLabel = "حديث #${n.hadithId.take(12)}",
                            localSummary = local.note.take(40),
                            backupSummary = n.note.take(40),
                            resolutionRule = rule
                        )
                    )
                }
            }
        }

        val localCols = userRepo.collectionsFlow.value.associateBy { it.collectionId }
        p.collections.forEach { c ->
            val local = localCols[c.collectionId]
            when {
                local == null -> newCount++
                local.name == c.name && local.description == c.description && local.iconKey == c.iconKey && local.colorKey == c.colorKey -> existingCount++
                else -> {
                    existingCount++
                    val rule = if (c.updatedAt > local.updatedAt) "النسخة أحدث — سيتم تحديث بيانات المجموعة"
                    else "المحلية أحدث — سيتم الاحتفاظ ببيانات المجموعة المحلية"
                    conflicts.add(
                        ConflictItem(
                            entityType = "مجموعة شخصية",
                            entityLabel = local.name,
                            localSummary = "${local.name} (${local.hadithCount} حديثاً)",
                            backupSummary = c.name,
                            resolutionRule = rule
                        )
                    )
                }
            }
        }

        val localTagsById = userRepo.tagsFlow.value.associateBy { it.tagId }
        p.tags.forEach { t ->
            val local = localTagsById[t.tagId]
            when {
                local == null -> newCount++
                local.name == t.name && local.colorKey == t.colorKey && local.iconKey == t.iconKey -> existingCount++
                else -> {
                    existingCount++
                    val rule = if (t.updatedAt > local.updatedAt) "النسخة أحدث — سيتم تحديث الوسم"
                    else "المحلية أحدث — سيتم الاحتفاظ بالوسم المحلي"
                    conflicts.add(
                        ConflictItem(
                            entityType = "وسم",
                            entityLabel = local.name,
                            localSummary = local.name,
                            backupSummary = t.name,
                            resolutionRule = rule
                        )
                    )
                }
            }
        }

        val localFavIds = userRepo.favoritesFlow.value.map { it.id }.toSet()
        p.favorites.forEach { if (it.id in localFavIds) existingCount++ else newCount++ }

        val localMem = userRepo.memorizationFlow.value.associateBy { it.hadithUid }
        p.memorizationItems.forEach { m ->
            val local = localMem[m.hadithUid]
            when {
                local == null -> newCount++
                local.masteryLevel == m.masteryLevel && local.status == m.status -> existingCount++
                else -> {
                    existingCount++
                    val rule = if (m.updatedAt > local.updatedAt) "النسخة أحدث — سيتم تحديث مستوى الإتقان"
                    else "المحلية أحدث — سيتم الاحتفاظ بالتقدم المحلي"
                    conflicts.add(
                        ConflictItem(
                            entityType = "حفظ ومراجعة",
                            entityLabel = "حديث #${m.hadithUid.take(12)}",
                            localSummary = "${local.status.labelAr} (${local.masteryLevel}%)",
                            backupSummary = "${m.status.labelAr} (${m.masteryLevel}%)",
                            resolutionRule = rule
                        )
                    )
                }
            }
        }

        return Triple(conflicts, newCount, existingCount)
    }

    /**
     * Executes backup restoration inside a single ACID SQLite transaction.
     * On any error, the entire transaction rolls back and existing data stays untouched.
     */
    fun restoreBackup(
        envelope: BackupEnvelope,
        mode: BackupRestoreMode,
        fileName: String,
        knownValidHadithUids: Set<String>? = null
    ): ImportReport {
        val scope = BackupScope.fromKey(envelope.scope)
        val p = envelope.payload
        var added = 0
        var updated = 0
        var skipped = 0
        var keptLocalConflicts = 0
        var unlinkedOrphans = 0

        val result = synchronized(userRepo.dbLock) {
            val db = userRepo.dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val includeAll = scope == BackupScope.ALL

                if (mode == BackupRestoreMode.REPLACE) {
                    clearTablesForScope(db, scope)
                }

                // 1. Favorites
                if (includeAll || scope == BackupScope.FAVORITES) {
                    p.favorites.forEach { rec ->
                        if (knownValidHadithUids != null && rec.id !in knownValidHadithUids) unlinkedOrphans++
                        val existingAt = queryLong(db, "SELECT saved_at FROM favorites WHERE hadith_uid = ?", arrayOf(rec.id))
                        if (existingAt == null) {
                            insertFavorite(db, rec)
                            added++
                        } else if (rec.savedAt > existingAt) {
                            insertFavorite(db, rec)
                            updated++
                        } else {
                            skipped++
                        }
                    }
                }

                // 2. Bookmarks
                if (includeAll) {
                    p.bookmarks.forEach { rec ->
                        if (knownValidHadithUids != null && rec.id !in knownValidHadithUids) unlinkedOrphans++
                        val existingAt = queryLong(db, "SELECT created_at FROM bookmarks WHERE hadith_uid = ?", arrayOf(rec.id))
                        if (existingAt == null) {
                            insertBookmark(db, rec)
                            added++
                        } else if (rec.createdAt > existingAt) {
                            insertBookmark(db, rec)
                            updated++
                        } else {
                            skipped++
                        }
                    }
                }

                // 3. Notes (multi-note aware + legacy single-note compatible; newer updatedAt wins!)
                if (includeAll || scope == BackupScope.NOTES) {
                    val safeMultiNotes = p.hadithNotes.orEmpty()
                    val maxMultiUpdatedByUid = mutableMapOf<String, Long>()
                    val touchedNoteUids = mutableSetOf<String>()
                    safeMultiNotes.forEach { rec ->
                        if (rec.noteId.isBlank() || rec.hadithId.isBlank() || rec.note.isBlank()) {
                            skipped++
                            return@forEach
                        }
                        val prevMax = maxMultiUpdatedByUid[rec.hadithId] ?: Long.MIN_VALUE
                        if (rec.updatedAt > prevMax) {
                            maxMultiUpdatedByUid[rec.hadithId] = rec.updatedAt
                        }
                        if (knownValidHadithUids != null && rec.hadithId !in knownValidHadithUids) unlinkedOrphans++
                        val existingAt = queryLong(
                            db,
                            "SELECT updated_at FROM hadith_notes WHERE note_id = ?",
                            arrayOf(rec.noteId)
                        )
                        val existingText = if (existingAt != null) {
                            queryString(
                                db,
                                "SELECT note_text FROM hadith_notes WHERE note_id = ?",
                                arrayOf(rec.noteId)
                            )
                        } else null
                        when {
                            existingAt == null -> {
                                insertHadithNote(db, rec.noteId, rec.hadithId, rec.note, rec.createdAt, rec.updatedAt)
                                touchedNoteUids.add(rec.hadithId)
                                added++
                            }
                            existingText == rec.note -> skipped++
                            rec.updatedAt > existingAt -> {
                                insertHadithNote(db, rec.noteId, rec.hadithId, rec.note, rec.createdAt, rec.updatedAt)
                                touchedNoteUids.add(rec.hadithId)
                                updated++
                            }
                            else -> {
                                keptLocalConflicts++
                                skipped++
                            }
                        }
                    }
                    // Also restore legacy single-note records if not superseded by a newer/equal hadithNotes entry
                    p.notes.forEach { rec ->
                        val maxMultiAt = maxMultiUpdatedByUid[rec.hadithId]
                        if (rec.note.isBlank() || (maxMultiAt != null && maxMultiAt >= rec.updatedAt)) {
                            skipped++
                            return@forEach
                        }
                        if (knownValidHadithUids != null && rec.hadithId !in knownValidHadithUids) unlinkedOrphans++
                        val existing = queryNote(db, rec.hadithId)
                        when {
                            existing == null -> {
                                insertNote(db, rec.hadithId, rec.note, rec.updatedAt)
                                added++
                            }
                            existing.first == rec.note -> skipped++
                            rec.updatedAt > existing.second -> {
                                insertNote(db, rec.hadithId, rec.note, rec.updatedAt)
                                updated++
                            }
                            else -> {
                                keptLocalConflicts++
                                skipped++
                            }
                        }
                    }
                    // Keep legacy notes table synced with the latest restored hadith_notes entry per UID
                    touchedNoteUids.forEach { uid ->
                        db.rawQuery(
                            "SELECT note_text, updated_at FROM hadith_notes WHERE hadith_uid = ? ORDER BY updated_at DESC, created_at DESC LIMIT 1",
                            arrayOf(uid)
                        ).use { c ->
                            if (c.moveToFirst()) {
                                val text = c.getString(0)
                                val ts = c.getLong(1)
                                val existingLegacyAt = queryLong(
                                    db,
                                    "SELECT updated_at FROM notes WHERE hadith_uid = ?",
                                    arrayOf(uid)
                                )
                                if (existingLegacyAt == null || ts >= existingLegacyAt) {
                                    val cv = android.content.ContentValues().apply {
                                        put("hadith_uid", uid)
                                        put("note_text", text)
                                        put("updated_at", ts)
                                    }
                                    db.insertWithOnConflict("notes", null, cv, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
                                }
                            }
                        }
                    }
                }

                // 4. Tags & Tag Links (remap normalized duplicate names cleanly without losing links)
                if (includeAll || scope == BackupScope.TAGS) {
                    val tagIdRemap = mutableMapOf<String, String>()
                    p.tags.forEach { t ->
                        val norm = normalizeUserLabel(t.name)
                        val existingById = queryTagRow(db, "SELECT tag_id, updated_at, name, color_key, icon_key FROM tags WHERE tag_id = ?", arrayOf(t.tagId))
                        if (existingById != null) {
                            tagIdRemap[t.tagId] = t.tagId
                            val (oldUpdated, oldName, oldColor, oldIcon) = existingById
                            when {
                                oldName == t.name && oldColor == t.colorKey && oldIcon == t.iconKey -> skipped++
                                t.updatedAt > oldUpdated -> {
                                    val cv = ContentValues().apply {
                                        put("name", t.name)
                                        put("normalized_name", norm)
                                        put("color_key", t.colorKey)
                                        put("icon_key", t.iconKey)
                                        put("updated_at", t.updatedAt)
                                    }
                                    db.update("tags", cv, "tag_id = ?", arrayOf(t.tagId))
                                    updated++
                                }
                                else -> {
                                    keptLocalConflicts++
                                    skipped++
                                }
                            }
                        } else {
                            val existingByNormId = queryString(db, "SELECT tag_id FROM tags WHERE normalized_name = ?", arrayOf(norm))
                            if (existingByNormId != null) {
                                tagIdRemap[t.tagId] = existingByNormId
                                skipped++
                            } else {
                                tagIdRemap[t.tagId] = t.tagId
                                val cv = ContentValues().apply {
                                    put("tag_id", t.tagId)
                                    put("name", t.name)
                                    put("normalized_name", norm)
                                    put("color_key", t.colorKey)
                                    put("icon_key", t.iconKey)
                                    put("is_preset", if (t.isPreset) 1 else 0)
                                    put("created_at", t.createdAt)
                                    put("updated_at", t.updatedAt)
                                }
                                db.insertOrThrow("tags", null, cv)
                                added++
                            }
                        }
                    }
                    p.tagLinks.forEach { link ->
                        val resolvedTagId = tagIdRemap[link.tagId] ?: return@forEach
                        if (link.hadithUid.isBlank()) return@forEach
                        if (knownValidHadithUids != null && link.hadithUid !in knownValidHadithUids) unlinkedOrphans++
                        val cv = ContentValues().apply {
                            put("tag_id", resolvedTagId)
                            put("hadith_uid", link.hadithUid)
                            put("created_at", link.createdAt)
                        }
                        val id = db.insertWithOnConflict("hadith_tags", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        if (id != -1L) added++ else skipped++
                    }
                }

                // 5. Personal Collections & Links (union without duplicates, keep ordering!)
                if (includeAll || scope == BackupScope.COLLECTIONS) {
                    val knownCols = mutableSetOf<String>()
                    p.collections.forEach { col ->
                        val existing = queryCollectionRow(db, col.collectionId)
                        knownCols.add(col.collectionId)
                        when {
                            existing == null -> {
                                insertCollection(db, col)
                                added++
                            }
                            existing.first == col.name && existing.second == col.description &&
                                existing.third == col.iconKey && existing.fourth == col.colorKey &&
                                existing.fifth == col.isPinned && existing.sixth == col.sortOrder -> {
                                skipped++
                            }
                            col.updatedAt > existing.updatedAt -> {
                                insertCollection(db, col)
                                updated++
                            }
                            else -> {
                                keptLocalConflicts++
                                skipped++
                            }
                        }
                    }
                    p.collectionLinks.forEach { link ->
                        if (link.collectionId !in knownCols || link.hadithUid.isBlank()) return@forEach
                        if (knownValidHadithUids != null && link.hadithUid !in knownValidHadithUids) unlinkedOrphans++
                        val cv = ContentValues().apply {
                            put("collection_id", link.collectionId)
                            put("hadith_uid", link.hadithUid)
                            put("sort_order", link.sortOrder)
                            put("added_at", link.addedAt)
                        }
                        val rowId = db.insertWithOnConflict("collection_hadiths", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        if (rowId != -1L) added++ else skipped++
                    }
                }

                // 6. Read states (min firstReadAt, max lastReadAt, max readCount)
                if (includeAll) {
                    p.readStates.forEach { rs ->
                        if (knownValidHadithUids != null && rs.hadithUid !in knownValidHadithUids) unlinkedOrphans++
                        val local = queryReadState(db, rs.hadithUid)
                        if (local == null) {
                            insertReadState(db, rs)
                            added++
                        } else {
                            val merged = ReadStateRecord(
                                hadithUid = rs.hadithUid,
                                firstReadAt = minOf(local.firstReadAt, rs.firstReadAt),
                                lastReadAt = maxOf(local.lastReadAt, rs.lastReadAt),
                                readCount = maxOf(local.readCount, rs.readCount),
                                collectionId = local.collectionId ?: rs.collectionId,
                                bookKey = local.bookKey ?: rs.bookKey
                            )
                            if (merged != local) {
                                insertReadState(db, merged)
                                updated++
                            } else {
                                skipped++
                            }
                        }
                    }
                    p.readingHistory.forEach { h ->
                        val cv = ContentValues().apply {
                            put("hadith_uid", h.id)
                            put("collection_name", h.collectionName)
                            put("hadith_json", h.hadithJson)
                            put("viewed_at", h.savedAt)
                        }
                        val r = db.insertWithOnConflict("reading_history", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        if (r != -1L) added++ else skipped++
                    }
                    p.readingProgress.forEach { pr ->
                        val existingAt = queryLong(db, "SELECT updated_at FROM reading_progress WHERE collection_id = ?", arrayOf(pr.collectionId))
                        if (existingAt == null) {
                            insertProgress(db, pr)
                            added++
                        } else if (pr.updatedAt > existingAt) {
                            insertProgress(db, pr)
                            updated++
                        } else {
                            skipped++
                        }
                    }
                    p.lastReadingPosition?.let { pos ->
                        val existingAt = queryLong(db, "SELECT updated_at FROM last_reading_position WHERE id = 1", null)
                        if (existingAt == null || pos.updatedAt > existingAt) {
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
                            if (existingAt == null) added++ else updated++
                        }
                    }
                }

                // 7. Memorization & Review Logs
                if (includeAll || scope == BackupScope.MEMORIZATION) {
                    p.memorizationItems.forEach { m ->
                        if (knownValidHadithUids != null && m.hadithUid !in knownValidHadithUids) unlinkedOrphans++
                        val existingAt = queryLong(db, "SELECT updated_at FROM memorization_items WHERE hadith_uid = ?", arrayOf(m.hadithUid))
                        if (existingAt == null) {
                            insertMemorization(db, m)
                            added++
                        } else if (m.updatedAt > existingAt) {
                            insertMemorization(db, m)
                            updated++
                        } else {
                            keptLocalConflicts++
                            skipped++
                        }
                    }
                    p.reviewLogs.forEach { rl ->
                        val cv = ContentValues().apply {
                            put("log_id", rl.logId)
                            put("hadith_uid", rl.hadithUid)
                            put("result", rl.result.key)
                            put("mastery_after", rl.masteryAfter)
                            put("notes", rl.notes)
                            put("reviewed_at", rl.reviewedAt)
                        }
                        val row = db.insertWithOnConflict("review_logs", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        if (row != -1L) added++ else skipped++
                    }
                }

                // 8. Search History, Preferences, Reading Plan, Schedules
                if (includeAll) {
                    p.searchHistory.forEach { sh ->
                        val cv = ContentValues().apply {
                            put("query_norm", sh.queryNorm)
                            put("query_text", sh.queryText)
                            put("searched_at", sh.searchedAt)
                        }
                        val row = db.insertWithOnConflict("search_history", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        if (row != -1L) added++ else skipped++
                    }
                    p.preferences?.let { prefs ->
                        val cv = ContentValues().apply {
                            put("pref_key", MishkatUserDatabase.PREF_KEY_APP_PREFS_JSON)
                            put("pref_value", gson.toJson(prefs))
                        }
                        db.insertWithOnConflict("app_preferences", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                        updated++
                    }
                    p.readingPlanStats?.let { stats ->
                        val cv = ContentValues().apply {
                            put("pref_key", MishkatUserDatabase.PREF_KEY_READING_PLAN_JSON)
                            put("pref_value", gson.toJson(stats))
                        }
                        db.insertWithOnConflict("app_preferences", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                        updated++
                    }
                    p.schedules.forEach { sch ->
                        val cv = ContentValues().apply {
                            put("id", sch.id)
                            put("time_str", sch.timeStr)
                            put("hour", sch.hour)
                            put("minute", sch.minute)
                            put("mode", sch.mode)
                            put("target_value", sch.targetValue)
                            put("enabled", if (sch.enabled) 1 else 0)
                        }
                        val r = db.insertWithOnConflict("notification_schedules", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        if (r != -1L) added++ else skipped++
                    }
                }

                db.setTransactionSuccessful()
                ImportReport(
                    mode = mode,
                    scope = scope,
                    fileName = fileName,
                    addedCount = added,
                    updatedCount = updated,
                    skippedCount = skipped,
                    unlinkedOrphanCount = unlinkedOrphans,
                    conflictsKeptLocalCount = keptLocalConflicts,
                    success = true,
                    messageAr = "تمت الاستعادة بنجاح داخل معاملة آمنة."
                )
            } catch (e: Exception) {
                ImportReport(
                    mode = mode,
                    scope = scope,
                    fileName = fileName,
                    addedCount = 0,
                    updatedCount = 0,
                    skippedCount = 0,
                    unlinkedOrphanCount = 0,
                    conflictsKeptLocalCount = 0,
                    success = false,
                    messageAr = "فشلت الاستعادة وتم التراجع الكامل دون المساس بالبيانات: ${e.localizedMessage ?: "خطأ"}"
                )
            } finally {
                db.endTransaction()
            }
        }

        userRepo.refreshAll()
        userRepo.appendBackupLog(
            BackupOperationLog(
                logId = "blog_${UUID.randomUUID().toString().take(12)}",
                timestamp = System.currentTimeMillis(),
                operationType = if (mode == BackupRestoreMode.REPLACE) "restore" else "import",
                fileName = fileName,
                fileSizeBytes = serializeEnvelope(envelope).toByteArray(Charsets.UTF_8).size.toLong(),
                affectedCount = result.addedCount + result.updatedCount,
                status = if (result.success) "success" else "failed",
                errorDetails = if (result.success) "" else result.messageAr,
                detailsSummary = "${mode.labelAr} · إضافة ${result.addedCount} · تحديث ${result.updatedCount} · تجاهل ${result.skippedCount}"
            )
        )
        return result
    }

    private fun clearTablesForScope(db: SQLiteDatabase, scope: BackupScope) {
        when (scope) {
            BackupScope.ALL -> {
                db.delete("favorites", null, null)
                db.delete("bookmarks", null, null)
                db.delete("notes", null, null)
                db.delete("hadith_notes", null, null)
                db.delete("hadith_tags", null, null)
                db.delete("tags", null, null)
                db.delete("collection_hadiths", null, null)
                db.delete("personal_collections", null, null)
                db.delete("read_states", null, null)
                db.delete("reading_history", null, null)
                db.delete("reading_progress", null, null)
                db.delete("last_reading_position", null, null)
                db.delete("review_logs", null, null)
                db.delete("memorization_items", null, null)
                db.delete("search_history", null, null)
                db.delete("notification_schedules", null, null)
            }
            BackupScope.FAVORITES -> db.delete("favorites", null, null)
            BackupScope.NOTES -> {
                db.delete("notes", null, null)
                db.delete("hadith_notes", null, null)
            }
            BackupScope.TAGS -> {
                db.delete("hadith_tags", null, null)
                db.delete("tags", null, null)
            }
            BackupScope.COLLECTIONS -> {
                db.delete("collection_hadiths", null, null)
                db.delete("personal_collections", null, null)
            }
            BackupScope.MEMORIZATION -> {
                db.delete("review_logs", null, null)
                db.delete("memorization_items", null, null)
            }
        }
    }

    private fun BackupPayload.totalRecordCount(): Int =
        favorites.size + bookmarks.size + notes.size + tags.size + tagLinks.size +
            collections.size + collectionLinks.size + readStates.size + readingHistory.size +
            memorizationItems.size + reviewLogs.size + searchHistory.size +
            (if (preferences != null) 1 else 0)

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
