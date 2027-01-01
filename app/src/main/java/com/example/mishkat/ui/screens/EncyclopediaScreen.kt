package com.example.mishkat.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.data.model.EncyclopediaCategory
import com.example.mishkat.data.model.TopicItem
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import androidx.compose.foundation.lazy.rememberLazyListState
import com.example.mishkat.ui.components.spotlight.LocalSpotlightController
import com.example.mishkat.ui.components.spotlight.SpotlightKeys
import com.example.mishkat.ui.components.spotlight.spotlightTarget
import com.example.mishkat.ui.theme.LocalMishkatColors
import kotlin.math.roundToInt

@Composable
fun EncyclopediaScreen(viewModel: MainViewModel) {
    val categories = viewModel.encyclopediaCategories
    val topics = viewModel.topicsList
    val selectedCategory = viewModel.selectedCategory
    val selectedTopic = viewModel.selectedTopic
    val topicHadiths = viewModel.topicHadiths
    val isLoading = viewModel.isLoadingTopicHadiths
    val prefs = viewModel.prefsFlow.collectAsState().value
    val reducedMotion = LocalReducedMotion.current || prefs.reduceMotion
    val extColors = LocalMishkatColors.current

    val navLevel = when {
        selectedTopic != null -> 2
        selectedCategory != null -> 1
        else -> 0
    }
    val headerState = rememberCollapsibleHeaderState(maxCollapseDp = 64.dp)
    LaunchedEffect(navLevel, viewModel.encyclopediaHubTab) {
        headerState.reset()
    }
    val collapseFraction = if (reducedMotion) 0f else headerState.collapseFraction

    AnimatedContent(
        targetState = navLevel,
        transitionSpec = {
            if (prefs.reduceMotion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                fadeIn(androidx.compose.animation.core.tween(185, easing = androidx.compose.animation.core.FastOutSlowInEasing)) togetherWith
                    fadeOut(androidx.compose.animation.core.tween(150, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            }
        },
        label = "EncyclopediaNav"
    ) { level ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (level == 0 && !reducedMotion) {
                        Modifier.nestedScroll(headerState.nestedScrollConnection)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            when (level) {
                0 -> {
                    val hubTab = viewModel.encyclopediaHubTab
                    Text(
                        text = if (hubTab == 0) "الموسوعة الحديثية" else "الموسوعة الحديثية الموضوعية",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.graphicsLayer {
                            val s = 1f - (collapseFraction * 0.12f)
                            scaleX = s
                            scaleY = s
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                        }
                    )
                    Text(
                        text = if (hubTab == 0) {
                            "جميع المصنفات والكتب المعتمدة متاحة كاملة دون إنترنت"
                        } else {
                            "تصفح الأحاديث مصنفةً حسب الموضوعات والأبواب"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val collapsedH = (placeable.height * (1f - collapseFraction)).roundToInt().coerceAtLeast(0)
                                layout(placeable.width, collapsedH) {
                                    if (collapsedH > 0) {
                                        placeable.placeRelative(0, collapsedH - placeable.height)
                                    }
                                }
                            }
                            .graphicsLayer {
                                alpha = (1f - collapseFraction * 1.4f).coerceIn(0f, 1f)
                            }
                    )
                    Spacer(modifier = Modifier.height((12f * (1f - collapseFraction * 0.5f)).dp))

                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .spotlightTarget(SpotlightKeys.ENC_MODE_TOGGLE, 16f)
                    ) {
                        val labels = listOf(
                            "المصنفات (${viewModel.manifest?.collections?.size ?: 18})",
                            "الموضوعات"
                        )
                        labels.forEachIndexed { index, label ->
                            SegmentedButton(
                                selected = hubTab == index,
                                onClick = { viewModel.encyclopediaHubTab = index },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag(if (index == 0) "encyclopedia_tab_collections" else "encyclopedia_tab_topics")
                            ) {
                                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (hubTab == 0) {
                        val gradeStats = viewModel.gradeStatsFlow.collectAsState().value
                        CollectionsScreen(
                            viewModel = viewModel,
                            embedded = true,
                            headerContent = {
                                EncyclopediaStatsCard(
                                    stats = gradeStats,
                                    fallbackManifestTotal = viewModel.manifest?.totalHadiths ?: 47159,
                                    onSelectFilter = { filterKey -> viewModel.openSearchWithGradeFilter(filterKey) },
                                    modifier = Modifier.spotlightTarget(SpotlightKeys.ENC_STATS, 20f)
                                )
                            }
                        )
                    } else {
                        // Topic Search Input (Rounded Pill)
                        MishkatRoundedSearchBar(
                            query = viewModel.encyclopediaSearchQuery,
                            onQueryChange = { viewModel.encyclopediaSearchQuery = it },
                            placeholder = "ابحث داخل الموضوعات...",
                            modifier = Modifier.spotlightTarget(SpotlightKeys.ENC_TOPIC_SEARCH_LAST, 18f),
                            inputModifier = Modifier.testTag("encyclopedia_search_input")
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                    if (categories.isEmpty()) {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(4, key = { "enc_skel_$it" }, contentType = { "skeleton" }) {
                                MishkatSkeletonCard()
                            }
                        }
                    } else {
                        val queryNorm = ArabicNormalizer.normalize(viewModel.encyclopediaSearchQuery)
                        val filteredTopics = remember(topics, queryNorm) {
                            if (queryNorm.isBlank()) emptyList()
                            else topics.filter {
                                ArabicNormalizer.normalize(it.title).contains(queryNorm) ||
                                    ArabicNormalizer.normalize(it.category).contains(queryNorm) ||
                                    ArabicNormalizer.normalize(it.desc).contains(queryNorm)
                            }
                        }

                        val filteredCategories = remember(categories, queryNorm) {
                            if (queryNorm.isBlank()) categories
                            else categories.filter { cat ->
                                ArabicNormalizer.normalize(cat.title).contains(queryNorm) ||
                                    cat.topics.any { ArabicNormalizer.normalize(it.title).contains(queryNorm) }
                            }
                        }

                        val featuredCategory = categories.find { it.id == "akhlaq_cat" } ?: categories.firstOrNull()

                        val lastTopic = topics.find { it.id == prefs.lastVisitedTopicId }
                        val favTopics = topics.filter { it.id in prefs.favoriteTopicIds }
                        val categoryGridIndex = (if (lastTopic != null && queryNorm.isBlank()) 1 else 0) +
                            (if (favTopics.isNotEmpty() && queryNorm.isBlank()) 1 else 0)

                        val topicListState = rememberLazyListState()
                        val spotlight = LocalSpotlightController.current
                        LaunchedEffect(spotlight?.currentStep?.key, spotlight?.scrollRequestToken, categoryGridIndex) {
                            val totalItems = topicListState.layoutInfo.totalItemsCount
                            if (totalItems <= 0) return@LaunchedEffect
                            val targetIdx = when (spotlight?.currentStep?.key) {
                                SpotlightKeys.ENC_TOPIC_SEARCH_LAST -> 0
                                SpotlightKeys.ENC_TOPIC_GRID -> categoryGridIndex.coerceIn(0, totalItems - 1)
                                else -> null
                            }
                            if (targetIdx != null) {
                                if (reducedMotion) {
                                    topicListState.scrollToItem(targetIdx)
                                } else {
                                    topicListState.animateScrollToItem(targetIdx)
                                }
                                withFrameNanos { }
                                withFrameNanos { }
                                kotlinx.coroutines.delay(40L)
                                withFrameNanos { }
                            }
                        }

                        LazyColumn(
                            state = topicListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("encyclopedia_categories_grid"),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(bottom = if (spotlight?.isActive == true) 180.dp else 24.dp)
                        ) {
                            // Last Visited Topic Banner
                            if (lastTopic != null && queryNorm.isBlank()) {
                                item(key = "enc_last_topic", contentType = "last_topic") {
                                    MishkatCard(
                                        onClick = { viewModel.selectTopic(lastTopic, fromOutside = true) },
                                        reduceMotion = prefs.reduceMotion
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_lucide_history),
                                                contentDescription = null,
                                                tint = extColors.warmGoldAccent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "آخر موضوع تمت زيارته",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = extColors.warmGoldAccent
                                                )
                                                Text(
                                                    text = "${lastTopic.category} · ${lastTopic.title} (${lastTopic.hadithCount.toLocaleString()})",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Favorite Topics Strip
                            if (favTopics.isNotEmpty() && queryNorm.isBlank()) {
                                item(key = "enc_fav_topics", contentType = "fav_topics") {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "الموضوعات المفضلة",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            favTopics.forEach { t ->
                                                MishkatCapsuleButton(
                                                    label = "${t.title} (${t.hadithCount})",
                                                    selected = false,
                                                    iconRes = R.drawable.ic_lucide_heart_filled,
                                                    reduceMotion = prefs.reduceMotion,
                                                    onClick = { viewModel.selectTopic(t, fromOutside = true) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 2-Column Main Category Cards (anchored tightly as a unified spotlight target)
                            val chunkedCats = filteredCategories.chunked(2)
                            if (chunkedCats.isNotEmpty()) {
                                item(key = "topic_category_grid", contentType = "category_grid") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .spotlightTarget(SpotlightKeys.ENC_TOPIC_GRID, 18f),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        chunkedCats.forEachIndexed { rowIdx, pair ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                pair.forEachIndexed { colIdx, cat ->
                                                    val usePrimary = ((rowIdx * 2 + colIdx) % 4) < 2
                                                    Box(modifier = Modifier.weight(1f)) {
                                                        CategoryTile(
                                                            category = cat,
                                                            usePrimaryIcon = usePrimary,
                                                            reduceMotion = prefs.reduceMotion
                                                        ) {
                                                            viewModel.selectCategory(cat)
                                                        }
                                                    }
                                                }
                                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            // Matching Subtopics (when searching) OR Expanded Featured Subtopics Grouped List
                            val previewTopics = if (queryNorm.isNotBlank()) filteredTopics else featuredCategory?.topics.orEmpty()
                            if (previewTopics.isNotEmpty()) {
                                item(key = "enc_subtopics_preview", contentType = "subtopics_preview") {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = if (queryNorm.isNotBlank()) {
                                                "الموضوعات الفرعية المطابقة (${filteredTopics.size})"
                                            } else {
                                                "موضوعات فرعية: ${featuredCategory?.title.orEmpty()}"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Surface(
                                            color = extColors.surfaceContainerLow,
                                            shape = RoundedCornerShape(18.dp),
                                            border = BorderStroke(1.dp, extColors.cardBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column {
                                                previewTopics.forEachIndexed { idx, topic ->
                                                    if (idx > 0) {
                                                        HorizontalDivider(color = extColors.cardBorder)
                                                    }
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 52.dp)
                                                            .clickable { viewModel.selectTopic(topic, fromOutside = true) }
                                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = topic.title,
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Text(
                                                            text = "${topic.hadithCount.toLocaleString()} حديثاً",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (queryNorm.isNotBlank() && filteredCategories.isEmpty()) {
                                item(key = "enc_empty", contentType = "empty") {
                                    MishkatEmptyState(
                                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                                        title = "لا توجد موضوعات مطابقة",
                                        subtitle = "جرّب البحث بكلمة أخرى أو امسح مربع البحث.",
                                        actionLabel = "مسح البحث",
                                        onAction = { viewModel.encyclopediaSearchQuery = "" }
                                    )
                                }
                            }
                        }
                    }
                    }
                }

                1 -> {
                    // Level 1: Subtopics inside Main Category
                    val cat = selectedCategory ?: return@AnimatedContent
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MishkatTextIconButton(
                            text = "الموسوعة الرئيسية",
                            iconRes = R.drawable.ic_lucide_arrow_right,
                            onClick = { viewModel.selectCategory(null) }
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "${cat.topics.size} موضوعات فرعية",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = cat.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "إجمالي النصوص الفريدة في هذا التصنيف: ${cat.totalUniqueCount.toLocaleString()}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize().testTag("encyclopedia_subtopics_list"),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(cat.topics, key = { it.id }, contentType = { "subtopic_row" }) { t ->
                            val isFav = t.id in prefs.favoriteTopicIds
                            Box(modifier = if (reducedMotion) Modifier else Modifier.animateItem()) {
                                SubtopicRowCard(
                                    topic = t,
                                    isFavorite = isFav,
                                    reduceMotion = reducedMotion,
                                    onToggleFavorite = { viewModel.toggleFavoriteTopic(t.id) },
                                    onClick = { viewModel.selectTopic(t) }
                                )
                            }
                        }
                    }
                }

                2 -> {
                    // Level 2: Topic Hadiths with search-in-topic & collection filter
                    val topic = selectedTopic ?: return@AnimatedContent
                    val isFav = topic.id in prefs.favoriteTopicIds

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MishkatTextIconButton(
                            text = selectedCategory?.title ?: "التصنيف",
                            iconRes = R.drawable.ic_lucide_arrow_right,
                            onClick = { viewModel.selectTopic(null) }
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MishkatIconBoxButton(
                                iconRes = if (isFav) R.drawable.ic_lucide_heart_filled else R.drawable.ic_lucide_heart,
                                contentDescription = "تفضيل الموضوع",
                                circular = true,
                                selected = isFav,
                                activeTint = extColors.warmGoldAccent,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { viewModel.toggleFavoriteTopic(topic.id) }
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "${topicHadiths.size.toLocaleString()} / ${topic.hadithCount.toLocaleString()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "الموسوعة › ${topic.category} › ${topic.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = topic.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (topic.desc.isNotBlank()) {
                        Text(
                            text = topic.desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    MishkatRoundedSearchBar(
                        query = viewModel.topicSearchQuery,
                        onQueryChange = { viewModel.onTopicFilterChanged(query = it) },
                        placeholder = "ابحث داخل أحاديث هذا الموضوع..."
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    val manifestCols = viewModel.manifest?.collections.orEmpty()
                    if (manifestCols.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MishkatCapsuleButton(
                                label = "جميع المصنفات",
                                selected = viewModel.topicCollectionFilter == null,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { viewModel.onTopicFilterChanged(collectionId = null) }
                            )
                            manifestCols.forEach { col ->
                                MishkatCapsuleButton(
                                    label = col.displayName,
                                    selected = viewModel.topicCollectionFilter == col.id,
                                    reduceMotion = prefs.reduceMotion,
                                    onClick = {
                                        val next = if (viewModel.topicCollectionFilter == col.id) null else col.id
                                        viewModel.onTopicFilterChanged(collectionId = next)
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            isLoading -> {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(3, key = { "enc_topic_skel_$it" }, contentType = { "skeleton" }) {
                                        MishkatSkeletonCard()
                                    }
                                }
                            }
                            topicHadiths.isEmpty() -> {
                                MishkatEmptyState(
                                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                                    title = "لا توجد أحاديث مطابقة داخل هذا الموضوع",
                                    subtitle = "جرّب إزالة التصفية أو تعديل كلمة البحث داخل الموضوع.",
                                    actionLabel = if (viewModel.topicCollectionFilter != null || viewModel.topicSearchQuery.isNotBlank()) "عرض كل أحاديث الموضوع" else null,
                                    onAction = { viewModel.onTopicFilterChanged(query = "", collectionId = null) }
                                )
                            }
                            else -> {
                                val siblings = remember(topicHadiths) {
                                    topicHadiths.map { it.hadith to it.collectionName }
                                }
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize().testTag("topic_hadiths_list"),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    contentPadding = PaddingValues(bottom = 16.dp)
                                ) {
                                    items(topicHadiths, key = { it.hadith.uniqueId }, contentType = { "hadith_card" }) { item ->
                                        Box(modifier = if (reducedMotion) Modifier else Modifier.animateItem()) {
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
            }
        }
    }
}

@Composable
private fun CategoryTile(
    category: EncyclopediaCategory,
    usePrimaryIcon: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    MishkatCard(onClick = onClick, reduceMotion = reduceMotion, cornerRadius = 18.dp) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = if (usePrimaryIcon) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = categoryIcon(category.id),
                        contentDescription = null,
                        tint = if (usePrimaryIcon) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Text(
                text = category.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${category.totalUniqueCount.toLocaleString()} نصاً • ${category.topics.size} فروع",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SubtopicRowCard(
    topic: TopicItem,
    isFavorite: Boolean,
    reduceMotion: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    val extColors = LocalMishkatColors.current
    MishkatCard(onClick = onClick, reduceMotion = reduceMotion) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = topicIcon(topic.icon),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = topic.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (topic.desc.isNotBlank()) {
                    Text(
                        text = topic.desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${topic.hadithCount.toLocaleString()} حديثاً مرتبطاً",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            MishkatIconBoxButton(
                iconRes = if (isFavorite) R.drawable.ic_lucide_heart_filled else R.drawable.ic_lucide_heart,
                contentDescription = "تفضيل",
                circular = true,
                selected = isFavorite,
                activeTint = extColors.warmGoldAccent,
                reduceMotion = reduceMotion,
                onClick = onToggleFavorite
            )
        }
    }
}

private fun categoryIcon(catId: String): ImageVector = when (catId) {
    "aqeedah" -> Icons.Rounded.Shield
    "qudsi_cat" -> Icons.Rounded.AutoAwesome
    "ibadat" -> Icons.Rounded.Mosque
    "adhkar" -> Icons.Rounded.Spa
    "akhlaq_cat" -> Icons.Rounded.Diversity3
    "muamalat_cat" -> Icons.Rounded.AccountBalance
    "ilm_cat" -> Icons.Rounded.School
    else -> Icons.Rounded.Category
}

private fun topicIcon(iconName: String): ImageVector = when (iconName) {
    "shield" -> Icons.Rounded.Shield
    "wb_sunny" -> Icons.Rounded.WbSunny
    "warning" -> Icons.Rounded.WarningAmber
    "auto_awesome" -> Icons.Rounded.AutoAwesome
    "water_drop" -> Icons.Rounded.WaterDrop
    "mosque" -> Icons.Rounded.Mosque
    "volunteer_activism" -> Icons.Rounded.VolunteerActivism
    "nights_stay" -> Icons.Rounded.NightsStay
    "explore" -> Icons.Rounded.Explore
    "spa" -> Icons.Rounded.Spa
    "favorite" -> Icons.Rounded.Favorite
    "star" -> Icons.Rounded.Star
    "diversity_3" -> Icons.Rounded.Diversity3
    "account_balance" -> Icons.Rounded.AccountBalance
    "family_restroom" -> Icons.Rounded.FamilyRestroom
    "menu_book" -> Icons.AutoMirrored.Rounded.MenuBook
    "school" -> Icons.Rounded.School
    else -> Icons.Rounded.Topic
}
