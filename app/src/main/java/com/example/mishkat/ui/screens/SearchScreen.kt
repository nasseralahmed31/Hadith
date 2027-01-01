package com.example.mishkat.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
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
import com.example.mishkat.data.grades.HadithGradeFilters
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.components.spotlight.SpotlightKeys
import com.example.mishkat.ui.components.spotlight.spotlightTarget
import com.example.mishkat.ui.theme.LocalMishkatColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(viewModel: MainViewModel) {
    val results = viewModel.searchResults
    val totalMatches = viewModel.totalSearchMatches
    val suggestion = viewModel.spellingSuggestion
    val liveSuggestions = viewModel.liveSuggestions
    val isSearching = viewModel.isSearching
    val prefs = viewModel.prefsFlow.collectAsState().value
    val reducedMotion = LocalReducedMotion.current || prefs.reduceMotion
    val extColors = LocalMishkatColors.current
    val resultsListState = rememberLazyListState()
    var showAdvancedFilters by remember { mutableStateOf(false) }
    var showQuickJump by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.searchOpenAdvancedRequested) {
        if (viewModel.searchOpenAdvancedRequested) {
            showAdvancedFilters = true
            viewModel.searchOpenAdvancedRequested = false
        }
    }

    val activeFiltersCount = listOfNotNull(
        viewModel.searchFilterCollection,
        viewModel.searchFilterGrade,
        viewModel.searchFilterTopicId,
        viewModel.searchFilterNarrator.takeIf { it.isNotBlank() },
        if (viewModel.searchFilterQudsi) "qudsi" else null,
        if (viewModel.searchScope != "all") viewModel.searchScope else null,
        if (viewModel.searchSort != "relevance") viewModel.searchSort else null
    ).size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // 1. Header with result count pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "البحث في الأحاديث",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
            Surface(
                color = extColors.surfaceContainer,
                shape = CircleShape
            ) {
                Text(
                    text = if (viewModel.searchQuery.isNotBlank() && !isSearching) {
                        "${totalMatches.toLocaleString()} نتيجة"
                    } else {
                        "47,159 نصاً"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Prominent Rounded Search Input + Scope Selector (Spotlight Target 13)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .spotlightTarget(SpotlightKeys.SEARCH_BAR_SCOPE, 18f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        MishkatRoundedSearchBar(
            query = viewModel.searchQuery,
            onQueryChange = { viewModel.onSearchQueryChanged(it) },
            placeholder = "ابحث باللفظ أو المعنى أو الراوي أو رقم الحديث...",
            focusedBorder = true,
            inputModifier = Modifier.testTag("search_input")
        )

        // 2.5 Search Scope Selector Row (الكل / المتن / السند / الراوي)
        val scopeItems = remember {
            listOf(
                "all" to "الكل",
                "matn" to "المتن",
                "isnad" to "السند",
                "narrator" to "الراوي"
            )
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            scopeItems.forEachIndexed { idx, (key, label) ->
                SegmentedButton(
                    selected = viewModel.searchScope == key,
                    onClick = {
                        viewModel.searchScope = key
                        viewModel.refreshSearchFilters()
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = scopeItems.size),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("search_scope_$key")
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }

        // Grade Filter Chips (الكل / صحيح / حسن / ضعيف / مختلف فيه / موضوع)
        HadithGradeFilterChipsRow(
            selectedFilterKey = viewModel.searchFilterGrade,
            onSelectFilter = { next ->
                viewModel.searchFilterGrade = next
                viewModel.refreshSearchFilters()
            }
        )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 3. Secondary Filter & Tool Chips Row
        val selectedColName = viewModel.manifest?.collections
            ?.find { it.id == viewModel.searchFilterCollection }?.displayName ?: "الكل"

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MishkatCapsuleButton(
                label = if (activeFiltersCount > 0) "تصفية ($activeFiltersCount)" else "تصفية",
                selected = true,
                iconRes = R.drawable.ic_lucide_sliders,
                reduceMotion = prefs.reduceMotion,
                onClick = { showAdvancedFilters = !showAdvancedFilters }
            )
            MishkatCapsuleButton(
                label = "المصنف: $selectedColName",
                selected = viewModel.searchFilterCollection != null,
                reduceMotion = prefs.reduceMotion,
                onClick = { showAdvancedFilters = true }
            )
            MishkatCapsuleButton(
                label = "الراوي",
                selected = viewModel.searchFilterNarrator.isNotBlank(),
                reduceMotion = prefs.reduceMotion,
                onClick = { showAdvancedFilters = true }
            )
            MishkatCapsuleButton(
                label = "القدسي",
                selected = viewModel.searchFilterQudsi,
                iconRes = R.drawable.ic_lucide_sparkles,
                reduceMotion = prefs.reduceMotion,
                onClick = {
                    viewModel.searchFilterQudsi = !viewModel.searchFilterQudsi
                    viewModel.refreshSearchFilters()
                }
            )
            MishkatCapsuleButton(
                label = "انتقال برقم",
                selected = false,
                iconRes = R.drawable.ic_lucide_book_open,
                reduceMotion = prefs.reduceMotion,
                modifier = Modifier.testTag("search_quick_jump_chip"),
                onClick = { showQuickJump = true }
            )
            MishkatCapsuleButton(
                label = "فهرس الرواة",
                selected = false,
                iconRes = R.drawable.ic_lucide_library,
                reduceMotion = prefs.reduceMotion,
                modifier = Modifier.testTag("search_narrators_chip"),
                onClick = { viewModel.openNarratorsScreen() }
            )
            MishkatCapsuleButton(
                label = "الموضوع",
                selected = viewModel.searchFilterTopicId != null,
                reduceMotion = prefs.reduceMotion,
                onClick = { showAdvancedFilters = true }
            )
        }

        // Live Autocomplete Suggestions while typing
        if (viewModel.searchQuery.length >= 2 && liveSuggestions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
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
                        iconRes = R.drawable.ic_lucide_search,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.onSearchQueryChanged(sug, saveHistory = true) }
                    )
                }
            }
        }

        // Spelling Correction Suggestion
        if (!suggestion.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("هل تقصد:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MishkatCapsuleButton(
                    label = suggestion,
                    selected = true,
                    iconRes = R.drawable.ic_lucide_search,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.applySpellingSuggestion(suggestion) }
                )
            }
        }

        // Advanced Filters Drawer
        AnimatedVisibility(
            visible = showAdvancedFilters,
            enter = if (reducedMotion) EnterTransition.None else expandVertically(tween(190, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeIn(tween(170, easing = androidx.compose.animation.core.FastOutSlowInEasing)),
            exit = if (reducedMotion) ExitTransition.None else shrinkVertically(tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeOut(tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        ) {
            MishkatCard(
                modifier = Modifier.padding(top = 10.dp),
                reduceMotion = reducedMotion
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
                                iconRes = R.drawable.ic_lucide_trash_2,
                                onClick = { viewModel.clearAllSearchFilters() }
                            )
                        }
                    }

                    // Sort order row
                    Text("ترتيب النتائج:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "relevance" to "الأكثر صلة",
                            "number" to "رقم الحديث",
                            "collection" to "المصنف"
                        ).forEach { (key, label) ->
                            MishkatCapsuleButton(
                                label = label,
                                selected = viewModel.searchSort == key,
                                reduceMotion = prefs.reduceMotion,
                                modifier = Modifier.testTag("search_sort_$key"),
                                onClick = {
                                    viewModel.searchSort = key
                                    viewModel.refreshSearchFilters()
                                }
                            )
                        }
                    }

                    // Grade row (exact categories matching hadith_grades.jsonl.gz)
                    Text("الدرجة:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    com.example.mishkat.ui.components.HadithGradeFilterChipsRow(
                        selectedFilterKey = viewModel.searchFilterGrade,
                        onSelectFilter = { selected ->
                            viewModel.searchFilterGrade = selected
                            viewModel.refreshSearchFilters()
                        }
                    )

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

                    // Narrator filter with clear label and high-contrast hint
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "الراوي:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = viewModel.searchFilterNarrator,
                            onValueChange = {
                                viewModel.searchFilterNarrator = it
                                viewModel.refreshSearchFilters(debounce = true)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_filter_narrator_input"),
                            label = { Text("اسم الراوي") },
                            placeholder = {
                                Text(
                                    text = "اكتب اسم الراوي، مثل: أبو هريرة...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedLabelColor = MaterialTheme.colorScheme.primary,
                                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                            ),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }

                    // Prominent Reset Filters button
                    OutlinedButton(
                        onClick = { viewModel.clearAllSearchFilters() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("search_reset_filters_btn")
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_refresh_cw),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "إعادة ضبط الفلاتر",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Search Within Results bar
        if (results.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            MishkatRoundedSearchBar(
                query = viewModel.withinResultsQuery,
                onQueryChange = { viewModel.onWithinQueryChanged(it) },
                placeholder = "تضييق البحث داخل النتائج الحالية..."
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Results Summary Bar
        if (viewModel.searchQuery.isNotBlank() && !isSearching && results.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "نتائج البحث (${totalMatches.toLocaleString()} • ${viewModel.searchDurationMs} مللي ثانية)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (results.size < totalMatches) {
                    Text(
                        text = "معروض ${results.size}",
                        style = MaterialTheme.typography.labelSmall,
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
                        items(4, key = { "search_skeleton_$it" }, contentType = { "skeleton" }) {
                            MishkatSkeletonCard()
                        }
                    }
                }
                viewModel.searchQuery.isBlank() && viewModel.searchFilterGrade.isNullOrBlank() -> {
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
                                Text(
                                    text = "عمليات بحث سابقة",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                MishkatTextIconButton(
                                    text = "مسح السجل",
                                    iconRes = R.drawable.ic_lucide_trash_2,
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
                                        iconRes = R.drawable.ic_lucide_history,
                                        reduceMotion = prefs.reduceMotion,
                                        onClick = { viewModel.onSearchQueryChanged(q, saveHistory = true) }
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .spotlightTarget(SpotlightKeys.SEARCH_SUGGESTIONS, 16f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "اقتراحات البحث الذكي:",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                                        iconRes = R.drawable.ic_lucide_search,
                                        reduceMotion = prefs.reduceMotion,
                                        onClick = { viewModel.onSearchQueryChanged(sample, saveHistory = true) }
                                    )
                                }
                            }
                        }
                    }
                }
                results.isEmpty() -> {
                    MishkatEmptyState(
                        icon = Icons.Rounded.SearchOff,
                        title = "لا توجد نتائج مطابقة لهذا الاستعلام",
                        subtitle = "لم نجد أحاديث مطابقة — جرّب إزالة بعض الفلاتر أو البحث بكلمة أعم.",
                        actionLabel = if (activeFiltersCount > 0 || viewModel.withinResultsQuery.isNotBlank()) "إزالة جميع الفلاتر" else "استعراض الموسوعة",
                        onAction = {
                            if (activeFiltersCount > 0 || viewModel.withinResultsQuery.isNotBlank()) {
                                viewModel.clearAllSearchFilters()
                            } else {
                                viewModel.navigateToTab("encyclopedia")
                            }
                        }
                    )
                }
                else -> {
                    val siblingList = remember(results) { results.map { it.hadith to it.collectionName } }
                    val entranceTracker = rememberStaggeredEntranceTracker(
                        scopeKey = "${viewModel.searchQuery}_${viewModel.searchSort}_${viewModel.searchFilterCollection}_${viewModel.searchScope}_${viewModel.searchFilterGrade}_${viewModel.searchFilterQudsi}"
                    )
                    LazyColumn(
                        state = resultsListState,
                        modifier = Modifier.fillMaxSize().testTag("search_results_list"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        itemsIndexed(
                            results,
                            key = { _, it -> it.hadith.uniqueId },
                            contentType = { _, _ -> "hadith_card" }
                        ) { idx, res ->
                            Box(
                                modifier = Modifier
                                    .then(if (reducedMotion) Modifier else Modifier.animateItem())
                                    .staggeredEntrance(
                                        key = res.hadith.uniqueId,
                                        index = idx,
                                        tracker = entranceTracker,
                                        reducedMotion = reducedMotion
                                    )
                            ) {
                                HadithCard(
                                    hadith = res.hadith,
                                    collectionName = res.collectionName,
                                    viewModel = viewModel,
                                    matchBadge = res.matchType,
                                    highlightQueryTerms = viewModel.highlightTokens,
                                    onOpenDetail = {
                                        viewModel.openHadithDetail(
                                            hadith = res.hadith,
                                            collectionName = res.collectionName,
                                            siblings = siblingList,
                                            highlightQueryTerms = viewModel.highlightTokens,
                                            sourceLabel = "نتائج البحث"
                                        )
                                    }
                                )
                            }
                        }
                        if (results.size < totalMatches) {
                            item(key = "search_load_more", contentType = "load_more") {
                                MishkatSecondaryButton(
                                    text = "عرض المزيد من النتائج (${totalMatches - results.size} متبقية)",
                                    iconRes = R.drawable.ic_lucide_chevron_down,
                                    pillShape = true,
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

    if (showQuickJump) {
        QuickJumpDialog(
            viewModel = viewModel,
            initialCollectionId = viewModel.searchFilterCollection,
            onDismiss = { showQuickJump = false }
        )
    }
}
