package com.example.mishkat.ui.screens.userdata

import com.example.mishkat.ui.icons.MishkatIcons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.backup.*
import com.example.mishkat.data.local.userdb.BackupRestoreMode
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun BackupPreviewAndRestoreDialog(
    validResult: BackupValidationResult.Valid,
    onExecuteRestore: (BackupRestoreMode) -> Unit,
    onDismiss: () -> Unit
) {
    val preview = validResult.preview
    val ext = LocalMishkatColors.current
    var selectedMode by remember { mutableStateOf(BackupRestoreMode.MERGE) }
    var confirmReplace by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(MishkatIcons.VerifiedUser, contentDescription = null, tint = ext.readStateText)
                Text("معاينة النسخة الاحتياطية", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .testTag("backup_preview_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Surface(
                        color = ext.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(preview.fileName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text("النطاق: ${preview.scope.labelAr} · مخطط v${preview.schemaVersion}", style = MaterialTheme.typography.labelSmall)
                            Text("التاريخ: ${formatArabicOrFallback(preview.createdAt)} · الحجم: ${com.example.mishkat.ui.components.formatFileSizeReadable(preview.fileSizeBytes)}", style = MaterialTheme.typography.labelSmall)
                            Text("حالة السلامة: سليمة وموثقة (SHA-256)", style = MaterialTheme.typography.labelSmall, color = ext.readStateText, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                item {
                    Text("محتويات النسخة:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PreviewCountRow("المفضلة", preview.favoritesCount)
                        PreviewCountRow("العلامات المرجعية", preview.bookmarksCount)
                        PreviewCountRow("الملاحظات الشخصية", preview.notesCount)
                        PreviewCountRow("الوسوم", preview.tagsCount)
                        PreviewCountRow("روابط الوسوم بالأحاديث", preview.tagLinksCount)
                        PreviewCountRow("المجموعات الشخصية", preview.collectionsCount)
                        PreviewCountRow("الأحاديث المرتبطة بالمجموعات", preview.collectionLinksCount)
                        PreviewCountRow("بيانات الحفظ والإتقان", preview.memorizationCount)
                        PreviewCountRow("سجلات المراجعة", preview.reviewLogsCount)
                        PreviewCountRow("حالات القراءة", preview.readStatesCount)
                        PreviewCountRow("سجل القراءة التاريخي", preview.readingHistoryCount)
                        PreviewCountRow("سجل البحث", preview.searchHistoryCount)
                        PreviewCountRow("الإعدادات", if (preview.hasPreferences) 1 else 0)
                    }
                }

                // Mode Selection
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("طريقة الاستعادة:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedMode == BackupRestoreMode.MERGE,
                            onClick = { selectedMode = BackupRestoreMode.MERGE },
                            label = { Text("دمج (Merge)") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("restore_mode_merge")
                        )
                        FilterChip(
                            selected = selectedMode == BackupRestoreMode.REPLACE,
                            onClick = { selectedMode = BackupRestoreMode.REPLACE },
                            label = { Text("استبدال (Replace)") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("restore_mode_replace")
                        )
                    }
                }

                // Conflict preview when Merge is selected
                if (selectedMode == BackupRestoreMode.MERGE) {
                    item {
                        Text(
                            text = "تحليل الدمج: جديد (${preview.newItemsEstimate}) · موجود (${preview.existingItemsEstimate}) · تعارضات (${preview.conflicts.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (preview.conflicts.isNotEmpty()) {
                        items(preview.conflicts.take(12)) { c ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("${c.entityType} · ${c.entityLabel}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    Text("المحلي: ${c.localSummary}", style = MaterialTheme.typography.labelSmall)
                                    Text("النسخة: ${c.backupSummary}", style = MaterialTheme.typography.labelSmall)
                                    Text("قاعدة الحل: ${c.resolutionRule}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "تنبيه: وضع الاستبدال سيحذف البيانات الحالية ضمن نطاق «${preview.scope.labelAr}» فقط ثم يستبدلها بالنسخة داخل معاملة آمنة.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = if (selectedMode == BackupRestoreMode.REPLACE) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors(),
                onClick = {
                    if (selectedMode == BackupRestoreMode.REPLACE) {
                        confirmReplace = true
                    } else {
                        onExecuteRestore(BackupRestoreMode.MERGE)
                    }
                },
                modifier = Modifier.testTag("backup_execute_restore_btn")
            ) {
                Text(if (selectedMode == BackupRestoreMode.REPLACE) "متابعة الاستبدال" else "تنفيذ الدمج")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )

    if (confirmReplace) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text("تأكيد الاستبدال النهائي", fontWeight = FontWeight.Bold) },
            text = { Text("هل أنت متأكد من استبدال البيانات الحالية ضمن نطاق «${preview.scope.labelAr}»؟ لا يؤثر ذلك على قاعدة الأحاديث الأصلية.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        confirmReplace = false
                        onExecuteRestore(BackupRestoreMode.REPLACE)
                    }
                ) { Text("نعم، استبدل الآن") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReplace = false }) { Text("تراجع") }
            }
        )
    }
}

@Composable
fun ImportReportDialog(
    report: ImportReport,
    onDismiss: () -> Unit
) {
    val ext = LocalMishkatColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (report.success) Icons.Rounded.CheckCircle else MishkatIcons.ErrorOutline,
                    contentDescription = null,
                    tint = if (report.success) ext.readStateText else MaterialTheme.colorScheme.error
                )
                Text(if (report.success) "تقرير الاستعادة الفعلي" else "فشل الاستعادة", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("import_report_dialog")) {
                Text(report.messageAr, style = MaterialTheme.typography.bodySmall)
                HorizontalDivider(color = ext.cardBorder)
                PreviewCountRow("العناصر المضافة", report.addedCount)
                PreviewCountRow("العناصر المحدّثة", report.updatedCount)
                PreviewCountRow("العناصر المتجاهلة / المكررة", report.skippedCount)
                PreviewCountRow("تعارضات احتُفظ فيها بالمحلي", report.conflictsKeptLocalCount)
                PreviewCountRow("معرفات غير مرتبطة حالياً (محفوظة بأمان)", report.unlinkedOrphanCount)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("حسناً") }
        }
    )
}

@Composable
private fun PreviewCountRow(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("$count", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

private fun formatArabicOrFallback(ts: Long): String =
    com.example.mishkat.ui.components.formatArabicDateTime(ts)
