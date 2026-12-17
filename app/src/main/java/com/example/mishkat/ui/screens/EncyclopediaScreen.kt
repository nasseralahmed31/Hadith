package com.example.mishkat.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mishkat.data.model.EncyclopediaCategory
import com.example.mishkat.data.model.TopicItem
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun EncyclopediaScreen(viewModel: MainViewModel) {
    val categories = viewModel.encyclopediaCategories
    val topics = viewModel.topicsList
    val selectedCategory = viewModel.selectedCategory
    val selectedTopic = viewModel.selectedTopic
    val topicHadiths = viewModel.topicHadiths
    val isLoading = viewModel.isLoadingTopicHadiths
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current

    val navLevel = when {
        selectedTopic != null -> 2
        selectedCategory != null -> 1
        else -> 0
    }

    AnimatedContent(
        targetState = navLevel,
        transitionSpec = {
            if (prefs.reduceMotion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                fadeIn() togetherWith fadeOut()
            }
        },
        label = "EncyclopediaNav"
    ) { level ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            when (level) {
                0 -> {
                    // Level 0: Main Categories + Favorites + Last Visited Topic
                    MishkatSectionHeader(
                        title = "الموسوعة الحديثية الموضوعية",
                        subtitle = "تصنيف موضوعي هرمي بأعداد حقيقية من مجموع 47,159 نصاً"
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Last Visited Topic Banner
                    val lastTopic = topics.find { it.id == prefs.lastVisitedTopicId }
                    if (lastTopic != null) {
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
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = extColors.warmGoldAccent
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
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = null)
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Favorite Topics Strip
                    val favTopics = topics.filter { it.id in prefs.favoriteTopicIds }
                    if (favTopics.isNotEmpty()) {
                        Text(
                            text = "الموضوعات المفضلة",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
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
                                    iconRes = com.example.R.drawable.ic_lucide_heart_filled,
                                    reduceMotion = prefs.reduceMotion,
                                    onClick = { viewModel.selectTopic(t, fromOutside = true) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    if (categories.isEmpty()) {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(4) { MishkatSkeletonCard() }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize().testTag("encyclopedia_categories_grid")
                        ) {
                            items(categories, key = { it.id }) { cat ->
                                CategoryTile(
                                    category = cat,
                                    reduceMotion = prefs.reduceMotion
                                ) {
                                    viewModel.selectCategory(cat)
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
                            iconRes = com.example.R.drawable.ic_lucide_arrow_right,
                            onClick = { viewModel.selectCategory(null) }
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${cat.topics.size} موضوعات فرعية",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = cat.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "إجمالي النصوص الفريدة في هذا التصنيف: ${cat.totalUniqueCount.toLocaleString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize().testTag("encyclopedia_subtopics_list")
                    ) {
                        items(cat.topics, key = { it.id }) { t ->
                            val isFav = t.id in prefs.favoriteTopicIds
                            SubtopicRowCard(
                                topic = t,
                                isFavorite = isFav,
                                reduceMotion = prefs.reduceMotion,
                                onToggleFavorite = { viewModel.toggleFavoriteTopic(t.id) },
                                onClick = { viewModel.selectTopic(t) }
                            )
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
                            iconRes = com.example.R.drawable.ic_lucide_arrow_right,
                            onClick = { viewModel.selectTopic(null) }
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MishkatIconBoxButton(
                                iconRes = if (isFav) com.example.R.drawable.ic_lucide_heart_filled else com.example.R.drawable.ic_lucide_heart,
                                contentDescription = "تفضيل الموضوع",
                                selected = isFav,
                                activeTint = extColors.warmGoldAccent,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { viewModel.toggleFavoriteTopic(topic.id) }
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "${topicHadiths.size.toLocaleString()} / ${topic.hadithCount.toLocaleString()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Breadcrumb + Topic title
                    Text(
                        text = "الموسوعة › ${topic.category} › ${topic.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = topic.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (topic.desc.isNotBlank()) {
                        Text(
                            text = topic.desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Search within topic
                    OutlinedTextField(
                        value = viewModel.topicSearchQuery,
                        onValueChange = { viewModel.onTopicFilterChanged(query = it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("ابحث داخل أحاديث هذا الموضوع...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (viewModel.topicSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onTopicFilterChanged(query = "") }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "مسح")
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Collection filter inside topic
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
                                    items(3) { MishkatSkeletonCard() }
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
                                    items(topicHadiths, key = { it.hadith.uniqueId }) { item ->
                                        HadithCard(
                                            hadith = item.hadith,
                                            collectionName = item.collectionName,
                                            viewModel = viewModel,
                                            onOpenDetail = {
                                                viewModel.openHadithDetail(item.hadith, item.collectionName, siblings)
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

@Composable
private fun CategoryTile(
    category: EncyclopediaCategory,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val extColors = LocalMishkatColors.current
    MishkatCard(onClick = onClick, reduceMotion = reduceMotion) {
        Column(modifier = Modifier.padding(14.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = categoryIcon(category.id),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = category.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${category.topics.size} أبواب فرعية",
                style = MaterialTheme.typography.labelSmall,
                color = extColors.warmGoldAccent
            )
            Text(
                text = "${category.totalUniqueCount.toLocaleString()} نصاً فريداً",
                style = MaterialTheme.typography.bodySmall,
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
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = topicIcon(topic.icon),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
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
                iconRes = if (isFavorite) com.example.R.drawable.ic_lucide_heart_filled else com.example.R.drawable.ic_lucide_heart,
                contentDescription = "تفضيل",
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
