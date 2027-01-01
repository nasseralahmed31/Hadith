package com.example.mishkat.ui.screens.audit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.audit.*
import com.example.mishkat.ui.components.MishkatCard
import com.example.mishkat.ui.theme.LocalMishkatColors
import java.util.Locale

internal fun fmtNum(v: Int): String = String.format(Locale.US, "%,d", v)

@Composable
internal fun AuditSeverityBadge(severity: AuditSeverity) {
    val color = when (severity) {
        AuditSeverity.CRITICAL -> MaterialTheme.colorScheme.error
        AuditSeverity.HIGH -> MaterialTheme.colorScheme.tertiary
        AuditSeverity.MEDIUM -> MaterialTheme.colorScheme.primary
        AuditSeverity.LOW -> MaterialTheme.colorScheme.secondary
        AuditSeverity.SCHOLARLY_REVIEW -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = severity.labelAr,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
internal fun AuditStatTile(
    label: String,
    value: String,
    subtitle: String? = null,
    severity: AuditSeverity? = null,
    testTag: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    MishkatCard(
        modifier = modifier
            .heightIn(min = 64.dp)
            .let { if (testTag != null) it.testTag(testTag) else it },
        onClick = onClick,
        cornerRadius = 14.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (severity != null) {
                    Spacer(Modifier.width(4.dp))
                    AuditSeverityBadge(severity)
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
internal fun AuditTwoColumnGrid(
    items: List<@Composable (Modifier) -> Unit>
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { cell ->
                    cell(Modifier.weight(1f))
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun AuditSummarySection(
    snap: AuditReportSnapshot,
    diff: AuditDiffSummary?,
    onOpenDrilldown: (String, List<String>) -> Unit,
    onJumpSection: (AuditSection) -> Unit
) {
    val inv = snap.inventory
    val extColors = LocalMishkatColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (diff != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, extColors.cardBorder),
                modifier = Modifier.fillMaxWidth().testTag("audit_diff_banner")
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "مقارنة مع آخر تقرير محفوظ",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "فرق السجلات: ${diff.totalRecordsDelta} · فرق الملاحظات: ${diff.issuesDelta} · الحرجة: ${diff.criticalDelta} · الرواة الموحدون: ${diff.uniqueNarratorsDelta}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Text(
            text = "ملخص الخطورة (${fmtNum(snap.issues.size)} ملاحظة مسجلة)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        AuditTwoColumnGrid(
            AuditSeverity.entries.map { sev ->
                { mod ->
                    AuditStatTile(
                        label = sev.labelAr,
                        value = fmtNum(snap.severityCounts[sev] ?: 0),
                        severity = sev,
                        modifier = mod,
                        onClick = {
                            val uids = snap.issues
                                .filter { it.severity == sev && !it.hadithUid.isNullOrBlank() }
                                .mapNotNull { it.hadithUid }
                                .distinct()
                            onOpenDrilldown("ملاحظات بدرجة: ${sev.labelAr}", uids)
                        }
                    )
                }
            }
        )

        Text(
            text = "مؤشرات الجرد الرئيسية",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        AuditTwoColumnGrid(
            listOf(
                { mod ->
                    AuditStatTile(
                        label = "إجمالي السجلات",
                        value = fmtNum(inv.totalRecords),
                        subtitle = "${inv.distinctCollections} مصنفاً · ${fmtNum(inv.totalPages)} صفحة",
                        testTag = "audit_stat_total_records",
                        modifier = mod,
                        onClick = { onJumpSection(AuditSection.HADITHS) }
                    )
                },
                { mod ->
                    AuditStatTile(
                        label = "النصوص الفريدة حرفياً",
                        value = fmtNum(inv.uniqueExactTexts),
                        subtitle = "المطبّعة: ${fmtNum(inv.uniqueNormalizedTexts)}",
                        modifier = mod,
                        onClick = { onJumpSection(AuditSection.DUPLICATES) }
                    )
                },
                { mod ->
                    AuditStatTile(
                        label = "هويات الرواة الموحّدة",
                        value = fmtNum(snap.narrators.uniqueCanonicalNarrators),
                        subtitle = "الصيغ النصية: ${fmtNum(snap.narrators.totalRawNameStrings)}",
                        modifier = mod,
                        onClick = { onJumpSection(AuditSection.NARRATORS) }
                    )
                },
                { mod ->
                    AuditStatTile(
                        label = "مجموعات التكرار",
                        value = fmtNum(snap.duplicateClusters.size),
                        subtitle = "الأبواب: ${fmtNum(inv.totalChapters)}",
                        modifier = mod,
                        onClick = { onJumpSection(AuditSection.DUPLICATES) }
                    )
                },
                { mod ->
                    AuditStatTile(
                        label = "بها حكم حديثي",
                        value = fmtNum(inv.withGradeCount),
                        subtitle = "بدون حكم: ${fmtNum(inv.withoutGradeCount)}",
                        modifier = mod,
                        onClick = { onJumpSection(AuditSection.GRADES) }
                    )
                },
                { mod ->
                    AuditStatTile(
                        label = "بها تخريج / ختام",
                        value = fmtNum(inv.withTakhrijCount),
                        subtitle = "بدون تخريج: ${fmtNum(inv.withoutTakhrijCount)}",
                        modifier = mod,
                        onClick = { onJumpSection(AuditSection.TAKHRIIJ) }
                    )
                }
            )
        )
    }
}

@Composable
internal fun AuditHadithsSection(
    inv: HadithInventoryStats,
    drilldownUids: Map<String, List<String>>,
    onOpenDrilldown: (String, List<String>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "تفريق دقيق بين السجلات والنصوص والمتون",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        AuditTwoColumnGrid(
            listOf(
                { mod -> AuditStatTile("إجمالي السجلات", fmtNum(inv.totalRecords), "UID فريدة: ${fmtNum(inv.distinctUids)}", modifier = mod) },
                { mod -> AuditStatTile("معرفات خارجية فريدة", fmtNum(inv.distinctExternalIds), "خلاف السجلات: ${inv.totalRecords - inv.distinctExternalIds}", modifier = mod) },
                { mod -> AuditStatTile("نصوص فريدة حرفياً", fmtNum(inv.uniqueExactTexts), modifier = mod) },
                { mod -> AuditStatTile("نصوص فريدة بعد التطبيع", fmtNum(inv.uniqueNormalizedTexts), modifier = mod) },
                { mod -> AuditStatTile("متون فريدة بعد التطبيع", fmtNum(inv.uniqueNormalizedMatns), "بعد فصل الإسناد", modifier = mod) },
                { mod ->
                    AuditStatTile(
                        "سجلات بلا متن منفصل",
                        fmtNum(inv.missingMatnCount),
                        "انقر للاستعراض",
                        severity = AuditSeverity.MEDIUM,
                        modifier = mod,
                        onClick = { onOpenDrilldown("سجلات بلا متن منفصل", drilldownUids["missing_matn"].orEmpty()) }
                    )
                },
                { mod -> AuditStatTile("بها إسناد", fmtNum(inv.withIsnadCount), "بدون إسناد: ${fmtNum(inv.withoutIsnadCount)}", modifier = mod) },
                { mod -> AuditStatTile("بها معاني مفردات (enc)", fmtNum(inv.withWordMeaningsCount), "غير مرفق: ${fmtNum(inv.withoutWordMeaningsCount)}", modifier = mod) },
                { mod ->
                    AuditStatTile(
                        "نصوص فارغة أو تالفة",
                        fmtNum(inv.emptyOrInvalidTextCount),
                        severity = if (inv.emptyOrInvalidTextCount > 0) AuditSeverity.CRITICAL else AuditSeverity.LOW,
                        modifier = mod,
                        onClick = { onOpenDrilldown("نصوص فارغة أو تالفة", drilldownUids["txt_empty"].orEmpty()) }
                    )
                },
                { mod ->
                    AuditStatTile(
                        "عناوين أبواب فقط",
                        fmtNum(inv.chapterHeadingOnlyCount),
                        severity = AuditSeverity.HIGH,
                        modifier = mod,
                        onClick = { onOpenDrilldown("عناوين أبواب فقط", drilldownUids["txt_chapter_overlap"].orEmpty()) }
                    )
                }
            )
        )
    }
}

@Composable
internal fun AuditNarratorsSection(
    stats: NarratorAuditStats,
    searchQuery: String,
    onDecision: (NarratorIdentityCandidate, String) -> Unit
) {
    val filteredCandidates = remember(stats.candidates, searchQuery) {
        if (searchQuery.isBlank()) stats.candidates
        else stats.candidates.filter {
            it.nameA.contains(searchQuery, ignoreCase = true) ||
                it.nameB.contains(searchQuery, ignoreCase = true) ||
                it.reasonAr.contains(searchQuery, ignoreCase = true)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "إحصاء الرواة (مع الفصل الصارم بين الهويات والظهور)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        AuditTwoColumnGrid(
            listOf(
                { mod -> AuditStatTile("هويات موحّدة (nar + الإسناد)", fmtNum(stats.uniqueCanonicalNarrators), "تقدير آلي آمن", modifier = mod) },
                { mod -> AuditStatTile("صيغ حقل nar الخام", fmtNum(stats.totalRawNameStrings), "مجموعات اختلاف: ${stats.duplicateRawNameVariantGroups}", modifier = mod) },
                { mod -> AuditStatTile("إجمالي الظهور في الأسانيد", fmtNum(stats.totalIsnadMentions), "مجموع التكرارات", modifier = mod) },
                { mod -> AuditStatTile("سجلات أحاديث مرتبطة براوٍ", fmtNum(stats.totalLinkedHadithRecords), "غير محددة: ${fmtNum(stats.unidentifiableMentionsCount)}", modifier = mod) },
                { mod -> AuditStatTile("صحابة (تقدير أولي)", fmtNum(stats.companionCount), "تابعون: ${fmtNum(stats.tabiiCount)}", modifier = mod) },
                { mod -> AuditStatTile("رواة بتراجم محلية", fmtNum(stats.withTranslationCount), "بدون ترجمة: ${fmtNum(stats.withoutTranslationCount)}", modifier = mod) }
            )
        )

        Text(
            text = "مرشحو توحيد الهوية (${filteredCandidates.size}) — لا يتم الدمج التلقائي أبداً",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        filteredCandidates.take(40).forEach { cand ->
            MishkatCard(cornerRadius = 14.dp) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AuditSeverityBadge(cand.classification.severity)
                        Text(
                            text = "${cand.classification.labelAr} (${cand.similarityPercent}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "«${cand.nameA}» (${cand.countA}) ↔ «${cand.nameB}» (${cand.countB})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = cand.reasonAr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "الدليل: ${cand.sourceEvidence} · الحالة: ${cand.status}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onDecision(cand, "approved") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("مراجعة معتمدة", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { onDecision(cand, "rejected") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("راويان مختلفان", style = MaterialTheme.typography.labelSmall) }
                        TextButton(
                            onClick = { onDecision(cand, "deferred") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("تأجيل", style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AuditBooksSection(
    books: List<BookAuditStat>,
    chapters: List<ChapterAuditStat>,
    searchQuery: String
) {
    val filteredBooks = remember(books, searchQuery) {
        if (searchQuery.isBlank()) books
        else books.filter {
            it.collectionName.contains(searchQuery, ignoreCase = true) ||
                it.collectionId.contains(searchQuery, ignoreCase = true)
        }
    }
    val filteredChapters = remember(chapters, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else chapters.filter {
            it.bookName.contains(searchQuery, ignoreCase = true) ||
                it.bookKey.contains(searchQuery, ignoreCase = true) ||
                it.collectionName.contains(searchQuery, ignoreCase = true)
        }.take(25)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "مطابقة المصنفات (${filteredBooks.size}) · الأبواب (${fmtNum(chapters.size)})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        if (filteredChapters.isNotEmpty()) {
            Text(
                text = "الأبواب المطابقة للبحث (${filteredChapters.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            filteredChapters.forEach { ch ->
                MishkatCard(cornerRadius = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ch.bookName.ifBlank { ch.bookKey }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(ch.collectionName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${fmtNum(ch.hadithCount)} حديث", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        filteredBooks.forEach { b ->
            val mismatch = b.manifestCount != b.indexCount || b.indexCount != b.pageFilesSum || b.indexCount != b.catalogCount
            MishkatCard(cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${b.collectionName} (${b.collectionId})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        AuditSeverityBadge(if (mismatch || b.missingPageFilesCount > 0) AuditSeverity.CRITICAL else AuditSeverity.LOW)
                    }
                    Text(
                        text = "Manifest: ${fmtNum(b.manifestCount)} | Index: ${fmtNum(b.indexCount)} | Pages: ${fmtNum(b.pageFilesSum)} | Catalog: ${fmtNum(b.catalogCount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "الأبواب: ${b.chapterCount} · الرواة الفريدون: ${fmtNum(b.uniqueNarratorsCount)} · بها حكم: ${fmtNum(b.withGradeCount)} · بها تخريج: ${fmtNum(b.withTakhrijCount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
internal fun AuditGradesSection(grades: GradeAuditStats) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AuditTwoColumnGrid(
            listOf(
                { mod -> AuditStatTile("بها حكم حديثي", fmtNum(grades.totalWithGrade), modifier = mod) },
                { mod -> AuditStatTile("بدون حكم", fmtNum(grades.totalWithoutGrade), modifier = mod) },
                { mod -> AuditStatTile("بدون نسبة لحاكم/عالم", fmtNum(grades.missingScholarCount), severity = AuditSeverity.SCHOLARLY_REVIEW, modifier = mod) },
                { mod -> AuditStatTile("أحكام مختلفة لنفس المتن", fmtNum(grades.conflictingMatnRulingsCount), severity = AuditSeverity.SCHOLARLY_REVIEW, modifier = mod) }
            )
        )
        grades.entries.forEach { e ->
            MishkatCard(cornerRadius = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(e.gradeText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "المصدر: ${e.sourceField} · النطاق: ${e.scope} · ${e.directOrQuoted}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(fmtNum(e.count), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
internal fun AuditSourcesSection(src: SourceAuditStats, drilldownUids: Map<String, List<String>>, onOpenDrilldown: (String, List<String>) -> Unit) {
    AuditTwoColumnGrid(
        listOf(
            { mod -> AuditStatTile("مصادر مميزة", fmtNum(src.totalDistinctSources), modifier = mod) },
            { mod -> AuditStatTile("مصادر غير معروفة", fmtNum(src.unknownSourcesCount), severity = if (src.unknownSourcesCount > 0) AuditSeverity.CRITICAL else AuditSeverity.LOW, modifier = mod) },
            { mod -> AuditStatTile("مجموعات تكرار externalId", fmtNum(src.duplicateExternalIdGroups), "الزائد: ${src.duplicateExternalIdExcess}", severity = AuditSeverity.HIGH, modifier = mod) },
            { mod -> AuditStatTile("ملفات صفحات مفقودة", fmtNum(src.missingPageFilesCount), severity = if (src.missingPageFilesCount > 0) AuditSeverity.CRITICAL else AuditSeverity.LOW, modifier = mod) },
            { mod -> AuditStatTile("فرق Manifest ↔ Catalog", fmtNum(src.manifestVsCatalogDelta), modifier = mod) },
            { mod -> AuditStatTile("فرق Index ↔ Pages", fmtNum(src.indexVsPageFilesDelta), modifier = mod) },
            { mod -> AuditStatTile("تخريج فارغ", fmtNum(src.emptySourcesCount), modifier = mod) },
            { mod ->
                AuditStatTile(
                    "بقايا نص في حقل الختام",
                    fmtNum(src.misplacedCloseContinuationCount),
                    severity = AuditSeverity.MEDIUM,
                    modifier = mod,
                    onClick = { onOpenDrilldown("بقايا نص داخل close", drilldownUids["close_continuation"].orEmpty()) }
                )
            }
        )
    )
}

@Composable
internal fun AuditTextIntegritySection(
    txt: TextIntegritySummary,
    drilldownUids: Map<String, List<String>>,
    onOpenDrilldown: (String, List<String>) -> Unit
) {
    val rows = listOf(
        Triple("نصوص فارغة", txt.emptyTextCount, "txt_empty"),
        Triple("مسافات فقط", txt.whitespaceOnlyCount, "txt_whitespace"),
        Triple("نصوص قصيرة/مبتورة", txt.truncatedOrShortCount, "txt_short"),
        Triple("أحرف مشوّهة / U+FFFD / HTML", txt.garbledArabicCount, "txt_garbled"),
        Triple("محارف تحكم/اتجاه Unicode", txt.unicodeEncodingIssuesCount, "txt_unicode"),
        Triple("اشتباه خطأ OCR", txt.ocrSuspectedCount, "txt_ocr"),
        Triple("شذوذ تشكيل", txt.tashkeelAnomalyCount, "txt_tashkeel"),
        Triple("علامات ترقيم غير متزنة", txt.abnormalPunctuationCount, "txt_punctuation"),
        Triple("كلمات مكررة متتالية 3x", txt.repeatedWordsCount, "txt_repeated_words"),
        Triple("بداية مبتورة", txt.truncatedStartCount, "txt_trunc_start"),
        Triple("نهاية مبتورة", txt.truncatedEndCount, "txt_trunc_end"),
        Triple("تداخل تخريج مع المتن", txt.takhrijOverlapCount, "txt_takhrij_overlap"),
        Triple("تداخل هوامش/محققين", txt.footnoteOrEditorOverlapCount, "txt_footnote_overlap"),
        Triple("تداخل عنوان الباب/الكتاب", txt.chapterTitleOverlapCount, "txt_chapter_overlap"),
        Triple("عدم تطابق مع المصدر", txt.sourceMismatchCount, "txt_source_mismatch")
    )
    AuditTwoColumnGrid(
        rows.map { (label, count, key) ->
            { mod ->
                AuditStatTile(
                    label = label,
                    value = fmtNum(count),
                    severity = if (count == 0) AuditSeverity.LOW else AuditSeverity.MEDIUM,
                    modifier = mod,
                    onClick = if (count > 0) {
                        { onOpenDrilldown(label, drilldownUids[key].orEmpty()) }
                    } else null
                )
            }
        }
    )
}

@Composable
internal fun AuditDuplicatesSection(
    clusters: List<DuplicateCluster>,
    searchQuery: String
) {
    val filtered = remember(clusters, searchQuery) {
        if (searchQuery.isBlank()) clusters
        else clusters.filter { c ->
            c.records.any {
                it.collectionName.contains(searchQuery, ignoreCase = true) ||
                    it.text.contains(searchQuery, ignoreCase = true) ||
                    it.uid.contains(searchQuery, ignoreCase = true)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "مجموعات التكرار والروايات المتوازية (${fmtNum(filtered.size)})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        filtered.take(35).forEach { cluster ->
            MishkatCard(cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "${cluster.level.labelAr} (${cluster.records.size} سجلات)",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = "${cluster.similarityPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    cluster.records.take(3).forEach { rec ->
                        Text(
                            text = "• ${rec.collectionName} (${rec.hadithNumber}) [${rec.uid}]: ${rec.text.take(90)}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (cluster.diffTokensA.isNotEmpty() || cluster.diffTokensB.isNotEmpty()) {
                        Text(
                            text = "فروق لفظية: ${cluster.diffTokensA.take(4).joinToString(" ")}  ↔  ${cluster.diffTokensB.take(4).joinToString(" ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AuditRelationshipsSection(
    rel: RelationshipAuditStats,
    userDbIntegrityOk: Boolean = true,
    userDbDuplicateLinksCount: Int = 0
) {
    AuditTwoColumnGrid(
        listOf(
            { mod -> AuditStatTile("الموضوعات", fmtNum(rel.totalTopics), "مكررة: ${rel.duplicateTopicIds}", modifier = mod) },
            { mod -> AuditStatTile("روابط الموضوعات", fmtNum(rel.totalTopicLinks), "مكسورة: ${rel.brokenTopicLinks}", severity = if (rel.brokenTopicLinks > 0) AuditSeverity.CRITICAL else AuditSeverity.LOW, modifier = mod) },
            { mod -> AuditStatTile("سلامة قاعدة المستخدم", if (userDbIntegrityOk) "سليمة (OK)" else "تحتاج فحص", "روابط مكررة: $userDbDuplicateLinksCount", severity = if (userDbIntegrityOk && userDbDuplicateLinksCount == 0) AuditSeverity.LOW else AuditSeverity.HIGH, modifier = mod) },
            { mod -> AuditStatTile("مفضلة المستخدم", fmtNum(rel.totalUserFavorites), "يتيمة: ${rel.brokenUserFavorites}", modifier = mod) },
            { mod -> AuditStatTile("علامات مرجعية", fmtNum(rel.totalUserBookmarks), "يتيمة: ${rel.brokenUserBookmarks}", modifier = mod) },
            { mod -> AuditStatTile("ملاحظات شخصية", fmtNum(rel.totalUserNotes), "يتيمة: ${rel.brokenUserNotes}", modifier = mod) },
            { mod -> AuditStatTile("مجموعات شخصية", fmtNum(rel.totalPersonalCollections), "روابط: ${rel.totalCollectionLinks} (يتيمة: ${rel.brokenCollectionLinks})", modifier = mod) },
            { mod -> AuditStatTile("الوسوم", fmtNum(rel.totalTags), "روابط: ${rel.totalTagLinks} (مكررة: ${rel.duplicateTagNorms})", modifier = mod) },
            { mod -> AuditStatTile("عناصر الحفظ", fmtNum(rel.totalMemorizationItems), "سجلات مراجعة: ${rel.totalReviewLogs}", modifier = mod) }
        )
    )
}

@Composable
internal fun AuditSimilarityQualitySection(sim: RelatedQualityStats) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AuditTwoColumnGrid(
            listOf(
                { mod -> AuditStatTile("عينة الفحص", fmtNum(sim.sampledCount), modifier = mod) },
                { mod -> AuditStatTile("اقتراح الحديث نفسه", fmtNum(sim.selfReferencesCount), severity = if (sim.selfReferencesCount > 0) AuditSeverity.CRITICAL else AuditSeverity.LOW, modifier = mod) },
                { mod -> AuditStatTile("توصيات مكررة", fmtNum(sim.duplicateRecommendationsCount), severity = if (sim.duplicateRecommendationsCount > 0) AuditSeverity.HIGH else AuditSeverity.LOW, modifier = mod) },
                { mod -> AuditStatTile("روابط معطوبة", fmtNum(sim.brokenNavigationLinksCount), modifier = mod) },
                { mod -> AuditStatTile("متوسط النتائج/حديث", String.format(Locale.US, "%.1f", sim.avgResultsPerHadith), modifier = mod) },
                { mod -> AuditStatTile("متوسط زمن التوليد", String.format(Locale.US, "%.1f ms", sim.avgLatencyMs), modifier = mod) }
            )
        )
        MishkatCard(cornerRadius = 14.dp) {
            Text(
                text = sim.evaluationNoteAr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
internal fun AuditRepairsSection(
    proposals: List<SafeRepairProposal>,
    historyLog: List<AuditHistoryEntry>,
    onUpdateProposal: (String, String) -> Unit
) {
    var comparingProposal by remember { mutableStateOf<SafeRepairProposal?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "اقتراحات الإصلاح الآمن (${proposals.size}) — لا يُعدّل أي أصل تلقائياً",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        proposals.take(30).forEach { p ->
            val statusAr = when (p.status) {
                "new" -> "جديد"
                "in_review" -> "قيد المراجعة"
                "pending" -> "قيد المراجعة"
                "approved" -> "معتمد"
                "rejected" -> "مرفوض"
                "reverted" -> "تم التراجع عنه"
                else -> p.status
            }
            MishkatCard(cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AuditSeverityBadge(p.severity)
                        Text(
                            text = "${p.targetType} · $statusAr",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (p.hasConflict) {
                        Text(
                            text = "تحذير: يوجد اقتراح آخر يتعارض مع هذا الحقل لنفس السجل.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "المعرف: ${p.targetUid} · الحقل: ${p.fieldName}" + (p.originalHash.takeIf { it.isNotBlank() }?.let { " · Hash: $it" } ?: ""),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text("الأصلي: ${p.currentValue.take(120)}", style = MaterialTheme.typography.bodySmall)
                    Text("المقترح: ${p.proposedValue.take(120)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Text("السبب: ${p.reasonAr} (${p.sourceBasis})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = { comparingProposal = p },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("مقارنة كاملة", style = MaterialTheme.typography.labelSmall) }
                        if (p.status in setOf("new", "in_review", "pending")) {
                            OutlinedButton(
                                onClick = { onUpdateProposal(p.proposalId, "approved") },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("اعتماد مع نسخة", style = MaterialTheme.typography.labelSmall) }
                            OutlinedButton(
                                onClick = { onUpdateProposal(p.proposalId, "rejected") },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("رفض", style = MaterialTheme.typography.labelSmall) }
                        } else if (p.status == "approved") {
                            TextButton(
                                onClick = { onUpdateProposal(p.proposalId, "reverted") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("تراجع (Undo)", style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }
        }

        if (historyLog.isNotEmpty()) {
            Text(
                text = "سجل التعديلات والمراجعات (${historyLog.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            historyLog.take(15).forEach { entry ->
                MishkatCard(cornerRadius = 12.dp) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${entry.action} — ${entry.targetId}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text("السابق: ${entry.previousValue} → الجديد: ${entry.newValue}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    comparingProposal?.let { p ->
        AlertDialog(
            onDismissRequest = { comparingProposal = null },
            title = { Text("مراجعة ومقارنة النص (دون تعديل الأصل)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("المعرف: ${p.targetUid} · الحقل: ${p.fieldName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("النص الأصلي (محفوظ للقراءة فقط):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text(p.currentValue, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("النص المقترح للمراجعة البشرية:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text(p.proposedValue, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("ملاحظة: لا يُستبدل النص الأصلي تلقائياً؛ أي اعتماد يسجل قراراً مع نسخة احتياطية في سجل المراجعات فقط.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = { comparingProposal = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("إغلاق")
                }
            }
        )
    }
}

@Composable
internal fun AuditDrilldownDialog(
    title: String,
    uids: List<String>,
    onDismiss: () -> Unit,
    onOpenHadith: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$title (${fmtNum(uids.size)})", style = MaterialTheme.typography.titleMedium) },
        text = {
            if (uids.isEmpty()) {
                Text("لا توجد معرفات مسجلة في هذه الفئة.", style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(uids.take(100), key = { it }, contentType = { "audit_uid" }) { uid ->
                        Surface(
                            onClick = { onOpenHadith(uid) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(uid, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("عرض", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("إغلاق")
            }
        }
    )
}
