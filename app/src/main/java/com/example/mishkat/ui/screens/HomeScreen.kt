package com.example.mishkat.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.grades.HadithGradeCategory
import com.example.mishkat.data.grades.HadithGradeEntry
import com.example.mishkat.data.grades.HadithGradeFilters
import com.example.mishkat.data.model.CollectionItem
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.SearchEngine
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import androidx.compose.foundation.lazy.rememberLazyListState
import com.example.mishkat.ui.components.spotlight.LocalSpotlightController
import com.example.mishkat.ui.components.spotlight.SpotlightKeys
import com.example.mishkat.ui.components.spotlight.spotlightTarget
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily
import com.google.gson.Gson

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(viewModel: MainViewModel) {
    val manifest = viewModel.manifest
    val progressList = viewModel.progressFlow.collectAsState().value
    val historyItems = viewModel.historyFlow.collectAsState().value
    val savedItems = viewModel.savedHadithsFlow.collectAsState().value
    val bookmarks = viewModel.bookmarkFlow.collectAsState().value
    val notes = viewModel.notesFlow.collectAsState().value
    val planStats = viewModel.readingPlanFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val reducedMotion = LocalReducedMotion.current || prefs.reduceMotion
    val daily = viewModel.dailyHadith
    val randomPair = viewModel.randomHadith
    val gradesMap = viewModel.gradesMapFlow.collectAsState().value
    var activeRandomGradeDialog by remember { mutableStateOf<HadithGradeEntry?>(null) }
    val extColors = LocalMishkatColors.current
    val readingFont = LocalReadingFontFamily.current
    val gson = remember { Gson() }

    val latestProgress = progressList.firstOrNull()
    val lastPosition = viewModel.lastReadingPositionFlow.collectAsState().value
    val recentViewedPairs = remember(historyItems) {
        historyItems.take(2).mapNotNull { rec ->
            try {
                val h = gson.fromJson(rec.hadithJson, Hadith::class.java)
                if (h != null) h to rec.collectionName else null
            } catch (_: Exception) {
                null
            }
        }
    }
    val hasContinueData = lastPosition != null || latestProgress != null || recentViewedPairs.isNotEmpty()

    val latestSavedPair = remember(savedItems) {
        savedItems.firstOrNull()?.let { rec ->
            try {
                val h = gson.fromJson(rec.hadithJson, Hadith::class.java)
                if (h != null) h to rec.collectionName else null
            } catch (_: Exception) {
                null
            }
        }
    }

    val snippetStyle = MaterialTheme.typography.bodyMedium.copy(
        fontFamily = readingFont,
        fontSize = 14.sp,
        lineHeight = 22.sp
    )

    val homeListState = rememberLazyListState()
    val spotlightCtrl = LocalSpotlightController.current
    val activeSpotlightKey = spotlightCtrl?.currentStep?.key
    val scrollToken = spotlightCtrl?.scrollRequestToken ?: 0

    LaunchedEffect(activeSpotlightKey, scrollToken, hasContinueData, daily) {
        val totalItems = homeListState.layoutInfo.totalItemsCount
        if (totalItems <= 0) return@LaunchedEffect
        val continueOffset = if (hasContinueData) 1 else 0
        val dailyOffset = if (daily != null) 1 else 0
        val targetItemIdx = when (activeSpotlightKey) {
            SpotlightKeys.HOME_SEARCH_HERO -> 1
            SpotlightKeys.HOME_CONTINUE -> if (hasContinueData) 2 else null
            SpotlightKeys.HOME_WIRD -> 2 + continueOffset
            SpotlightKeys.HOME_DAILY_HADITH -> if (daily != null) 3 + continueOffset else null
            SpotlightKeys.HOME_QUICK_ENCYCLOPEDIA -> 3 + continueOffset + dailyOffset
            SpotlightKeys.HOME_SAVED_SUMMARY -> 4 + continueOffset + dailyOffset
            else -> null
        }
        if (targetItemIdx != null) {
            val safeIdx = targetItemIdx.coerceIn(0, totalItems - 1)
            if (reducedMotion) {
                homeListState.scrollToItem(safeIdx)
            } else {
                homeListState.animateScrollToItem(safeIdx)
            }
            withFrameNanos { }
            withFrameNanos { }
            kotlinx.coroutines.delay(40L)
            withFrameNanos { }
        }
    }

    LazyColumn(
        state = homeListState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("home_list"),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = if (spotlightCtrl?.isActive == true) 180.dp else 28.dp)
    ) {
        // 0. Compact Identity & Settings Header
        item(key = "home_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.mishkat_logo_foreground),
                        contentDescription = "شعار مِشكاة",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .testTag("home_brand_logo")
                    )
                    Column {
                        Text(
                            text = "مِشكاة",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "موسوعة الحديث النبوي دون إنترنت",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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

        // 1. HERO: البحث الحديثي (Primary Action)
        item(key = "home_search_hero", contentType = "hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .spotlightTarget(SpotlightKeys.HOME_SEARCH_HERO, 24f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF003626), Color(0xFF134E3A))
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_sparkles),
                                contentDescription = null,
                                tint = Color(0xFFEDC06A),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "البحث الحديثي",
                                color = Color(0xFFFFEFD7),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            color = Color(0x26FFFFFF),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color(0x33FFFFFF))
                        ) {
                            Text(
                                text = "${(manifest?.totalHadiths ?: 47159).toLocaleString()} نصاً",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Prominent Search Bar Entry
                    Surface(
                        onClick = { viewModel.openSearchWithScope("all", openAdvanced = false) },
                        color = extColors.surfaceBright,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color(0x40FFFFFF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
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
                                modifier = Modifier.size(21.dp)
                            )
                            Text(
                                text = "ابحث في المتن أو الراوي أو الإسناد...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Quick Search Scopes & Advanced Search Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeroScopePill(
                            label = "في المتن",
                            testTag = "home_scope_matn",
                            onClick = { viewModel.openSearchWithScope("matn") }
                        )
                        HeroScopePill(
                            label = "في الراوي",
                            testTag = "home_scope_narrator",
                            onClick = { viewModel.openSearchWithScope("narrator") }
                        )
                        HeroScopePill(
                            label = "في السند",
                            testTag = "home_scope_isnad",
                            onClick = { viewModel.openSearchWithScope("isnad") }
                        )
                        HeroScopePill(
                            label = "بحث متقدم",
                            iconRes = R.drawable.ic_lucide_sliders,
                            testTag = "home_scope_advanced",
                            onClick = { viewModel.openSearchWithScope("all", openAdvanced = true) }
                        )
                    }
                }
            }
        }

        // 2. CONDITIONAL: متابعة القراءة والتصفح (Hidden if no prior data)
        if (hasContinueData) {
            item(key = "home_continue", contentType = "continue_section") {
                val todayKey = viewModel.extendedStorage.todayDateKey()
                val todayRead = planStats.effectiveTodayCount(todayKey)
                val goal = prefs.dailyGoalTarget.coerceAtLeast(1)
                val streak = viewModel.extendedStorage.getEffectiveStreak()

                Column(
                    modifier = Modifier
                        .spotlightTarget(SpotlightKeys.HOME_CONTINUE, 20f)
                        .testTag("home_continue_section"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "متابعة القراءة والتصفح",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        if (planStats.totalReadCount > 0) {
                            Text(
                                text = "ورد اليوم: $todayRead/$goal · سلسلة $streak",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (lastPosition != null || latestProgress != null) {
                        MishkatCard(
                            onClick = { viewModel.resumeLastReadingPosition() },
                            reduceMotion = prefs.reduceMotion,
                            cornerRadius = 18.dp,
                            modifier = Modifier.testTag("home_resume_book_card")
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
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.HistoryEdu,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "متابعة القراءة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extColors.warmGoldAccent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val titleLine = if (lastPosition != null) {
                                        listOfNotNull(
                                            lastPosition.collectionName,
                                            lastPosition.bookName.takeIf { it.isNotBlank() }
                                        ).joinToString(" · ")
                                    } else {
                                        "${latestProgress!!.collectionName} · ${latestProgress.bookName}"
                                    }
                                    Text(
                                        text = titleLine,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (lastPosition != null) "استئناف من موضع توقفك الأخير" else "الصفحة ${latestProgress!!.pageIndex + 1}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                                    contentDescription = "استئناف",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (recentViewedPairs.isNotEmpty()) {
                        Surface(
                            color = extColors.surfaceContainerLow,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, extColors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                recentViewedPairs.forEachIndexed { idx, (hadith, colName) ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            color = extColors.cardBorder,
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        )
                                    }
                                    val preview = remember(hadith.uniqueId, prefs.showTashkeel) {
                                        if (prefs.showTashkeel) hadith.fullText
                                        else ArabicNormalizer.stripTashkeelForDisplay(hadith.fullText)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                viewModel.openHadithDetail(
                                                    hadith = hadith,
                                                    collectionName = colName,
                                                    siblings = recentViewedPairs
                                                )
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_lucide_history),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = colName + (hadith.displayNumber?.let { " · #$it" } ?: ""),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = preview,
                                                style = snippetStyle,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                                            contentDescription = "فتح",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2.5 Wirdi Hadithi Daily Reading Progress Entry
        item(key = "home_wird_entry", contentType = "wird_card") {
            val wirdConfig = viewModel.wirdConfigFlow.collectAsState().value
            val wirdSession = viewModel.wirdSessionFlow.collectAsState().value
            val todayKey = viewModel.wirdStorage.todayDateKey()
            val wirdTarget = wirdConfig.dailyTarget.coerceAtLeast(1)
            val wirdDone = wirdSession.completedCountFor(todayKey)
            val wirdRemaining = wirdSession.remainingCountFor(todayKey, wirdTarget)
            val wirdRatio = wirdSession.progressFractionFor(todayKey, wirdTarget)
            val wirdPercent = (wirdRatio * 100f).toInt().coerceIn(0, 100)
            val wirdStats = viewModel.wirdStatsSummary
            val goalFinished = wirdDone >= wirdTarget

            MishkatCard(
                onClick = { viewModel.openWirdScreen("overview") },
                reduceMotion = prefs.reduceMotion,
                cornerRadius = 20.dp,
                containerColor = if (goalFinished) extColors.gradeSahihBg.copy(alpha = 0.45f) else extColors.surfaceContainerLow,
                modifier = Modifier
                    .spotlightTarget(SpotlightKeys.HOME_WIRD, 20f)
                    .testTag("home_wird_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_lucide_book_open),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "وِردي الحديثي",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (goalFinished) {
                                        "أتممت ورد اليوم ($wirdDone / $wirdTarget)"
                                    } else {
                                        "قرأت $wirdDone من $wirdTarget · متبقٍ $wirdRemaining"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "$wirdPercent%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { wirdRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = if (goalFinished) extColors.gradeSahihText else MaterialTheme.colorScheme.primary,
                        trackColor = extColors.surfaceContainer
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${wirdConfig.sourceDisplayLabel} · سلسلة ${wirdStats.currentStreak} ${if (wirdStats.currentStreak == 1) "يوم" else "أيام"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        MishkatSecondaryButton(
                            text = when {
                                goalFinished -> "مراجعة"
                                wirdDone > 0 -> "متابعة"
                                else -> "ابدأ الورد"
                            },
                            selected = true,
                            pillShape = true,
                            reduceMotion = prefs.reduceMotion,
                            modifier = Modifier.testTag("home_wird_start_btn"),
                            onClick = { viewModel.openWirdScreen("reader") }
                        )
                    }
                }
            }
        }

        // 3. FEATURED: حديث اليوم
        if (daily != null) {
            item(key = "home_daily_hadith", contentType = "daily_hadith") {
                Column(
                    modifier = Modifier.spotlightTarget(SpotlightKeys.HOME_DAILY_HADITH, 20f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                            viewModel.openHadithDetail(
                                hadith = daily.first,
                                collectionName = daily.second
                            )
                        }
                    )
                }
            }
        }

        // 4. COMPACT GATEWAY: الوصول السريع للموسوعة (2×2 without duplicating all 18 collections)
        item(key = "home_quick_encyclopedia", contentType = "quick_encyclopedia") {
            Column(
                modifier = Modifier.spotlightTarget(SpotlightKeys.HOME_QUICK_ENCYCLOPEDIA, 20f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MishkatSectionHeader(
                    title = "الوصول السريع للموسوعة",
                    subtitle = "الأقسام الرئيسية للمكتبة",
                    trailing = {
                        MishkatTextIconButton(
                            text = "فتح الموسوعة",
                            iconRes = R.drawable.ic_lucide_chevron_left,
                            onClick = { viewModel.openEncyclopediaHub(0) }
                        )
                    }
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        EncyclopediaGatewayTile(
                            title = "المصنفات",
                            subtitle = "${manifest?.collections?.size ?: 18} كتاباً ومصنفاً",
                            iconRes = R.drawable.ic_lucide_library,
                            reduceMotion = prefs.reduceMotion,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("home_gateway_collections"),
                            onClick = { viewModel.openEncyclopediaHub(0) }
                        )
                        EncyclopediaGatewayTile(
                            title = "الموضوعات",
                            subtitle = "تصفح بالتصنيف والباب",
                            iconRes = R.drawable.ic_lucide_book_open,
                            reduceMotion = prefs.reduceMotion,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("home_gateway_topics"),
                            onClick = { viewModel.openEncyclopediaHub(1) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        EncyclopediaGatewayTile(
                            title = "الأحاديث القدسية",
                            subtitle = "القدسيات من المصنفات",
                            iconRes = R.drawable.ic_lucide_sparkles,
                            reduceMotion = prefs.reduceMotion,
                            highlight = true,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("home_qudsi_chip"),
                            onClick = { viewModel.openQudsiScreen() }
                        )
                        EncyclopediaGatewayTile(
                            title = "فهرس الرواة",
                            subtitle = "بحث وتصفح بالصحابي",
                            iconRes = R.drawable.ic_lucide_history,
                            reduceMotion = prefs.reduceMotion,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("home_narrators_chip"),
                            onClick = { viewModel.openNarratorsScreen() }
                        )
                    }
                }
            }
        }

        // 5. COMPACT SUMMARY: المفضلة والمحفوظات
        item(key = "home_saved_summary", contentType = "saved_summary") {
            MishkatCard(
                onClick = { viewModel.navigateToTab("saved") },
                reduceMotion = prefs.reduceMotion,
                cornerRadius = 18.dp,
                modifier = Modifier
                    .spotlightTarget(SpotlightKeys.HOME_SAVED_SUMMARY, 18f)
                    .testTag("home_saved_summary_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_bookmark),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "المفضلة والمحفوظات",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (savedItems.isEmpty() && bookmarks.isEmpty() && notes.isEmpty()) {
                                    "احفظ الأحاديث والعلامات وملاحظاتك للرجوع إليها دون إنترنت"
                                } else {
                                    "${savedItems.size} مفضلة · ${bookmarks.size} علامة · ${notes.size} ملاحظة"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
                            contentDescription = "مكتبتي",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (latestSavedPair != null) {
                        val savedText = remember(latestSavedPair.first.uniqueId, prefs.showTashkeel) {
                            if (prefs.showTashkeel) latestSavedPair.first.fullText
                            else ArabicNormalizer.stripTashkeelForDisplay(latestSavedPair.first.fullText)
                        }
                        Surface(
                            color = extColors.matnSurface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = savedText,
                                style = snippetStyle,
                                color = extColors.onMatnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        // 6. DISCOVERY: حديث عشوائي (Pure Matn + Compact Grade Filter Chips + Grade Pill + Actions)
        item(key = "home_random_hadith", contentType = "random_hadith") {
            val activeRandomFilter = prefs.randomHadithGradeFilter
            val isDark = extColors.isDark
            Surface(
                color = extColors.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, extColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_random_hadith_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_shuffle),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "حديث عشوائي",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MishkatTextIconButton(
                                text = "تأمل",
                                onClick = { viewModel.openRandomHadithScreen() }
                            )
                            MishkatSecondaryButton(
                                text = if (viewModel.isLoadingRandomHadith) "..." else "حديث آخر",
                                iconRes = R.drawable.ic_lucide_refresh_cw,
                                enabled = !viewModel.isLoadingRandomHadith,
                                pillShape = true,
                                reduceMotion = prefs.reduceMotion,
                                modifier = Modifier.testTag("random_hadith_btn"),
                                onClick = { viewModel.pickNextRandomHadith() }
                            )
                        }
                    }

                    // Compact horizontal Grade Filter Chips persisted in preferences
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("random_hadith_grade_filter_row"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val filterItems = listOf(
                            HadithGradeFilters.ALL to "الكل",
                            HadithGradeFilters.SAHIH to "صحيح",
                            HadithGradeFilters.HASAN to "حسن",
                            HadithGradeFilters.WEAK to "ضعيف",
                            HadithGradeFilters.DISPUTED to "مختلف فيه",
                            HadithGradeFilters.FABRICATED to "موضوع"
                        )
                        filterItems.forEach { (key, label) ->
                            val selected = activeRandomFilter == key
                            val category = HadithGradeCategory.fromRawGrade(key)
                            val accent = category?.color(isDark) ?: MaterialTheme.colorScheme.primary
                            Surface(
                                shape = CircleShape,
                                color = if (selected) accent.copy(alpha = if (isDark) 0.24f else 0.16f)
                                else extColors.surfaceContainerLow,
                                border = BorderStroke(
                                    width = if (selected) 1.2.dp else 0.8.dp,
                                    color = if (selected) accent.copy(alpha = 0.60f)
                                    else extColors.cardBorder.copy(alpha = 0.7f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        viewModel.setRandomHadithGradeFilter(key)
                                    }
                                    .testTag("random_grade_chip_$key")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    if (randomPair != null) {
                        val effectiveReduce = LocalReducedMotion.current || prefs.reduceMotion
                        AnimatedContent(
                            targetState = randomPair,
                            transitionSpec = {
                                if (effectiveReduce) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    (fadeIn(tween(185, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                        slideInVertically(tween(185, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it / 8 }) togetherWith
                                        (fadeOut(tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                            slideOutVertically(tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { -it / 10 })
                                }
                            },
                            label = "RandomHadithMiniSwap"
                        ) { current ->
                            val pureMatnRaw = remember(current.first.uniqueId) {
                                SearchEngine.extractPureMatn(current.first)
                            }
                            val text = remember(current.first.uniqueId, pureMatnRaw, prefs.showTashkeel) {
                                if (prefs.showTashkeel) pureMatnRaw
                                else ArabicNormalizer.stripTashkeelForDisplay(pureMatnRaw)
                            }
                            val entry = remember(current.first.uniqueId, gradesMap) {
                                gradesMap[current.first.uniqueId]
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            viewModel.openHadithDetail(
                                                hadith = current.first,
                                                collectionName = current.second
                                            )
                                        }
                                        .padding(vertical = 2.dp)
                                        .testTag("random_hadith_matn_clickable"),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = text,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontFamily = readingFont,
                                            fontSize = 15.sp,
                                            lineHeight = 25.sp
                                        ),
                                        color = extColors.onMatnSurface,
                                        maxLines = 5,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (entry != null) {
                                            HadithGradePillBadge(
                                                entry = entry,
                                                onClick = { activeRandomGradeDialog = entry }
                                            )
                                        } else {
                                            current.first.cleanGrade?.let { g ->
                                                MishkatGradeBadge(grade = g)
                                            }
                                        }
                                        Text(
                                            text = current.second + (current.first.displayNumber?.let { " · حديث $it" } ?: ""),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    thickness = 0.7.dp,
                                    color = extColors.cardBorder.copy(alpha = 0.6f)
                                )
                                HadithActionsGrid(
                                    hadith = current.first,
                                    collectionName = current.second,
                                    viewModel = viewModel
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (activeRandomGradeDialog != null) {
        HadithGradeExplanationDialog(
            entry = activeRandomGradeDialog!!,
            onDismiss = { activeRandomGradeDialog = null }
        )
    }
}

@Composable
private fun HeroScopePill(
    label: String,
    @DrawableRes iconRes: Int? = null,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color(0x24FFFFFF),
        shape = CircleShape,
        border = BorderStroke(1.dp, Color(0x3DFFFFFF)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = Color(0xFFEDC06A),
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EncyclopediaGatewayTile(
    title: String,
    subtitle: String,
    @DrawableRes iconRes: Int,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    val extColors = LocalMishkatColors.current
    MishkatCard(
        onClick = onClick,
        reduceMotion = reduceMotion,
        containerColor = if (highlight) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f) else extColors.surfaceContainerLow,
        cornerRadius = 16.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = if (highlight) MaterialTheme.colorScheme.primaryContainer else extColors.surfaceContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = null,
                        tint = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 17.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    softWrap = true
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    softWrap = true
                )
            }
        }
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
