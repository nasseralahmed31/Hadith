package com.example.mishkat.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(viewModel: MainViewModel) {
    val results = viewModel.searchResults
    val totalMatches = viewModel.totalSearchMatches
    val suggestion = viewModel.spellingSuggestion
    val liveSuggestions = viewModel.liveSuggestions
    val isSearching = viewModel.isSearching
    val prefs = viewModel.prefsFlow.collectAsState().value
    var showAdvancedFilters by remember { mutableStateOf(false) }

    val activeFiltersCount = listOfNotNull(
        viewModel.searchFilterCollection,
        viewModel.searchFilterGrade,
        viewModel.searchFilterTopicId,
        viewModel.searchFilterNarrator.takeIf { it.isNotBlank() },
        if (viewModel.searchFilterQudsi) "qudsi" else null
    ).size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        MishkatSectionHeader(
            title = "محرك البحث الحديثي الهجين",
            subtitle = "بحث نصي وصرفي ودلالي في كامل قاعدة البيانات (47,159 نصاً)",
            trailing = {
                MishkatCapsuleButton(
                    label = if (activeFiltersCount > 0) "فلاتر ($activeFiltersCount)" else "فلاتر",
                    selected = showAdvancedFilters || activeFiltersCount > 0,
                    iconRes = com.example.R.drawable.ic_lucide_sliders,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { showAdvancedFilters = !showAdvancedFilters }
                )
            }
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Search Input Field
        OutlinedTextField(
            value = viewModel.searchQuery,
            onValueChange = { viewModel.onSearchQueryChanged(it) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_input"),
            placeholder = { Text("ابحث باللفظ أو المعنى أو الراوي أو رقم الحديث...") },
            singleLine = true,
            leadingIcon = {
                Icon(
                    painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.ic_lucide_search),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (viewModel.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                        Icon(
                            painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.ic_lucide_x),
                            contentDescription = "مسح البحث",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            shape = RoundedCornerShape(14.dp)
        )

        // Live Autocomplete Suggestions while typing
        if (viewModel.searchQuery.length >= 2 && liveSuggestions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                liveSuggestions.forEach { sug ->
                    MishkatCapsuleButton(
                        label = sug,
                        selected = false,
                        iconRes = com.example.R.drawable.ic_lucide_search,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.onSearchQueryChanged(sug, saveHistory = true) }
                    )
                }
            }
        }

        // Spelling Correction Suggestion
        if (!suggestion.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("هل تقصد:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MishkatCapsuleButton(
                    label = suggestion,
                    selected = true,
                    iconRes = com.example.R.drawable.ic_lucide_search,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.applySpellingSuggestion(suggestion) }
                )
            }
        }

        // Advanced Filters Drawer (Collections 1..18, Qudsi, Grade, Topic, Narrator)
        AnimatedVisibility(visible = showAdvancedFilters) {
            MishkatCard(
                modifier = Modifier.padding(top = 10.dp),
                reduceMotion = prefs.reduceMotion
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("خيارات التصفية المتقدمة", style = MaterialTheme.typography.titleSmall)
                        if (activeFiltersCount > 0) {
                            MishkatTextIconButton(
                                text = "مسح الكل",
                                iconRes = com.example.R.drawable.ic_lucide_trash_2,
                                onClick = { viewModel.clearAllSearchFilters() }
                            )
                        }
                    }

                    // Grade + Qudsi row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MishkatCapsuleButton(
                            label = "الأحاديث القدسية",
                            selected = viewModel.searchFilterQudsi,
                            reduceMotion = prefs.reduceMotion,
                            onClick = {
                                viewModel.searchFilterQudsi = !viewModel.searchFilterQudsi
                                viewModel.refreshSearchFilters()
                            }
                        )
                        listOf("صحيح", "حسن", "حسن صحيح", "ضعيف").forEach { g ->
                            MishkatCapsuleButton(
                                label = g,
                                selected = viewModel.searchFilterGrade == g,
                                reduceMotion = prefs.reduceMotion,
                                onClick = {
                                    viewModel.searchFilterGrade = if (viewModel.searchFilterGrade == g) null else g
                                    viewModel.refreshSearchFilters()
                                }
                            )
                        }
                    }

                    // ALL 18 Collections filter row
                    val manifest = viewModel.manifest
                    if (manifest != null) {
                        Text("المصنف:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MishkatCapsuleButton(
                                label = "الكل",
                                selected = viewModel.searchFilterCollection == null,
                                reduceMotion = prefs.reduceMotion,
                                onClick = {
                                    viewModel.searchFilterCollection = null
                                    viewModel.refreshSearchFilters()
                                }
                            )
                            manifest.collections.forEach { col ->
                                MishkatCapsuleButton(
                                    label = col.displayName,
                                    selected = viewModel.searchFilterCollection == col.id,
                                    reduceMotion = prefs.reduceMotion,
                                    onClick = {
                                        viewModel.searchFilterCollection = if (viewModel.searchFilterCollection == col.id) null else col.id
                                        viewModel.refreshSearchFilters()
                                    }
                                )
                            }
                        }
                    }

                    // Topic filter row
                    if (viewModel.topicsList.isNotEmpty()) {
                        Text("الموضوع:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            viewModel.topicsList.forEach { t ->
                                MishkatCapsuleButton(
                                    label = t.title,
                                    selected = viewModel.searchFilterTopicId == t.id,
                                    reduceMotion = prefs.reduceMotion,
                                    onClick = {
                                        viewModel.searchFilterTopicId = if (viewModel.searchFilterTopicId == t.id) null else t.id
                                        viewModel.refreshSearchFilters()
                                    }
                                )
                            }
                        }
                    }

                    // Narrator filter
                    OutlinedTextField(
                        value = viewModel.searchFilterNarrator,
                        onValueChange = {
                            viewModel.searchFilterNarrator = it
                            viewModel.refreshSearchFilters()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("تصفية باسم الراوي (مثال: أبو هريرة أو Anas)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        }

        // Search Within Results bar (when results exist)
        if (results.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = viewModel.withinResultsQuery,
                onValueChange = { viewModel.onWithinQueryChanged(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("تضييق البحث داخل النتائج الحالية...") },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.ic_lucide_sliders),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (viewModel.withinResultsQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onWithinQueryChanged("") }) {
                            Icon(
                                painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.ic_lucide_x),
                                contentDescription = "مسح",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Results Summary Bar
        if (viewModel.searchQuery.isNotBlank() && !isSearching) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "عُثر على ${totalMatches.toLocaleString()} نتيجة (${viewModel.searchDurationMs} مللي ثانية)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (results.size < totalMatches) {
                    Text(
                        text = "معروض ${results.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Main Body
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                isSearching -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(4) { MishkatSkeletonCard() }
                    }
                }
                viewModel.searchQuery.isBlank() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (prefs.recentSearches.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("عمليات البحث الأخيرة", style = MaterialTheme.typography.titleSmall)
                                MishkatTextIconButton(
                                    text = "مسح",
                                    iconRes = com.example.R.drawable.ic_lucide_trash_2,
                                    onClick = { viewModel.extendedStorage.clearRecentSearches() }
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                prefs.recentSearches.forEach { q ->
                                    MishkatCapsuleButton(
                                        label = q,
                                        selected = false,
                                        iconRes = com.example.R.drawable.ic_lucide_search,
                                        reduceMotion = prefs.reduceMotion,
                                        onClick = { viewModel.onSearchQueryChanged(q, saveHistory = true) }
                                    )
                                }
                            }
                        }

                        Text("جرّب استعلامات ذكية أو طبيعية:", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "حديث عن فضل الصدقة",
                                "إنما الأعمال بالنيات",
                                "بر الوالدين",
                                "آية الكرسي",
                                "يا عبادي إني حرمت الظلم",
                                "من غشنا فليس منا"
                            ).forEach { sample ->
                                MishkatCapsuleButton(
                                    label = sample,
                                    selected = false,
                                    iconRes = com.example.R.drawable.ic_lucide_search,
                                    reduceMotion = prefs.reduceMotion,
                                    onClick = { viewModel.onSearchQueryChanged(sample, saveHistory = true) }
                                )
                            }
                        }
                    }
                }
                results.isEmpty() -> {
                    MishkatEmptyState(
                        icon = Icons.Rounded.SearchOff,
                        title = "لا توجد نتائج مطابقة لهذا الاستعلام",
                        subtitle = "جرّب استخدام كلمات أقل، أو صيغة معنوية أوسع، أو أزل بعض الفلاتر المفعّلة.",
                        actionLabel = if (activeFiltersCount > 0 || viewModel.withinResultsQuery.isNotBlank()) "إزالة جميع الفلاتر" else "استعراض الموسوعة",
                        onAction = {
                            if (activeFiltersCount > 0 || viewModel.withinResultsQuery.isNotBlank()) {
                                viewModel.clearAllSearchFilters()
                            } else {
                                viewModel.currentTab = "encyclopedia"
                            }
                        }
                    )
                }
                else -> {
                    val siblingList = remember(results) { results.map { it.hadith to it.collectionName } }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("search_results_list"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(results, key = { it.hadith.uniqueId }) { res ->
                            HadithCard(
                                hadith = res.hadith,
                                collectionName = res.collectionName,
                                viewModel = viewModel,
                                matchBadge = res.matchType,
                                highlightQueryTerms = viewModel.highlightTokens,
                                onOpenDetail = {
                                    viewModel.openHadithDetail(res.hadith, res.collectionName, siblingList)
                                }
                            )
                        }
                        if (results.size < totalMatches) {
                            item {
                                MishkatSecondaryButton(
                                    text = "عرض المزيد من النتائج (${totalMatches - results.size} متبقية)",
                                    iconRes = com.example.R.drawable.ic_lucide_chevron_down,
                                    onClick = { viewModel.loadMoreSearchResults() },
                                    modifier = Modifier.fillMaxWidth(),
                                    reduceMotion = prefs.reduceMotion
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
