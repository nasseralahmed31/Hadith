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
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*

@Composable
fun QudsiScreen(viewModel: MainViewModel) {
    val items = viewModel.qudsiHadiths
    val isLoading = viewModel.isLoadingQudsi
    val prefs = viewModel.prefsFlow.collectAsState().value
    var showFilters by remember { mutableStateOf(false) }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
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

        Spacer(modifier = Modifier.height(12.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                isLoading -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(4) { MishkatSkeletonCard() }
                    }
                }
                items.isEmpty() -> {
                    MishkatEmptyState(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "لا توجد أحاديث قدسية مطابقة",
                        subtitle = "جرّب إزالة التصفية أو البحث بكلمة أخرى.",
                        actionLabel = if (viewModel.qudsiQuery.isNotBlank() || viewModel.qudsiCollectionFilter != null) "عرض الكل" else null,
                        onAction = { viewModel.onQudsiFilterChanged(query = "", collectionId = null) }
                    )
                }
                else -> {
                    val siblings = remember(items) { items.map { it.hadith to it.collectionName } }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("qudsi_list"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(items, key = { it.hadith.uniqueId }) { item ->
                            HadithCard(
                                hadith = item.hadith,
                                collectionName = item.collectionName,
                                viewModel = viewModel,
                                matchBadge = "قدسي",
                                accentStartBar = true,
                                sharedSourceKey = SharedHadithSource.QUDSI,
                                onOpenDetail = {
                                    viewModel.openHadithDetail(
                                        hadith = item.hadith,
                                        collectionName = item.collectionName,
                                        siblings = siblings,
                                        sharedSourceKey = SharedHadithSource.QUDSI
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
