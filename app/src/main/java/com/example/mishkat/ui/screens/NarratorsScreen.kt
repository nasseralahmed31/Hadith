package com.example.mishkat.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun NarratorsScreen(viewModel: MainViewModel) {
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val selectedNarrator = viewModel.selectedNarrator
    val allNarrators = viewModel.narratorsList
    val narratorHadiths = viewModel.narratorHadiths

    LaunchedEffect(Unit) {
        if (allNarrators.isEmpty() && !viewModel.isLoadingNarrators) {
            viewModel.loadNarratorsIndex()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("narrators_screen")
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MishkatIconBoxButton(
                iconRes = R.drawable.ic_lucide_arrow_right,
                contentDescription = "رجوع",
                circular = true,
                reduceMotion = prefs.reduceMotion,
                modifier = Modifier.testTag("narrators_back_btn"),
                onClick = {
                    if (selectedNarrator != null) {
                        viewModel.selectNarrator(null)
                    } else {
                        viewModel.currentTab = viewModel.previousTab.takeIf {
                            it !in setOf("narrators", "settings", "random", "qudsi")
                        } ?: "home"
                    }
                }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedNarrator?.name ?: "فهرس الرواة والصحابة",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (selectedNarrator != null) {
                        "${narratorHadiths.size.toLocaleString()} حديثاً معروضاً من أصل ${selectedNarrator.hadithCount.toLocaleString()}"
                    } else {
                        if (allNarrators.isNotEmpty()) "${allNarrators.size.toLocaleString()} راوياً وصحابياً"
                        else "تصفّح الأحاديث بحسب الصحابي أو الراوي"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedNarrator == null) {
            // Level 0: Narrator Search + Index List
            MishkatRoundedSearchBar(
                query = viewModel.narratorSearchQuery,
                onQueryChange = { viewModel.narratorSearchQuery = it },
                placeholder = "ابحث عن صحابي أو راوٍ (مثل: أبو هريرة، عائشة)...",
                focusedBorder = true,
                inputModifier = Modifier.testTag("narrators_search_input")
            )
            Spacer(modifier = Modifier.height(12.dp))

            val filteredNarrators = remember(allNarrators, viewModel.narratorSearchQuery) {
                val qNorm = ArabicNormalizer.normalize(viewModel.narratorSearchQuery)
                if (qNorm.isBlank()) allNarrators
                else allNarrators.filter { it.normalizedName.contains(qNorm) }
            }

            when {
                viewModel.isLoadingNarrators -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(6, key = { "narrators_skel_$it" }, contentType = { "skeleton" }) {
                            MishkatSkeletonCard()
                        }
                    }
                }
                filteredNarrators.isEmpty() -> {
                    MishkatEmptyState(
                        icon = Icons.Rounded.PersonSearch,
                        title = "لا توجد نتائج للراوي",
                        subtitle = "جرّب كتابة جزء من الاسم أو الكنية دون تشكيل."
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("narrators_index_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(
                            filteredNarrators,
                            key = { it.normalizedName },
                            contentType = { "narrator_row" }
                        ) { item ->
                            MishkatCard(
                                onClick = { viewModel.selectNarrator(item) },
                                reduceMotion = prefs.reduceMotion,
                                cornerRadius = 16.dp,
                                modifier = Modifier.testTag("narrator_row_${item.normalizedName}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.size(42.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = item.name.take(1),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (item.topCollections.isNotEmpty()) {
                                                Text(
                                                    text = item.topCollections.joinToString(" · "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = "${item.hadithCount.toLocaleString()} حديث",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                                            contentDescription = "عرض الأحاديث",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Level 1: Narrator's Hadiths + Collection Filter
            val manifest = viewModel.manifest
            if (manifest != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MishkatCapsuleButton(
                        label = "الكل",
                        selected = viewModel.narratorCollectionFilter == null,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.onNarratorCollectionFilterChanged(null) }
                    )
                    manifest.collections.forEach { col ->
                        MishkatCapsuleButton(
                            label = col.displayName,
                            selected = viewModel.narratorCollectionFilter == col.id,
                            reduceMotion = prefs.reduceMotion,
                            onClick = {
                                val next = if (viewModel.narratorCollectionFilter == col.id) null else col.id
                                viewModel.onNarratorCollectionFilterChanged(next)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            HorizontalDivider(color = extColors.cardBorder)
            Spacer(modifier = Modifier.height(10.dp))

            when {
                viewModel.isLoadingNarratorHadiths -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(4, key = { "narrator_hadiths_skel_$it" }, contentType = { "skeleton" }) {
                            MishkatSkeletonCard()
                        }
                    }
                }
                narratorHadiths.isEmpty() -> {
                    MishkatEmptyState(
                        icon = Icons.Rounded.PersonSearch,
                        title = "لا توجد أحاديث بهذا الفلتر",
                        subtitle = "اختر مصنفاً آخر أو اضغط الكل لعرض جميع مرويات الراوي."
                    )
                }
                else -> {
                    val siblings = remember(narratorHadiths) {
                        narratorHadiths.map { it.hadith to it.collectionName }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("narrator_hadiths_list"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(
                            narratorHadiths,
                            key = { it.hadith.uniqueId },
                            contentType = { "hadith_card" }
                        ) { item ->
                            HadithCard(
                                hadith = item.hadith,
                                collectionName = item.collectionName,
                                viewModel = viewModel,
                                onOpenDetail = {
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
