package com.example.mishkat.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.model.CollectionItem
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun HomeScreen(viewModel: MainViewModel) {
    val manifest = viewModel.manifest
    val progressList = viewModel.progressFlow.collectAsState().value
    val planStats = viewModel.readingPlanFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val daily = viewModel.dailyHadith
    val randomPair = viewModel.randomHadith
    val extColors = LocalMishkatColors.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("home_list"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        // 0. Top Identity & Settings Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "مِشكاة",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "مكتبة الحديث النبوي دون إنترنت",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MishkatIconBoxButton(
                        iconRes = R.drawable.ic_lucide_shuffle,
                        contentDescription = "حديث للتأمل",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("home_random_screen_btn"),
                        onClick = { viewModel.openRandomHadithScreen() }
                    )
                    MishkatIconBoxButton(
                        iconRes = R.drawable.ic_lucide_settings,
                        contentDescription = "الإعدادات",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("home_settings_btn"),
                        onClick = { viewModel.openSettingsScreen() }
                    )
                }
            }
        }

        // 1. Refined Islamic Identity Header Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF003626), Color(0xFF134E3A))
                        )
                    )
                    .padding(20.dp)
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_sparkles),
                            contentDescription = null,
                            tint = Color(0xFFEDC06A),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "من هدي النبوة نورٌ يُستضاء به",
                            color = Color(0xFFFFEFD7),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "المكتبة الحديثية الكاملة في متناول يدك",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "46,891 حديثاً نبوياً و268 ذكراً من حصن المسلم عبر 18 مصنفاً تعمل دون اتصال بالإنترنت.",
                        color = Color(0xFFD8EBE1),
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeroStatPill(
                            text = "${(manifest?.totalHadiths ?: 47159).toLocaleString()} نصاً"
                        )
                        HeroStatPill(
                            text = "${manifest?.collections?.size ?: 18} مصنفاً"
                        )
                        HeroStatPill(
                            text = "مكتبة بدون إنترنت"
                        )
                    }
                }
            }
        }

        // 2. Prominent Search Entry Bar (Rounded Pill)
        item {
            Surface(
                onClick = { viewModel.navigateToTab("search") },
                color = extColors.surfaceContainerLow,
                shape = CircleShape,
                border = BorderStroke(1.dp, extColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("home_search_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_search),
                        contentDescription = "بحث",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "ابحث في جميع الأحاديث، الرواة، والموضوعات...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = CircleShape
                    ) {
                        Text(
                            text = "بحث ذكي",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // 3. Quick Access Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MishkatCapsuleButton(
                    label = "الأحاديث القدسية",
                    selected = false,
                    iconRes = R.drawable.ic_lucide_sparkles,
                    reduceMotion = prefs.reduceMotion,
                    modifier = Modifier.testTag("home_qudsi_chip"),
                    onClick = { viewModel.openQudsiScreen() }
                )
                MishkatCapsuleButton(
                    label = "فهرس الرواة",
                    selected = false,
                    iconRes = R.drawable.ic_lucide_library,
                    reduceMotion = prefs.reduceMotion,
                    modifier = Modifier.testTag("home_narrators_chip"),
                    onClick = { viewModel.openNarratorsScreen() }
                )
                MishkatCapsuleButton(
                    label = "حديث للتأمل",
                    selected = false,
                    iconRes = R.drawable.ic_lucide_shuffle,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.openRandomHadithScreen() }
                )
                MishkatCapsuleButton(
                    label = "المصنفات",
                    selected = false,
                    iconRes = R.drawable.ic_lucide_library,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.navigateToTab("collections") }
                )
                MishkatCapsuleButton(
                    label = "الموسوعة",
                    selected = false,
                    iconRes = R.drawable.ic_lucide_book_open,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.navigateToTab("encyclopedia") }
                )
                MishkatCapsuleButton(
                    label = "حصن المسلم",
                    selected = false,
                    iconRes = R.drawable.ic_lucide_heart,
                    reduceMotion = prefs.reduceMotion,
                    onClick = {
                        val hisn = manifest?.collections?.find { it.id == "hisn" }
                        if (hisn != null) viewModel.openCollection(hisn)
                    }
                )
                MishkatCapsuleButton(
                    label = "مكتبتي",
                    selected = false,
                    iconRes = R.drawable.ic_lucide_bookmark,
                    reduceMotion = prefs.reduceMotion,
                    onClick = { viewModel.navigateToTab("saved") }
                )
            }
        }

        // 3.5 Reading Plan & Streak Tracker Card
        item {
            val todayKey = viewModel.extendedStorage.todayDateKey()
            val todayRead = planStats.effectiveTodayCount(todayKey)
            val goal = prefs.dailyGoalTarget.coerceAtLeast(1)
            val streak = viewModel.extendedStorage.getEffectiveStreak()
            val ratio = (todayRead.toFloat() / goal.toFloat()).coerceIn(0f, 1f)

            MishkatCard(
                onClick = { viewModel.openSettingsScreen() },
                reduceMotion = prefs.reduceMotion,
                modifier = Modifier.testTag("home_reading_plan_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "خطة القراءة اليومية",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (todayRead >= goal) {
                                    "أتممت وردك اليوم ($todayRead / $goal أحاديث)"
                                } else {
                                    "قرأت $todayRead من $goal أحاديث اليوم"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "سلسلة $streak ${if (streak == 1) "يوم" else "أيام"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = extColors.surfaceContainer
                    )
                    Text(
                        text = "إجمالي المقروء: ${planStats.totalReadCount.toLocaleString()} حديثاً · اضغط لتعديل الهدف",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 4. Continue Last Reading Card (if available)
        val latestProgress = progressList.firstOrNull()
        if (latestProgress != null) {
            item {
                MishkatCard(
                    onClick = { viewModel.resumeReading(latestProgress) },
                    reduceMotion = prefs.reduceMotion
                ) {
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
                                    imageVector = Icons.Rounded.HistoryEdu,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "متابعة آخر قراءة",
                                style = MaterialTheme.typography.labelSmall,
                                color = extColors.warmGoldAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${latestProgress.collectionName} · ${latestProgress.bookName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "الصفحة ${latestProgress.pageIndex + 1}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                            contentDescription = "استئناف",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 5. «حديث عشوائي» (Random Hadith Section + Fullscreen Meditation Entry)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MishkatSectionHeader(
                    title = "حديث عشوائي",
                    subtitle = "اختيار فوري من كامل المكتبة دون تكرار متتالٍ",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MishkatIconBoxButton(
                                iconRes = R.drawable.ic_lucide_book_open,
                                contentDescription = "صفحة التأمل",
                                circular = true,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { viewModel.openRandomHadithScreen() }
                            )
                            MishkatPrimaryButton(
                                text = if (viewModel.isLoadingRandomHadith) "جارٍ الاختيار..." else "حديث عشوائي",
                                iconRes = R.drawable.ic_lucide_shuffle,
                                enabled = !viewModel.isLoadingRandomHadith,
                                pillShape = true,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { viewModel.pickNextRandomHadith() },
                                modifier = Modifier.testTag("random_hadith_btn")
                            )
                        }
                    }
                )

                if (randomPair != null) {
                    AnimatedContent(
                        targetState = randomPair,
                        transitionSpec = {
                            if (prefs.reduceMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                fadeIn() togetherWith fadeOut()
                            }
                        },
                        label = "RandomHadithSwap"
                    ) { currentRandom ->
                        HadithCard(
                            hadith = currentRandom.first,
                            collectionName = currentRandom.second,
                            viewModel = viewModel,
                            matchBadge = "عشوائي",
                            onOpenDetail = {
                                viewModel.openHadithDetail(currentRandom.first, currentRandom.second)
                            }
                        )
                    }
                } else {
                    MishkatSkeletonCard()
                }
            }
        }

        // 6. Daily Hadith Section
        if (daily != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MishkatSectionHeader(
                        title = "حديث اليوم",
                        subtitle = daily.second
                    )
                    HadithCard(
                        hadith = daily.first,
                        collectionName = daily.second,
                        viewModel = viewModel,
                        matchBadge = "ورد اليوم",
                        onOpenDetail = {
                            viewModel.openHadithDetail(daily.first, daily.second)
                        }
                    )
                }
            }
        }

        // 7. Collections Grid Header
        item {
            MishkatSectionHeader(
                title = "المصنفات والمجموعات (${manifest?.collections?.size ?: 18})",
                subtitle = "المكتبة الكاملة المعتمدة",
                trailing = {
                    MishkatTextIconButton(
                        text = "عرض الكل",
                        iconRes = R.drawable.ic_lucide_chevron_left,
                        onClick = { viewModel.navigateToTab("collections") }
                    )
                }
            )
        }

        // 8. Collections Grid (2 columns, uniform bordered cards)
        if (viewModel.isLoadingManifest) {
            items(3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MishkatSkeletonCard(modifier = Modifier.weight(1f))
                    MishkatSkeletonCard(modifier = Modifier.weight(1f))
                }
            }
        } else if (viewModel.manifestError != null) {
            item {
                MishkatEmptyState(
                    icon = Icons.Rounded.CloudOff,
                    title = "تعذّر تحميل المصنفات",
                    subtitle = viewModel.manifestError!!,
                    actionLabel = "إعادة المحاولة",
                    onAction = { viewModel.loadManifest() }
                )
            }
        } else if (manifest != null) {
            val chunked = manifest.collections.chunked(2)
            itemsIndexed(chunked) { rowIndex, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEachIndexed { colIndex, c ->
                        val index = rowIndex * 2 + colIndex + 1
                        Box(modifier = Modifier.weight(1f)) {
                            CollectionTile(
                                index = index,
                                collection = c,
                                reduceMotion = prefs.reduceMotion
                            ) {
                                viewModel.openCollection(c)
                            }
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatPill(text: String) {
    Surface(
        color = Color(0x26FFFFFF),
        shape = CircleShape,
        border = BorderStroke(1.dp, Color(0x33FFFFFF))
    ) {
        Text(
            text = text,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun CollectionTile(
    index: Int,
    collection: CollectionItem,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val extColors = LocalMishkatColors.current
    MishkatCard(
        onClick = onClick,
        reduceMotion = reduceMotion,
        modifier = Modifier.testTag("collection_tile_${collection.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = CircleShape
                ) {
                    Text(
                        text = if (collection.id == "qudsi40") "قدسي" else if (collection.id == "hisn") "أذكار" else "مصنف $index",
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Icon(
                    painter = painterResource(id = R.drawable.ic_lucide_book_open),
                    contentDescription = null,
                    tint = extColors.warmGoldAccent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = collection.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${collection.hadithCount.toLocaleString()} نصاً · ${collection.bookCount} باباً",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun Int.toLocaleString(): String = "%,d".format(this)
