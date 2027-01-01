package com.example.mishkat.ui.screens.userdata

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.local.userdb.MishkatUserDatabase
import com.example.mishkat.data.local.userdb.OrphanedUserDataSummary
import com.example.mishkat.data.local.userdb.detectOrphanedUids
import com.example.mishkat.data.local.userdb.removeOrphanedUidManually
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.MishkatCard
import com.example.mishkat.ui.theme.LocalMishkatColors
import kotlinx.coroutines.launch

@Composable
fun UserDataOverviewScreen(viewModel: MainViewModel) {
    val ext = LocalMishkatColors.current
    val prefs = viewModel.prefsFlow.collectAsState().value
    val favorites = viewModel.savedHadithsFlow.collectAsState().value
    val bookmarks = viewModel.bookmarkFlow.collectAsState().value
    val notes = viewModel.notesFlow.collectAsState().value
    val tags = viewModel.userTagsFlow.collectAsState().value
    val collections = viewModel.personalCollectionsFlow.collectAsState().value
    val readStates = viewModel.readStatesFlow.collectAsState().value
    val memorization = viewModel.memorizationFlow.collectAsState().value
    val reviewLogs = viewModel.reviewLogsFlow.collectAsState().value
    val scope = rememberCoroutineScope()

    var orphanSummary by remember { mutableStateOf<OrphanedUserDataSummary?>(null) }
    var checkingOrphans by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("user_data_overview_screen")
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
                Text("إدارة بيانات المستخدم", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = "قاعدة محلية مستقلة (SQLite v${MishkatUserDatabase.DATABASE_VERSION})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(color = ext.cardBorder)

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            item(key = "user_data_summary", contentType = "summary_card") {
                MishkatCard(reduceMotion = prefs.reduceMotion) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("ملخص السجلات المحفوظة محلياً", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        DataStatRow("الأحاديث المفضلة", favorites.size)
                        DataStatRow("العلامات المرجعية", bookmarks.size)
                        DataStatRow("الملاحظات الشخصية", notes.count { it.note.isNotBlank() })
                        DataStatRow("الوسوم (جاهزة ومخصصة)", tags.size)
                        DataStatRow("المجموعات الشخصية", collections.size)
                        DataStatRow("الأحاديث المقروءة (فريدة)", readStates.size)
                        DataStatRow("الأحاديث قيد الحفظ", memorization.size)
                        DataStatRow("سجلات المراجعة", reviewLogs.size)
                    }
                }
            }

            item(key = "user_data_quick_nav", contentType = "quick_nav_card") {
                MishkatCard(reduceMotion = prefs.reduceMotion) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("وصول سريع", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        QuickNavRow(Icons.Rounded.FolderOpen, "المجموعات الشخصية") { viewModel.openPersonalCollectionsScreen() }
                        QuickNavRow(Icons.AutoMirrored.Rounded.Label, "الوسوم والتصنيفات") { viewModel.openTagsScreen() }
                        QuickNavRow(Icons.Rounded.Psychology, "الحفظ والمراجعة") { viewModel.openMemorizationScreen() }
                        QuickNavRow(Icons.Rounded.Backup, "النسخ الاحتياطي والاستعادة") { viewModel.openBackupRestoreScreen() }
                    }
                }
            }

            item(key = "user_data_orphan_check", contentType = "orphan_check_card") {
                MishkatCard(reduceMotion = prefs.reduceMotion) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("فحص المعرفات غير الموجودة في القاعدة الحالية", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "عند تحديث قاعدة الأحاديث مستقبلاً، لا يحذف مِشكاة أي بيانات مستخدم تلقائياً حتى لو لم يُعثر على معرف حديث معيّن.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    checkingOrphans = true
                                    val validUids = viewModel.searchEngine.getAllKnownUids()
                                    orphanSummary = viewModel.userDataRepo.detectOrphanedUids(validUids)
                                    checkingOrphans = false
                                }
                            },
                            enabled = !checkingOrphans,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            if (checkingOrphans) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text("فحص سلامة المعرفات الثابتة")
                        }
                        orphanSummary?.let { summary ->
                            if (summary.totalCount == 0) {
                                Surface(color = ext.readStateBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "جميع المعرفات المرتبطة ببياناتك موجودة وسليمة.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.readStateText,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "تم العثور على ${summary.totalCount} معرفات محفوظة غير موجودة حالياً (محتفظ بها بأمان):",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }

            orphanSummary?.takeIf { it.totalCount > 0 }?.let { summary ->
                items(
                    items = summary.allUniqueOrphanedUids.toList().take(30),
                    key = { it },
                    contentType = { "orphan_uid" }
                ) { uid ->
                    Surface(
                        color = ext.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("معرّف غير مرتبط: $uid", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = {
                                    viewModel.userDataRepo.removeOrphanedUidManually(uid)
                                    scope.launch {
                                        val validUids = viewModel.searchEngine.getAllKnownUids()
                                        orphanSummary = viewModel.userDataRepo.detectOrphanedUids(validUids)
                                    }
                                    viewModel.showMessage("حُذف السجل يدوياً")
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("حذف يدوي", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DataStatRow(label: String, count: Int) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("$count", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun QuickNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = LocalMishkatColors.current.surfaceContainer,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
