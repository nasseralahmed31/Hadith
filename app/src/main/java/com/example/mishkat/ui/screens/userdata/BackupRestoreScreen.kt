package com.example.mishkat.ui.screens.userdata

import com.example.mishkat.ui.icons.MishkatIcons

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.mishkat.data.backup.*
import com.example.mishkat.data.local.userdb.*
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors
import java.io.File
import java.util.UUID

@Composable
fun BackupRestoreScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val ext = LocalMishkatColors.current
    val prefs = viewModel.prefsFlow.collectAsState().value
    val backupLogs = viewModel.backupLogsFlow.collectAsState().value
    val autoConfig = viewModel.autoBackupConfigFlow.collectAsState().value

    var selectedScope by remember { mutableStateOf(BackupScope.ALL) }
    var savedBackups by remember { mutableStateOf<List<BackupFileInfo>>(emptyList()) }
    var pendingValidation by remember { mutableStateOf<BackupValidationResult.Valid?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var importReport by remember { mutableStateOf<ImportReport?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    fun reloadSavedBackups() {
        savedBackups = viewModel.backupManager.listSavedBackups()
    }

    LaunchedEffect(Unit) { reloadSavedBackups() }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            isBusy = true
            val name = viewModel.backupManager.generateBackupFileName(selectedScope)
            val res = viewModel.backupManager.exportToUri(uri, name, selectedScope)
            isBusy = false
            res.onSuccess { bytes ->
                viewModel.showMessage("تم التصدير بنجاح (${formatFileSizeReadable(bytes)})")
            }.onFailure { err ->
                viewModel.showMessage("فشل التصدير: ${err.localizedMessage ?: "خطأ"}")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "backup.json"
            val readRes = viewModel.backupManager.readTextFromUri(uri)
            readRes.onSuccess { raw ->
                when (val v = viewModel.backupManager.validateAndPreview(raw, fileName)) {
                    is BackupValidationResult.Valid -> pendingValidation = v
                    is BackupValidationResult.Invalid -> {
                        validationError = v.reasonAr
                        viewModel.userDataRepo.appendBackupLog(
                            BackupOperationLog(
                                logId = "blog_${UUID.randomUUID().toString().take(12)}",
                                timestamp = System.currentTimeMillis(),
                                operationType = "import",
                                fileName = fileName,
                                fileSizeBytes = raw.toByteArray(Charsets.UTF_8).size.toLong(),
                                affectedCount = 0,
                                status = "rejected",
                                errorDetails = v.reasonAr
                            )
                        )
                    }
                }
            }.onFailure { err ->
                validationError = "تعذر قراءة الملف: ${err.localizedMessage ?: "خطأ"}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("backup_restore_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = { viewModel.navigateToTab("saved") },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "رجوع")
            }
            Column {
                Text("النسخ الاحتياطي والاستعادة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = "بياناتك فقط دون قاعدة الأحاديث · محلي بالكامل",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(color = ext.cardBorder)

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            // 1. Export Scope & Actions
            item(key = "backup_export_card", contentType = "export_card") {
                MishkatCard(reduceMotion = prefs.reduceMotion) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("إنشاء وتصدير نسخة احتياطية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BackupScope.entries.forEach { scope ->
                                FilterChip(
                                    selected = selectedScope == scope,
                                    onClick = { selectedScope = scope },
                                    label = { Text(scope.labelAr, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    isBusy = true
                                    val info = viewModel.backupManager.createInternalBackup(selectedScope, isAuto = false)
                                    reloadSavedBackups()
                                    isBusy = false
                                    viewModel.showMessage("حُفظت نسخة داخلية: ${formatFileSizeReadable(info.fileSizeBytes)}")
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("backup_create_internal_btn")
                            ) {
                                Text("حفظ نسخة محلية", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    exportLauncher.launch(viewModel.backupManager.generateBackupFileName(selectedScope))
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("backup_export_saf_btn")
                            ) {
                                Text("تصدير إلى ملف", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val f = viewModel.backupManager.createShareableExportFile(selectedScope)
                                    reloadSavedBackups()
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/json"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(share, "مشاركة النسخة الاحتياطية"))
                                }.onFailure {
                                    viewModel.showMessage("تعذر مشاركة ملف النسخة الاحتياطية")
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("مشاركة ملف النسخة (JSON)")
                        }
                    }
                }
            }

            // 2. Import & Restore
            item(key = "backup_import_card", contentType = "import_card") {
                MishkatCard(reduceMotion = prefs.reduceMotion) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("استيراد واستعادة من ملف", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "يُتحقق من صحة JSON والمخطط وبصمة SHA-256 وتُعرض معاينة كاملة والتعارضات قبل أي تعديل.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("backup_import_btn")
                        ) {
                            Icon(MishkatIcons.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("اختيار ملف نسخة احتياطية للاستيراد")
                        }
                    }
                }
            }

            // 3. Auto-Backup Preferences
            item(key = "backup_auto_card", contentType = "auto_backup_card") {
                MishkatCard(reduceMotion = prefs.reduceMotion) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("النسخ الاحتياطي التلقائي", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("يعمل محلياً في الخلفية عبر WorkManager", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = autoConfig.enabled,
                                onCheckedChange = { enabled ->
                                    val next = autoConfig.copy(enabled = enabled)
                                    viewModel.userDataRepo.saveAutoBackupConfig(next)
                                    AutoBackupScheduler.syncSchedule(context, next)
                                    viewModel.showMessage(if (enabled) "تم تفعيل النسخ التلقائي" else "تم إيقاف النسخ التلقائي")
                                }
                            )
                        }
                        if (autoConfig.enabled) {
                            Text("التكرار كل:", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1 to "يومياً", 7 to "أسبوعياً", 14 to "كل أسبوعين", 30 to "شهرياً").forEach { (days, label) ->
                                    FilterChip(
                                        selected = autoConfig.intervalDays == days,
                                        onClick = {
                                            val next = autoConfig.copy(intervalDays = days)
                                            viewModel.userDataRepo.saveAutoBackupConfig(next)
                                            AutoBackupScheduler.syncSchedule(context, next)
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            Text("الاحتفاظ بآخر: ${autoConfig.maxBackupsToKeep} نسخ تلقائية", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(3, 5, 10).forEach { maxKeep ->
                                    FilterChip(
                                        selected = autoConfig.maxBackupsToKeep == maxKeep,
                                        onClick = {
                                            val next = autoConfig.copy(maxBackupsToKeep = maxKeep)
                                            viewModel.userDataRepo.saveAutoBackupConfig(next)
                                            viewModel.backupManager.pruneAutoBackups(maxKeep)
                                            reloadSavedBackups()
                                        },
                                        label = { Text("$maxKeep نسخ") },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Saved Internal Backups List with Full Metadata
            item(key = "backup_saved_header", contentType = "section_header") {
                Text("النسخ المحفوظة محلياً (${savedBackups.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            if (savedBackups.isEmpty()) {
                item(key = "backup_saved_empty", contentType = "empty_notice") {
                    Surface(
                        color = ext.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "لا توجد نسخ داخلية محفوظة بعد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(savedBackups, key = { it.absolutePath }, contentType = { "saved_backup" }) { info ->
                    MishkatCard(reduceMotion = prefs.reduceMotion) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(info.fileName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Surface(
                                    color = if (info.integrityValid) ext.readStateBg else MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (info.integrityValid) "سليمة" else "تالفة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (info.integrityValid) ext.readStateText else MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${formatArabicDateTime(info.createdAt)} · ${formatFileSizeReadable(info.fileSizeBytes)} · مخطط v${info.schemaVersion}" + if (info.isAutoBackup) " · تلقائية" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "مفضلة: ${info.favoritesCount} · ملاحظات: ${info.notesCount} · وسوم: ${info.tagsCount} · مجموعات: ${info.collectionsCount} · قراءة: ${info.readStatesCount} · حفظ: ${info.memorizationCount}",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        val raw = runCatching { File(info.absolutePath).readText(Charsets.UTF_8) }.getOrDefault("")
                                        when (val v = viewModel.backupManager.validateAndPreview(raw, info.fileName, info.fileSizeBytes)) {
                                            is BackupValidationResult.Valid -> pendingValidation = v
                                            is BackupValidationResult.Invalid -> validationError = v.reasonAr
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("معاينة واستعادة") }
                                TextButton(
                                    onClick = {
                                        viewModel.backupManager.deleteSavedBackup(info)
                                        reloadSavedBackups()
                                        viewModel.showMessage("حُذفت النسخة")
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("حذف", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }

            // 5. Persistent Operations Log
            item(key = "backup_logs_header", contentType = "section_header") {
                Text("سجل عمليات النسخ والاستعادة (${backupLogs.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            if (backupLogs.isEmpty()) {
                item(key = "backup_logs_empty", contentType = "empty_notice") {
                    Text("لم تُسجّل عمليات بعد.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(backupLogs, key = { it.logId }, contentType = { "backup_log" }) { log ->
                    Surface(
                        color = ext.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.6.dp, ext.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(operationLabel(log.operationType), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    text = statusLabel(log.status),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (log.status == "success") ext.readStateText else MaterialTheme.colorScheme.error
                                )
                            }
                            Text("${log.fileName} · ${formatFileSizeReadable(log.fileSizeBytes)} · متأثر: ${log.affectedCount}", style = MaterialTheme.typography.labelSmall)
                            Text(formatArabicDateTime(log.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (log.detailsSummary.isNotBlank()) Text(log.detailsSummary, style = MaterialTheme.typography.labelSmall)
                            if (log.errorDetails.isNotBlank()) Text(log.errorDetails, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    pendingValidation?.let { valid ->
        BackupPreviewAndRestoreDialog(
            validResult = valid,
            onExecuteRestore = { mode ->
                pendingValidation = null
                val report = viewModel.backupManager.restoreBackup(valid.envelope, mode, valid.preview.fileName)
                importReport = report
                reloadSavedBackups()
            },
            onDismiss = { pendingValidation = null }
        )
    }

    validationError?.let { msg ->
        AlertDialog(
            onDismissRequest = { validationError = null },
            title = { Text("رُفض الملف", fontWeight = FontWeight.Bold) },
            text = { Text(msg) },
            confirmButton = { Button(onClick = { validationError = null }) { Text("حسناً") } }
        )
    }

    importReport?.let { rep ->
        ImportReportDialog(report = rep, onDismiss = { importReport = null })
    }
}

private fun operationLabel(type: String): String = when (type) {
    "create" -> "إنشاء نسخة داخلية"
    "export" -> "تصدير إلى ملف"
    "import" -> "استيراد / دمج"
    "restore" -> "استعادة / استبدال"
    "delete" -> "حذف نسخة"
    "auto_backup" -> "نسخ تلقائي"
    else -> type
}

private fun statusLabel(status: String): String = when (status) {
    "success" -> "ناجحة"
    "rejected" -> "مرفوضة"
    else -> "فاشلة"
}
