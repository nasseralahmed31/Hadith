package com.example.mishkat.ui.screens.userdata

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.local.userdb.*
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemorizationScreen(viewModel: MainViewModel) {
    val items = viewModel.memorizationFlow.collectAsState().value
    val logs = viewModel.reviewLogsFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val reducedMotion = LocalReducedMotion.current || prefs.reduceMotion
    val ext = LocalMishkatColors.current
    val readingFont = LocalReadingFontFamily.current

    var tab by remember { mutableStateOf(0) } // 0 = All / In progress, 1 = Due now, 2 = Review log
    var resolvedMap by remember { mutableStateOf<Map<String, Pair<Hadith, String>>>(emptyMap()) }

    LaunchedEffect(items) {
        val missing = items.map { it.hadithUid }.filter { it !in resolvedMap }
        if (missing.isNotEmpty()) {
            val fetched = viewModel.searchEngine.getHadithsByUids(missing).associateBy { it.first.uniqueId }
            resolvedMap = resolvedMap + fetched
        }
    }

    val displayedItems = remember(items, tab) {
        when (tab) {
            1 -> items.filter { it.isDue }
            else -> items
        }
    }
    val masteredCount = items.count { it.status == MemorizationStatus.MASTERED }
    val dueCount = items.count { it.isDue }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("memorization_screen")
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
                Text("الحفظ والمراجعة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = "${items.size} حديثاً · متقن $masteredCount · مستحق للمراجعة $dueCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(color = ext.cardBorder)

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            val labels = listOf("الكل (${items.size})", "مستحق ($dueCount)", "السجل (${logs.size})")
            labels.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    shape = SegmentedButtonDefaults.itemShape(idx, labels.size),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }

        if (tab == 2) {
            if (logs.isEmpty()) {
                MishkatEmptyState(
                    icon = Icons.Rounded.History,
                    title = "لا يوجد سجل مراجعات بعد",
                    subtitle = "عند مراجعة أي حديث محفوظ وتقييم حفظك سيظهر السجل هنا."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    items(logs, key = { it.logId }) { log ->
                        val pair = resolvedMap[log.hadithUid]
                        Box(modifier = if (reducedMotion) Modifier else Modifier.animateItem()) {
                        MishkatCard(reduceMotion = reducedMotion) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = pair?.second ?: "حديث #${log.hadithUid.take(10)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = formatArabicDateTime(log.reviewedAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "النتيجة: ${log.result.labelAr} · الإتقان بعد المراجعة: ${log.masteryAfter}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        }
                    }
                }
            }
        } else {
            if (displayedItems.isEmpty()) {
                MishkatEmptyState(
                    icon = Icons.Rounded.Psychology,
                    title = if (tab == 1) "لا توجد مراجعات مستحقة حالياً" else "قائمة الحفظ فارغة",
                    subtitle = "افتح أي حديث واضغط «إضافة للحفظ» لبدء جدول المراجعة المتباعدة."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    items(displayedItems, key = { it.hadithUid }) { item ->
                        val resolved = resolvedMap[item.hadithUid]
                        Box(modifier = if (reducedMotion) Modifier else Modifier.animateItem()) {
                        MishkatCard(
                            onClick = {
                                if (resolved != null) {
                                    viewModel.openHadithDetail(
                                        hadith = resolved.first,
                                        collectionName = resolved.second,
                                        sourceLabel = "الحفظ والمراجعة",
                                        sharedSourceKey = SharedHadithSource.MEMORIZATION
                                    )
                                }
                            },
                            reduceMotion = reducedMotion,
                            modifier = Modifier.let { base ->
                                if (resolved != null) {
                                    base.mishkatSharedHadithBounds(
                                        hadithUid = resolved.first.uniqueId,
                                        reducedMotion = reducedMotion,
                                        sourceKey = SharedHadithSource.MEMORIZATION,
                                        cornerRadius = 20.dp
                                    )
                                } else base
                            }
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = resolved?.second ?: item.collectionName.ifBlank { "حديث" },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Surface(
                                        color = if (item.status == MemorizationStatus.MASTERED) ext.readStateBg else MaterialTheme.colorScheme.secondaryContainer,
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "${item.status.labelAr} · ${item.masteryLevel}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (item.status == MemorizationStatus.MASTERED) ext.readStateText else MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { (item.masteryLevel / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                                )
                                resolved?.let { (h, col) ->
                                    Text(
                                        text = if (prefs.showTashkeel) h.fullText else ArabicNormalizer.stripTashkeelForDisplay(h.fullText),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = readingFont),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    HorizontalDivider(
                                        thickness = 0.7.dp,
                                        color = ext.cardBorder.copy(alpha = 0.55f)
                                    )
                                    HadithActionsGrid(
                                        hadith = h,
                                        collectionName = col,
                                        viewModel = viewModel
                                    )
                                }
                                Text(
                                    text = "المراجعة القادمة: ${formatArabicDateTime(item.nextReviewAt)} · عدد المراجعات: ${item.reviewCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ReviewResult.entries.forEach { rr ->
                                        AssistChip(
                                            onClick = {
                                                viewModel.userDataRepo.recordMemorizationReview(
                                                    hadithUid = item.hadithUid,
                                                    collectionName = item.collectionName,
                                                    result = rr
                                                )
                                                viewModel.showMessage("سُجّلت نتيجة المراجعة: ${rr.labelAr}")
                                            },
                                            label = { Text(rr.labelAr, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            viewModel.userDataRepo.removeMemorizationItem(item.hadithUid)
                                            viewModel.showMessage("أُزيل الحديث من قائمة الحفظ")
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("إزالة", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
    }
}
