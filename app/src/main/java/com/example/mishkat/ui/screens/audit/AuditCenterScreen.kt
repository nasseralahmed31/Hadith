package com.example.mishkat.ui.screens.audit

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.data.audit.*
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.MishkatCard
import com.example.mishkat.ui.components.MishkatIconBoxButton
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun AuditCenterScreen(viewModel: MainViewModel) {
    val prefs = viewModel.prefsFlow.collectAsState().value
    val progress = viewModel.auditEngine.progress.collectAsState().value
    val snapshot = viewModel.auditSnapshot
    val diff = viewModel.auditDiff
    val historyLog = viewModel.auditHistoryLog
    val extColors = LocalMishkatColors.current

    var selectedSection by remember { mutableStateOf(AuditSection.SUMMARY) }
    var selectedSeverity by remember { mutableStateOf<AuditSeverity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var drilldownState by remember { mutableStateOf<Pair<String, List<String>>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("audit_center_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MishkatIconBoxButton(
                iconRes = R.drawable.ic_lucide_arrow_right,
                contentDescription = "رجوع",
                circular = true,
                reduceMotion = prefs.reduceMotion,
                onClick = {
                    viewModel.currentTab = viewModel.previousTab.takeIf { it != "audit_center" } ?: "settings"
                }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "مركز تدقيق قاعدة البيانات",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "وضع إداري للقراءة فقط · لا يعدّل البيانات الأصلية",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(color = extColors.cardBorder)

        // Control Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val isRunning = progress.status == AuditStatus.RUNNING
            val isPaused = progress.status == AuditStatus.PAUSED
            Button(
                onClick = { viewModel.startDatabaseAudit() },
                enabled = !isRunning && !isPaused,
                modifier = Modifier.heightIn(min = 48.dp).testTag("audit_run_full_btn")
            ) {
                Text("تشغيل تدقيق شامل", style = MaterialTheme.typography.labelMedium)
            }
            if (isRunning) {
                OutlinedButton(
                    onClick = { viewModel.pauseDatabaseAudit() },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("audit_pause_btn")
                ) { Text("إيقاف مؤقت", style = MaterialTheme.typography.labelMedium) }
            }
            if (isPaused) {
                OutlinedButton(
                    onClick = { viewModel.resumeDatabaseAudit() },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("audit_resume_btn")
                ) { Text("استئناف", style = MaterialTheme.typography.labelMedium) }
            }
            if (isRunning || isPaused) {
                OutlinedButton(
                    onClick = { viewModel.cancelDatabaseAudit() },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("audit_cancel_btn")
                ) { Text("إلغاء", style = MaterialTheme.typography.labelMedium) }
            }
            OutlinedButton(
                onClick = { viewModel.exportAuditReport("csv") },
                enabled = snapshot != null,
                modifier = Modifier.heightIn(min = 48.dp).testTag("audit_export_csv_btn")
            ) { Text("تصدير CSV", style = MaterialTheme.typography.labelMedium) }
            OutlinedButton(
                onClick = { viewModel.exportAuditReport("json") },
                enabled = snapshot != null,
                modifier = Modifier.heightIn(min = 48.dp).testTag("audit_export_json_btn")
            ) { Text("تصدير JSON", style = MaterialTheme.typography.labelMedium) }
        }

        // Progress Indicator
        if (progress.status == AuditStatus.RUNNING || progress.status == AuditStatus.PAUSED) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("audit_progress_panel"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LinearProgressIndicator(
                    progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "${if (progress.status == AuditStatus.PAUSED) "متوقف مؤقتاً" else "جارٍ الفحص"}: ${progress.currentSection} (${progress.percent}%) · ${fmtNum(progress.processedCount)} / ${fmtNum(progress.totalCount)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Section Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AuditSection.entries.forEach { sec ->
                FilterChip(
                    selected = selectedSection == sec,
                    onClick = { selectedSection = sec },
                    label = { Text(sec.labelAr, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("audit_tab_${sec.key}")
                )
            }
        }

        // Search & Severity Filters
        if (snapshot != null) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث بالراوي أو المصنف أو نص الحديث أو المعرف...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("audit_search_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedSeverity == null,
                        onClick = { selectedSeverity = null },
                        label = { Text("الكل", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("audit_sev_all")
                    )
                    AuditSeverity.entries.forEach { sev ->
                        FilterChip(
                            selected = selectedSeverity == sev,
                            onClick = { selectedSeverity = if (selectedSeverity == sev) null else sev },
                            label = {
                                Text(
                                    "${sev.labelAr} (${fmtNum(snapshot.severityCounts[sev] ?: 0)})",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("audit_sev_${sev.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Main Content
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (snapshot == null) {
                item {
                    MishkatCard(cornerRadius = 18.dp) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "لا يوجد تقرير تدقيق محفوظ بعد",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "اضغط «تشغيل تدقيق شامل» لفحص جميع السجلات الفعلية (الأحاديث، الرواة، الأسانيد، الكتب، الأبواب، الأحكام، التكرارات، النصوص، العلاقات) دون أي تعديل أو حذف.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item {
                    when (selectedSection) {
                        AuditSection.SUMMARY -> AuditSummarySection(
                            snap = snapshot,
                            diff = diff,
                            onOpenDrilldown = { t, uids -> drilldownState = t to uids },
                            onJumpSection = { selectedSection = it }
                        )
                        AuditSection.HADITHS -> AuditHadithsSection(
                            inv = snapshot.inventory,
                            drilldownUids = snapshot.drilldownUids,
                            onOpenDrilldown = { t, uids -> drilldownState = t to uids }
                        )
                        AuditSection.NARRATORS -> AuditNarratorsSection(
                            stats = snapshot.narrators,
                            searchQuery = searchQuery,
                            onDecision = { c, s -> viewModel.recordNarratorDecision(c, s) }
                        )
                        AuditSection.BOOKS -> AuditBooksSection(
                            books = snapshot.books,
                            chapters = snapshot.chapters,
                            searchQuery = searchQuery
                        )
                        AuditSection.ISNADS -> AuditIsnadsSection(
                            summary = snapshot.isnadSummary,
                            unresolvedCount = snapshot.narrators.unidentifiableMentionsCount
                        )
                        AuditSection.TAKHRIIJ -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            AuditSourcesSection(
                                src = snapshot.sources,
                                drilldownUids = snapshot.drilldownUids,
                                onOpenDrilldown = { t, uids -> drilldownState = t to uids }
                            )
                            AuditCloseBreakdownSection(snapshot.closeSummary)
                        }
                        AuditSection.VOCABULARY -> AuditVocabularySection(
                            totalEntries = snapshot.vocabTotalEntries,
                            approvedEntries = snapshot.vocabApprovedEntries,
                            linkedHadiths = snapshot.vocabLinkedHadiths
                        )
                        AuditSection.GRADES -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            AuditGradesSection(snapshot.grades)
                            AuditConflictingGradesList(snapshot.conflictingGradeGroups)
                        }
                        AuditSection.DUPLICATES -> AuditDuplicatesSection(snapshot.duplicateClusters, searchQuery)
                        AuditSection.TEXTS -> AuditTextIntegritySection(
                            txt = snapshot.textIntegrity,
                            drilldownUids = snapshot.drilldownUids,
                            onOpenDrilldown = { t, uids -> drilldownState = t to uids }
                        )
                        AuditSection.RELATIONS -> AuditRelationshipsSection(
                            rel = snapshot.relationships,
                            userDbIntegrityOk = snapshot.userDbIntegrityOk,
                            userDbDuplicateLinksCount = snapshot.userDbDuplicateLinksCount
                        )
                        AuditSection.SIMILARITY -> AuditSimilarityQualitySection(snapshot.similarityQuality)
                        AuditSection.REPAIRS -> AuditRepairsSection(
                            proposals = snapshot.proposals,
                            historyLog = historyLog,
                            onUpdateProposal = { id, st -> viewModel.updateRepairProposalStatus(id, st) }
                        )
                        AuditSection.HISTORY -> {
                            val savedSnapshots = remember(snapshot.snapshotId) {
                                viewModel.auditStorage.getLatestSnapshots(10)
                            }
                            AuditHistorySection(snapshots = savedSnapshots, diff = diff)
                        }
                    }
                }

                // Filtered issue records below the section card when severity or search filter is active
                val filteredIssues = snapshot.issues.filter { issue ->
                    val matchesSev = selectedSeverity == null || issue.severity == selectedSeverity
                    val matchesSec = selectedSection == AuditSection.SUMMARY || issue.section == selectedSection
                    val matchesQ = searchQuery.isBlank() ||
                        issue.summaryAr.contains(searchQuery, ignoreCase = true) ||
                        issue.categoryLabelAr.contains(searchQuery, ignoreCase = true) ||
                        (issue.hadithUid?.contains(searchQuery, ignoreCase = true) == true) ||
                        (issue.collectionId?.contains(searchQuery, ignoreCase = true) == true)
                    matchesSev && matchesSec && matchesQ
                }.take(40)

                if (filteredIssues.isNotEmpty()) {
                    item {
                        Text(
                            text = "سجل الملاحظات المطابقة (${filteredIssues.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(filteredIssues, key = { it.issueId }) { issue ->
                        MishkatCard(
                            cornerRadius = 14.dp,
                            onClick = issue.hadithUid?.let { uid -> { viewModel.openHadithByUid(uid) } }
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
                                    AuditSeverityBadge(issue.severity)
                                    Text(
                                        text = issue.section.labelAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(issue.summaryAr, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                if (issue.detailAr.isNotBlank()) {
                                    Text(
                                        issue.detailAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                issue.hadithUid?.let {
                                    Text(
                                        "المعرف: $it · اضغط لعرض الحديث",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    drilldownState?.let { (title, uids) ->
        AuditDrilldownDialog(
            title = title,
            uids = uids,
            onDismiss = { drilldownState = null },
            onOpenHadith = { uid ->
                drilldownState = null
                viewModel.openHadithByUid(uid)
            }
        )
    }
}
