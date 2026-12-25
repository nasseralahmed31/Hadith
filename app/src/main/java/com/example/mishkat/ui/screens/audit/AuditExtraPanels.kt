package com.example.mishkat.ui.screens.audit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.audit.*
import com.example.mishkat.ui.components.MishkatCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun AuditIsnadsSection(
    summary: IsnadAuditSummary,
    unresolvedCount: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AuditTwoColumnGrid(
            listOf(
                { mod -> AuditStatTile("سجلات بها إسناد", fmtNum(summary.totalWithIsnad), modifier = mod) },
                { mod -> AuditStatTile("سجلات بدون إسناد", fmtNum(summary.totalWithoutIsnad), modifier = mod) },
                { mod -> AuditStatTile("متوسط طول السلسلة (الكل)", String.format(Locale.US, "%.2f راوياً", summary.avgChainLength), "غير الفارغة: ${String.format(Locale.US, "%.2f", summary.avgChainLengthNonEmpty)} · أقصى: ${summary.maxChainLength}", modifier = mod) },
                { mod -> AuditStatTile("متون متعددة الطرق", fmtNum(summary.parallelRouteMatnGroups), "أسانيد مختلفة لنفس المتن", modifier = mod) },
                { mod -> AuditStatTile("توزيع الطول (0 / 1 / 2 / 3+)", "${fmtNum(summary.threeOrMoreNarratorsCount)} (3+)", "0: ${fmtNum(summary.zeroStepsCount)} · 1: ${fmtNum(summary.oneNarratorCount)} · 2: ${fmtNum(summary.twoNarratorsCount)}", modifier = mod) },
                { mod -> AuditStatTile("أسانيد بها تحويل (ح)", fmtNum(summary.tahweelChainsCount), "إجمالي الطرق: ${fmtNum(summary.totalRoutesCount)}", modifier = mod) },
                { mod -> AuditStatTile("روابط شيخ ← تلميذ مستنتجة", fmtNum(summary.inferredTeacherStudentPairs), "استنتاج آلي غير موثق", severity = AuditSeverity.SCHOLARLY_REVIEW, modifier = mod) },
                { mod -> AuditStatTile("إشارات غير محسومة", fmtNum(unresolvedCount), severity = AuditSeverity.SCHOLARLY_REVIEW, modifier = mod) }
            )
        )
        MishkatCard(cornerRadius = 12.dp) {
            Text(
                text = summary.calculationNoteAr,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(10.dp)
            )
        }

        if (summary.verbCounts.isNotEmpty()) {
            MishkatCard(cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("توزيع صيغ الأداء المستخرجة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    summary.verbCounts.entries.take(8).forEach { (verb, count) ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(verb, style = MaterialTheme.typography.bodySmall)
                            Text(fmtNum(count), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        Text("عينات تحليل الأسانيد (الأصل بجانب التحليل المساعد)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        summary.sampleParsedChains.take(8).forEach { parsed ->
            MishkatCard(cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("UID: ${parsed.hadithUid}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text("الأصل: ${parsed.rawIsnad.take(180)}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "التحليل: " + parsed.steps.joinToString(" ← ") { "${it.transmissionVerb}: ${it.rawName}" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(parsed.noteAr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun AuditCloseBreakdownSection(summary: CloseAuditSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("تحليل وتصنيف حقل التخريج/الختام (close) دون تعديل الأصل", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        AuditTwoColumnGrid(
            listOf(
                { mod -> AuditStatTile("سجلات تحتوي close", fmtNum(summary.totalPopulated), "فارغ: ${fmtNum(summary.totalEmpty)}", modifier = mod) },
                { mod -> AuditStatTile("تخريج/مرجع فقط", fmtNum(summary.takhrijOnlyCount), "متعدد المصادر: ${fmtNum(summary.multiSourceTakhrijCount)}", modifier = mod) },
                { mod -> AuditStatTile("تتمة متن/رواية", fmtNum(summary.continuationCount), severity = AuditSeverity.MEDIUM, modifier = mod) },
                { mod -> AuditStatTile("محتوى مختلط (متداخل)", fmtNum(summary.mixedCount), "أكثر من إشارة: ${fmtNum(summary.overlapMultiSignalCount)}", severity = AuditSeverity.HIGH, modifier = mod) },
                { mod -> AuditStatTile("تعليق/فائدة", fmtNum(summary.commentCount), modifier = mod) },
                { mod -> AuditStatTile("إشارة بالإنجليزية", fmtNum(summary.englishRefCount), modifier = mod) },
                { mod -> AuditStatTile("غير مصنّف بعد", fmtNum(summary.unclassifiedCount), severity = AuditSeverity.SCHOLARLY_REVIEW, modifier = mod) }
            )
        )
        MishkatCard(cornerRadius = 12.dp) {
            Text(
                text = "مجموعة فرعية غير حصرية (متداخلة مع الفئات الأساسية): سجلات تحتوي مصدرين فأكثر = ${fmtNum(summary.multiSourceTakhrijCount)}. إشارات متداخلة: تخريج=${fmtNum(summary.overlapTakhrijCount)} · تتمة متن=${fmtNum(summary.overlapContinuationCount)} · تعليق=${fmtNum(summary.overlapCommentCount)} · مرجع إنجليزي=${fmtNum(summary.overlapEnglishRefCount)}. مجموع الفئات الـ6 الحصرية فقط = ${fmtNum(summary.primaryExclusiveSum)}.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(10.dp)
            )
        }
        summary.sampleEntries.take(12).forEach { entry ->
            MishkatCard(cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${entry.collectionId} · ${entry.hadithUid}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(entry.kind.labelAr, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                    }
                    Text(entry.rawClose.take(160), style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(entry.reasonAr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun AuditVocabularySection(
    totalEntries: Int,
    approvedEntries: Int,
    linkedHadiths: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("منظومة معاني المفردات الغريبة (enc)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        AuditTwoColumnGrid(
            listOf(
                { mod -> AuditStatTile("معاني المفردات المسجلة", fmtNum(totalEntries), modifier = mod) },
                { mod -> AuditStatTile("المفردات المعتمدة", fmtNum(approvedEntries), modifier = mod) },
                { mod -> AuditStatTile("أحاديث مرتبطة بمفردات", fmtNum(linkedHadiths), modifier = mod) },
                { mod -> AuditStatTile("الحالة", if (totalEntries == 0) "بانتظار الاستيراد" else "نشطة", severity = if (totalEntries == 0) AuditSeverity.SCHOLARLY_REVIEW else AuditSeverity.LOW, modifier = mod) }
            )
        )
        MishkatCard(cornerRadius = 14.dp) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("حالة الأمانة العلمية", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "تم بناء قاعدة بيانات مستقلة (mishkat_vocabulary_store.db) تدعم ربط أكثر من كلمة غريبة بكل حديث، مع تحديد موضعها ومعناها السياقي ومصدرها الموثوق ودورة المراجعة والتراجع. لم تُولّد تعريفات تلقائية عبر نموذج لغوي منعاً للمعلومات غير الموثقة؛ يمكن استيراد ملفات JSON موثقة لاحقاً عبر VocabularyStore.importFromJson().",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun AuditConflictingGradesList(groups: List<ConflictingGradeGroup>) {
    if (groups.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("مراجعة علمية: المتون المتطابقة ذات الأحكام المختلفة (${groups.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        groups.take(26).forEach { g ->
            MishkatCard(cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(g.matnPreview, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("الأحكام الواردة: ${g.distinctGrades.joinToString(" | ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                    g.records.take(4).forEach { r ->
                        Text("• ${r.collectionName} (${r.hadithNumber}) — الحكم: ${r.grade.ifBlank { "غير مسجل" }}", style = MaterialTheme.typography.labelSmall)
                    }
                    Text(g.reviewNoteAr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun AuditHistorySection(
    snapshots: List<AuditReportSnapshot>,
    diff: AuditDiffSummary?
) {
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("تاريخ جودة قاعدة البيانات ومراقبة التحديثات (${snapshots.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        if (diff != null) {
            MishkatCard(cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("الاتجاه مقارنة بالفحص السابق: ${diff.qualityTrendAr}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "فرق السجلات: ${diff.totalRecordsDelta} · فرق الملاحظات: ${diff.issuesDelta} · تغير بصمة البيانات: ${if (diff.datasetChanged) "نعم" else "لا"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        snapshots.forEach { s ->
            MishkatCard(cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(fmt.format(Date(s.generatedAtMs)), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("${fmtNum(s.inventory.totalRecords)} سجلاً", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        text = "ملاحظات: ${fmtNum(s.issues.size)} · حرجة: ${s.severityCounts[AuditSeverity.CRITICAL] ?: 0} · تكرارات: ${s.duplicateClusters.size} · المدة: ${s.scanDurationMs}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (s.datasetFingerprint.isNotBlank()) {
                        Text("بصمة البيانات: ${s.datasetFingerprint}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
        }
    }
}
