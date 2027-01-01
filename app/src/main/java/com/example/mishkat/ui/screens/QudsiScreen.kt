package com.example.mishkat.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.mishkat.data.grades.HadithGradeFilters
import com.example.mishkat.data.local.userdb.BookBookmarkKeys
import com.example.mishkat.data.local.userdb.computeScopedReadProgress
import com.example.mishkat.data.local.userdb.resolveResumeTarget
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun QudsiScreen(viewModel: MainViewModel) {
    val items = viewModel.qudsiHadiths
    val isLoading = viewModel.isLoadingQudsi
    val prefs = viewModel.prefsFlow.collectAsState().value
    val readStates = viewModel.readStatesFlow.collectAsState().value
    val bookBookmarks = viewModel.bookBookmarksFlow.collectAsState().value
    val gradesMap = viewModel.gradesMapFlow.collectAsState().value
    val scope = rememberCoroutineScope()
    var showFilters by remember { mutableStateOf(false) }
    var selectedGradeFilter by remember { mutableStateOf<String?>(null) }
    var highlightedUid by remember { mutableStateOf<String?>(null) }
    val filteredItems = remember(items, selectedGradeFilter, gradesMap) {
        if (selectedGradeFilter.isNullOrBlank()) items
        else items.filter { HadithGradeFilters.matches(selectedGradeFilter, gradesMap[it.hadith.uniqueId], it.hadith.gradeAr) }
    }
    val qudsiValidIds = remember(items) { items.mapTo(HashSet()) { it.hadith.uniqueId } }
    val qudsiProgress = remember(readStates, qudsiValidIds) {
        computeScopedReadProgress(readStates.keys, qudsiValidIds)
    }
    val qudsiListState = rememberLazyListState()
    LaunchedEffect(highlightedUid) {
        if (highlightedUid != null) {
            delay(1150L)
            highlightedUid = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("qudsi_screen")
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MishkatIconBoxButton(
                    iconRes = R.drawable.ic_lucide_arrow_right,
                    contentDescription = "رجوع",
                    circular = true,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.currentTab = viewModel.previousTab.takeIf { it != "qudsi" } ?: "home" }
                )
                Text(
                    text = "الأحاديث القدسية",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = CircleShape
            ) {
                Text(
                    text = if (isLoading) "..." else "${items.size.toLocaleString()} حديثاً",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Search + Filter Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MishkatRoundedSearchBar(
                query = viewModel.qudsiQuery,
                onQueryChange = { viewModel.onQudsiFilterChanged(query = it) },
                placeholder = "ابحث في الأحاديث القدسية...",
                modifier = Modifier.weight(1f),
                inputModifier = Modifier.testTag("qudsi_search_input")
            )
            MishkatIconBoxButton(
                iconRes = R.drawable.ic_lucide_sliders,
                contentDescription = "تصفية",
                circular = true,
                selected = showFilters || viewModel.qudsiCollectionFilter != null,
                reduceMotion = prefs.reduceMotion,
                onClick = { showFilters = !showFilters }
            )
        }

        AnimatedVisibility(visible = showFilters) {
            val cols = viewModel.manifest?.collections.orEmpty()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                HadithGradeFilterChipsRow(
                    selectedFilterKey = selectedGradeFilter,
                    onSelectFilter = { selectedGradeFilter = it }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MishkatCapsuleButton(
                        label = "كل المصنفات",
                        selected = viewModel.qudsiCollectionFilter == null,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.onQudsiFilterChanged(collectionId = null) }
                    )
                    cols.forEach { col ->
                        MishkatCapsuleButton(
                            label = col.displayName,
                            selected = viewModel.qudsiCollectionFilter == col.id,
                            reduceMotion = prefs.reduceMotion,
                            onClick = {
                                val next = if (viewModel.qudsiCollectionFilter == col.id) null else col.id
                                viewModel.onQudsiFilterChanged(collectionId = next)
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                isLoading -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(4, key = { "qudsi_skel_$it" }, contentType = { "skeleton" }) {
                            MishkatSkeletonCard()
                        }
                    }
                }
                filteredItems.isEmpty() -> {
                    MishkatEmptyState(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "لا توجد أحاديث قدسية مطابقة",
                        subtitle = "جرّب إزالة التصفية أو البحث بكلمة أخرى.",
                        actionLabel = if (viewModel.qudsiQuery.isNotBlank() || viewModel.qudsiCollectionFilter != null || selectedGradeFilter != null) "عرض الكل" else null,
                        onAction = {
                            selectedGradeFilter = null
                            viewModel.onQudsiFilterChanged(query = "", collectionId = null)
                        }
                    )
                }
                else -> {
                    val siblings = remember(filteredItems) { filteredItems.map { it.hadith to it.collectionName } }
                    val qudsiIds = remember(filteredItems) { filteredItems.map { it.hadith.uniqueId } }
                    val qudsiBookmark = bookBookmarks[BookBookmarkKeys.qudsi()]
                    val resumeTarget = remember(qudsiBookmark, qudsiIds, readStates) {
                        resolveResumeTarget(qudsiBookmark, qudsiIds, readStates.keys)
                    }
                    LazyColumn(
                        state = qudsiListState,
                        modifier = Modifier.fillMaxSize().testTag("qudsi_list"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item(key = "qudsi_progress_card", contentType = "progress") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth().testTag("qudsi_progress_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "قرأت ${qudsiProgress.safeReadCount} من ${qudsiProgress.totalCount} (${qudsiProgress.percentage}%)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        TextButton(
                                            onClick = {
                                                val idx = if (qudsiProgress.isCompleted) 0 else resumeTarget.targetIndex.coerceIn(0, filteredItems.lastIndex)
                                                val target = filteredItems[idx]
                                                viewModel.saveBookBookmark(BookBookmarkKeys.qudsi(), "qudsi", target.hadith.uniqueId, idx)
                                                highlightedUid = target.hadith.uniqueId
                                                scope.launch { qudsiListState.animateScrollToItem(idx + 1) }
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text(
                                                when {
                                                    qudsiProgress.isCompleted -> "البدء من جديد"
                                                    resumeTarget.isFirstTime && qudsiBookmark == null -> "ابدأ القراءة"
                                                    else -> "متابعة من آخر قراءة"
                                                }
                                            )
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { qudsiProgress.fraction },
                                        modifier = Modifier.fillMaxWidth().height(5.dp)
                                    )
                                }
                            }
                        }
                        itemsIndexed(
                            filteredItems,
                            key = { _, it -> it.hadith.uniqueId },
                            contentType = { _, _ -> "hadith_card" }
                        ) { idx, item ->
                            val isHighlighted = highlightedUid == item.hadith.uniqueId
                            val hlBg by animateColorAsState(
                                targetValue = if (isHighlighted) androidx.compose.ui.graphics.Color(0x33F59E0B) else androidx.compose.ui.graphics.Color.Transparent,
                                animationSpec = tween(if (prefs.reduceMotion) 0 else 200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                label = "qudsi_hl"
                            )
                            Box(
                                modifier = Modifier
                                    .background(hlBg, RoundedCornerShape(18.dp))
                                    .padding(if (isHighlighted) 3.dp else 0.dp)
                            ) {
                                HadithCard(
                                    hadith = item.hadith,
                                    collectionName = item.collectionName,
                                    viewModel = viewModel,
                                    matchBadge = "قدسي",
                                    accentStartBar = true,
                                    onOpenDetail = {
                                        viewModel.saveBookBookmark(BookBookmarkKeys.qudsi(), "qudsi", item.hadith.uniqueId, idx)
                                        viewModel.openHadithDetail(
                                            hadith = item.hadith,
                                            collectionName = item.collectionName,
                                            siblings = siblings
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
