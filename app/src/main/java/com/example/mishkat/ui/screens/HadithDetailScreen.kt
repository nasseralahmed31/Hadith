package com.example.mishkat.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.local.userdb.*
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.data.search.RelatedRelationType
import com.example.mishkat.data.vocabulary.VocabularyStore
import com.example.mishkat.ui.HadithDetailContext
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.data.grades.HadithGradeCategory
import com.example.mishkat.data.grades.HadithGradeEntry
import com.example.mishkat.ui.components.spotlight.LocalSpotlightController
import com.example.mishkat.ui.components.spotlight.SpotlightKeys
import com.example.mishkat.ui.components.spotlight.spotlightTarget
import com.example.mishkat.ui.theme.HadithLargeStyle
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily
import com.example.mishkat.util.HadithCopyHelper
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalLayoutApi::class, FlowPreview::class)
@Composable
fun HadithDetailScreen(
    detail: HadithDetailContext,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val hadith = detail.hadith
    val collectionName = detail.collectionName
    val prefs = viewModel.prefsFlow.collectAsState().value
    val reducedMotion = LocalReducedMotion.current || prefs.reduceMotion
    val savedList = viewModel.savedHadithsFlow.collectAsState().value
    val bookmarks = viewModel.bookmarkFlow.collectAsState().value
    val allHadithNotes = viewModel.hadithNotesFlow.collectAsState().value
    val userTags = viewModel.userTagsFlow.collectAsState().value
    val hadithTagsMap = viewModel.hadithTagsMapFlow.collectAsState().value
    val personalCollections = viewModel.personalCollectionsFlow.collectAsState().value
    val hadithCollectionsMap = viewModel.hadithCollectionsMapFlow.collectAsState().value
    val readStates = viewModel.readStatesFlow.collectAsState().value
    val memorizationList = viewModel.memorizationFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val spotlight = LocalSpotlightController.current
    val currentGradeEntry by remember(hadith.uniqueId) {
        viewModel.gradesMapFlow.map { it[hadith.uniqueId] }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.gradesMapFlow.value[hadith.uniqueId])
    var activeGradeDialogEntry by remember(hadith.uniqueId) { mutableStateOf<HadithGradeEntry?>(null) }
    val debouncedShare = rememberDebouncedAction(cooldownMs = 350L) {
        val baseSource = "\n\nالمصدر: $collectionName" + (hadith.displayNumber?.let { " (حديث $it)" } ?: "")
        val sourceWithGrade = HadithCopyHelper.appendGradeToAttribution(
            baseAttribution = baseSource,
            gradeEntry = currentGradeEntry,
            legacyGradeAr = hadith.cleanGrade
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "من مكتبة مِشكاة:\n\n${HadithCopyHelper.buildFullHadithCopyText(hadith)}$sourceWithGrade")
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة الحديث"))
    }
    val debouncedOpenCardDialog = rememberDebouncedAction(cooldownMs = 300L) {
        viewModel.openCardDialog(hadith, collectionName)
    }
    val systemDark = isSystemInDarkTheme()
    val currentlyDark = when (prefs.themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }

    val isBookmarked = bookmarks.any { it.id == hadith.uniqueId }
    val assignedTagIds = remember(hadith.uniqueId, hadithTagsMap) {
        hadithTagsMap[hadith.uniqueId].orEmpty().toSet()
    }
    val assignedCollectionIds = remember(hadith.uniqueId, hadithCollectionsMap) {
        hadithCollectionsMap[hadith.uniqueId].orEmpty().toSet()
    }

    var showQuickCollectionsSheet by remember { mutableStateOf(false) }
    var showCreateCollectionDialog by remember { mutableStateOf(false) }
    var createCollectionError by remember { mutableStateOf<String?>(null) }
    var showTagsSheet by remember { mutableStateOf(false) }

    val relatedTopics = viewModel.detailRelatedTopics
    val relatedHadithsEnhanced = viewModel.detailRelatedHadithsEnhanced
    val isLoadingRelated = viewModel.isLoadingRelatedHadiths
    var showAllRelated by remember(hadith.uniqueId) { mutableStateOf(false) }
    var approvedVocabEntries by remember(hadith.uniqueId) {
        mutableStateOf<List<com.example.mishkat.data.vocabulary.VocabularyEntry>>(emptyList())
    }
    LaunchedEffect(hadith.uniqueId) {
        approvedVocabEntries = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                VocabularyStore.getInstance(context).getEntriesForHadith(hadith.uniqueId, approvedOnly = true)
            }.getOrDefault(emptyList())
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("hadith_detail_screen")
    ) {
        // 1. Contextual Reader Top Bar
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MishkatTooltip(text = "رجوع") {
                        MishkatIconBoxButton(
                            iconRes = R.drawable.ic_lucide_arrow_right,
                            contentDescription = "رجوع",
                            circular = true,
                            reduceMotion = reducedMotion,
                            onClick = { viewModel.closeHadithDetail() },
                            modifier = Modifier.testTag("detail_back_btn")
                        )
                    }
                    Column {
                        Text(
                            text = collectionName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = listOfNotNull(
                            hadith.bookNameAr,
                            hadith.displayNumber?.let { "حديث $it" }
                        ).joinToString(" • ")
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MishkatTooltip(text = if (currentlyDark) "التبديل للوضع الفاتح" else "التبديل للوضع الليلي") {
                        MishkatIconBoxButton(
                            iconRes = if (currentlyDark) R.drawable.ic_lucide_sun else R.drawable.ic_lucide_moon,
                            contentDescription = if (currentlyDark) "الوضع الفاتح" else "الوضع الليلي",
                            circular = true,
                            reduceMotion = reducedMotion,
                            modifier = Modifier.testTag("detail_theme_toggle_btn"),
                            onClick = { viewModel.setTheme(if (currentlyDark) "light" else "dark") }
                        )
                    }
                    MishkatTooltip(text = if (isBookmarked) "إزالة العلامة المرجعية" else "إضافة علامة مرجعية") {
                        MishkatIconBoxButton(
                            iconRes = R.drawable.ic_lucide_bookmark,
                            contentDescription = "علامة مرجعية",
                            circular = true,
                            selected = isBookmarked,
                            activeTint = MaterialTheme.colorScheme.primary,
                            reduceMotion = reducedMotion,
                            onClick = {
                                viewModel.toggleBookmarkHadith(
                                    hadith,
                                    collectionName,
                                    hadith.bookNameAr ?: ""
                                )
                            }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = extColors.cardBorder)

        // 2. Compact Reading Control Bar (quick Tashkeel/Isnad toggles + font size أ- / size / أ+)
        Surface(
            color = extColors.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .spotlightTarget(SpotlightKeys.DETAIL_READING_CONTROLS, 16f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MishkatTooltip(text = if (prefs.showTashkeel) "إخفاء التشكيل" else "إظهار التشكيل") {
                        FilterChip(
                            selected = prefs.showTashkeel,
                            onClick = { viewModel.setShowTashkeel(!prefs.showTashkeel) },
                            label = {
                                Text(
                                    text = "تشكيل",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("detail_toggle_tashkeel_chip")
                        )
                    }
                    MishkatTooltip(text = if (prefs.showIsnad) "إخفاء السند" else "إظهار السند") {
                        FilterChip(
                            selected = prefs.showIsnad,
                            onClick = { viewModel.setShowIsnad(!prefs.showIsnad) },
                            label = {
                                Text(
                                    text = "السند",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("detail_toggle_isnad_chip")
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MishkatTooltip(text = "تصغير حجم الخط") {
                        Surface(
                            onClick = {
                                if (prefs.readingFontSize > 14f) {
                                    viewModel.setReadingFontSize(prefs.readingFontSize - 1f)
                                }
                            },
                            enabled = prefs.readingFontSize > 14f,
                            color = extColors.surfaceBright,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, extColors.cardBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("detail_font_minus_btn")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "أ-",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Text(
                        text = "${prefs.readingFontSize.toInt()}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )

                    MishkatTooltip(text = "تكبير حجم الخط") {
                        Surface(
                            onClick = {
                                if (prefs.readingFontSize < 26f) {
                                    viewModel.setReadingFontSize(prefs.readingFontSize + 1f)
                                }
                            },
                            enabled = prefs.readingFontSize < 26f,
                            color = extColors.surfaceBright,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, extColors.cardBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("detail_font_plus_btn")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "أ+",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = extColors.cardBorder)

        // Smooth top sibling reading progress indicator
        if (detail.siblings.size > 1) {
            val targetProgress = ((detail.currentIndex + 1f) / detail.siblings.size.toFloat()).coerceIn(0f, 1f)
            val animatedProgress by animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = MishkatMotion.standardTween(if (reducedMotion) 0 else MishkatMotion.STANDARD_MS),
                label = "DetailReadingProgress"
            )
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .testTag("detail_progress_bar"),
                color = MaterialTheme.colorScheme.primary,
                trackColor = extColors.surfaceContainer
            )
        }

        // 3. Focused Reading Canvas (smooth HorizontalPager swipe between sibling hadiths, zero vertical scroll conflict)
        val readingFont = LocalReadingFontFamily.current
        val pagerState = rememberPagerState(
            initialPage = detail.currentIndex.coerceIn(0, (detail.siblings.size - 1).coerceAtLeast(0)),
            pageCount = { detail.siblings.size.coerceAtLeast(1) }
        )

        LaunchedEffect(detail.currentIndex, detail.siblings.size) {
            val target = detail.currentIndex.coerceIn(0, (detail.siblings.size - 1).coerceAtLeast(0))
            if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
                if (reducedMotion) {
                    pagerState.scrollToPage(target)
                } else {
                    pagerState.animateScrollToPage(
                        page = target,
                        animationSpec = MishkatMotion.standardTween(MishkatMotion.STANDARD_MS)
                    )
                }
            }
        }

        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }
                .distinctUntilChanged()
                .collect { settled ->
                    if (settled in detail.siblings.indices && settled != detail.currentIndex) {
                        viewModel.selectDetailSiblingIndex(settled)
                    }
                }
        }

        HorizontalPager(
            state = pagerState,
            userScrollEnabled = detail.siblings.size > 1,
            key = { idx ->
                detail.siblings.getOrNull(idx)?.first?.uniqueId ?: "${hadith.uniqueId}_$idx"
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("detail_horizontal_pager")
        ) { pageIdx ->
            val pair = detail.siblings.getOrNull(pageIdx) ?: (hadith to collectionName)
            val pageDetail = if (pageIdx == detail.currentIndex) {
                detail
            } else {
                detail.copy(
                    hadith = pair.first,
                    collectionName = pair.second,
                    currentIndex = pageIdx,
                    highlightQueryTerms = emptyList()
                )
            }
            val pageHadith = pageDetail.hadith
            val pageCollectionName = pageDetail.collectionName
            val staggerReduced = reducedMotion || pageHadith.uniqueId != hadith.uniqueId
            val pageNotes = remember(allHadithNotes, pageHadith.uniqueId) {
                allHadithNotes.filter { it.hadithId == pageHadith.uniqueId }
            }
            var pageShowIsnadPanel by remember(pageHadith.uniqueId) { mutableStateOf(false) }

            val pageAssignedTagIds = remember(pageHadith.uniqueId, hadithTagsMap) {
                hadithTagsMap[pageHadith.uniqueId].orEmpty().toSet()
            }
            val pageAssignedTags = remember(userTags, pageAssignedTagIds) {
                userTags.filter { it.tagId in pageAssignedTagIds }
            }
            val pageAssignedCollectionIds = remember(pageHadith.uniqueId, hadithCollectionsMap) {
                hadithCollectionsMap[pageHadith.uniqueId].orEmpty().toSet()
            }
            val pageAssignedCollections = remember(personalCollections, pageAssignedCollectionIds) {
                personalCollections.filter { it.collectionId in pageAssignedCollectionIds }
            }
            val pageReadState = readStates[pageHadith.uniqueId]
            val pageMemItem = memorizationList.find { it.hadithUid == pageHadith.uniqueId }

            val pageGlossUid = remember(pageHadith.uid, pageHadith.uniqueId) {
                pageHadith.uid?.takeIf { it.isNotBlank() } ?: pageHadith.uniqueId
            }

            val pageScrollState = rememberScrollState()
            val pageGradeEntry by remember(pageHadith.uniqueId) {
                viewModel.gradesMapFlow.map { it[pageHadith.uniqueId] }.distinctUntilChanged()
            }.collectAsState(initial = viewModel.gradesMapFlow.value[pageHadith.uniqueId])
            var matnBoxTopY by remember(pageHadith.uniqueId) { mutableFloatStateOf(0f) }
            var matnTextTopY by remember(pageHadith.uniqueId) { mutableFloatStateOf(0f) }
            var actionBarTopY by remember(pageHadith.uniqueId) { mutableFloatStateOf(0f) }
            var takhrijTopY by remember(pageHadith.uniqueId) { mutableFloatStateOf(0f) }
            var notesTopY by remember(pageHadith.uniqueId) { mutableFloatStateOf(0f) }
            var firstMatchLineTopY by remember(pageHadith.uniqueId, pageDetail.highlightQueryTerms) { mutableStateOf<Float?>(null) }
            var autoScrolledForQuery by remember(pageHadith.uniqueId, pageDetail.highlightQueryTerms) { mutableStateOf(false) }

            val density = androidx.compose.ui.platform.LocalDensity.current
            val isCurrentActivePage = pageHadith.uniqueId == hadith.uniqueId
            LaunchedEffect(spotlight?.currentStep?.key, spotlight?.scrollRequestToken, isCurrentActivePage, actionBarTopY, takhrijTopY, notesTopY) {
                if (!isCurrentActivePage) return@LaunchedEffect
                val activeKey = spotlight?.currentStep?.key ?: return@LaunchedEffect
                val topBreathingPx = with(density) { 28.dp.toPx() }
                val targetY = when (activeKey) {
                    SpotlightKeys.DETAIL_READING_CONTROLS,
                    SpotlightKeys.DETAIL_HEADER_GRADE_READ -> 0
                    SpotlightKeys.DETAIL_ACTION_BAR -> (actionBarTopY - topBreathingPx).toInt().coerceAtLeast(0)
                    SpotlightKeys.DETAIL_EXPLANATION_TAKHRIJ -> (takhrijTopY - topBreathingPx).toInt().coerceAtLeast(0)
                    SpotlightKeys.DETAIL_NOTES_RELATED -> (notesTopY - topBreathingPx).toInt().coerceAtLeast(0)
                    else -> return@LaunchedEffect
                }
                if (reducedMotion) {
                    pageScrollState.scrollTo(targetY)
                } else {
                    pageScrollState.animateScrollTo(targetY)
                }
                withFrameNanos { }
                withFrameNanos { }
                kotlinx.coroutines.delay(48L)
                withFrameNanos { }
            }

            // Restore saved reading position offset when resuming
            LaunchedEffect(pageHadith.uniqueId) {
                if (pageHadith.uniqueId == hadith.uniqueId) {
                    val targetOffset = viewModel.pendingDetailScrollOffset
                    if (targetOffset > 0) {
                        pageScrollState.scrollTo(targetOffset)
                        viewModel.pendingDetailScrollOffset = 0
                    } else if (pageDetail.highlightQueryTerms.isEmpty()) {
                        pageScrollState.scrollTo(0)
                    }
                }
            }

            // Auto-scroll to first matched search term when opened from Search
            LaunchedEffect(pageHadith.uniqueId, pageDetail.highlightQueryTerms, firstMatchLineTopY, matnBoxTopY, matnTextTopY) {
                if (!autoScrolledForQuery && pageDetail.highlightQueryTerms.isNotEmpty() && firstMatchLineTopY != null) {
                    val targetPx = (matnBoxTopY + matnTextTopY + firstMatchLineTopY!! - 180f).toInt().coerceAtLeast(0)
                    if (reducedMotion) {
                        pageScrollState.scrollTo(targetPx)
                    } else {
                        pageScrollState.animateScrollTo(targetPx)
                    }
                    autoScrolledForQuery = true
                }
            }

            // Persist separate last_reading_position (distinct from reading_history)
            LaunchedEffect(pageHadith.uniqueId, pageScrollState) {
                snapshotFlow { pageScrollState.value }
                    .distinctUntilChanged()
                    .debounce(450L)
                    .collect { offset ->
                        if (pageHadith.uniqueId == hadith.uniqueId) {
                            viewModel.userDataRepo.saveLastReadingPosition(
                                LastReadingPosition(
                                    collectionId = pageHadith.collectionId.orEmpty(),
                                    collectionName = pageCollectionName,
                                    bookKey = pageHadith.bookNumber ?: pageHadith.bookNameAr ?: "",
                                    bookName = pageHadith.bookNameAr ?: "",
                                    pageIndex = viewModel.currentPageIndex,
                                    hadithUid = pageHadith.uniqueId,
                                    scrollOffset = offset,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
            }

            val pageResolvedIsnad = pageHadith.resolvedIsnad
            val pageResolvedMatn = pageHadith.resolvedMatn
            val pageHasSeparatedMatn = pageHadith.hasSeparateIsnadAndMatn && pageResolvedMatn != null

            val pageTargetBodyText = remember(pageHadith.uniqueId, pageHasSeparatedMatn, pageResolvedMatn) {
                if (pageHasSeparatedMatn) pageResolvedMatn!! else (pageResolvedMatn ?: "")
            }
            val pageDisplayBodyForMatch = remember(pageTargetBodyText, prefs.showTashkeel) {
                if (prefs.showTashkeel) pageTargetBodyText else ArabicNormalizer.stripTashkeelForDisplay(pageTargetBodyText)
            }
            val pageQueryMatchRanges = remember(pageDisplayBodyForMatch, pageDetail.highlightQueryTerms) {
                HadithTextHighlighter.findQueryMatchRanges(pageDisplayBodyForMatch, pageDetail.highlightQueryTerms)
            }

            val pageHighlightedText = remember(
                pageHadith.uniqueId,
                pageTargetBodyText,
                pageResolvedIsnad,
                pageResolvedMatn,
                pageDetail.highlightQueryTerms,
                prefs.highlightMatnEnabled,
                prefs.showTashkeel,
                extColors.matnHighlightBg,
                extColors.queryHighlightBg,
                extColors.queryHighlightText,
                extColors.isnadText
            ) {
                HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
                    fullText = pageTargetBodyText,
                    isnadAr = if (pageHasSeparatedMatn) null else pageResolvedIsnad,
                    matnAr = pageResolvedMatn,
                    matnHighlightBg = extColors.matnHighlightBg,
                    queryTerms = pageDetail.highlightQueryTerms,
                    queryHighlightBg = extColors.queryHighlightBg,
                    queryHighlightTextColor = extColors.queryHighlightText,
                    isnadColor = extColors.isnadText,
                    highlightMatn = prefs.highlightMatnEnabled && !pageHadith.hasMissingMatn,
                    showTashkeel = prefs.showTashkeel
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(pageScrollState)
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Number, Type, Grade & Read State Header (Station 2 Spotlight Target)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .then(
                            if (isCurrentActivePage) Modifier.spotlightTarget(SpotlightKeys.DETAIL_HEADER_GRADE_READ, 14f)
                            else Modifier
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pageHadith.displayNumber?.let { "الحديث رقم $it" } ?: pageCollectionName,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HadithReadStateBadge(
                            isRead = pageReadState != null,
                            readCount = pageReadState?.readCount ?: 0
                        )
                        if (pageGradeEntry != null) {
                            HadithGradePillBadge(
                                entry = pageGradeEntry!!,
                                prominent = true,
                                onClick = { activeGradeDialogEntry = pageGradeEntry }
                            )
                        } else {
                            pageHadith.cleanGrade?.let { MishkatGradeBadge(grade = it) }
                        }
                        MishkatHadithTypeBadge(type = pageHadith.hadithType)
                    }
                }

                // Search Highlight Clear Chip
                if (pageDetail.highlightQueryTerms.isNotEmpty()) {
                    Surface(
                        color = extColors.queryHighlightBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("detail_highlight_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (pageQueryMatchRanges.isNotEmpty()) {
                                    "تم تمييز ${pageQueryMatchRanges.size} تطابق للبحث"
                                } else {
                                    "عرض نتائج البحث"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = extColors.queryHighlightText,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { viewModel.clearDetailHighlight() },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("detail_clear_highlight_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = null,
                                    tint = extColors.queryHighlightText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "إزالة التمييز",
                                    color = extColors.queryHighlightText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Separated Isnad & Narrator Section (controlled by global showIsnad preference)
                val narratorLine = pageResolvedIsnad ?: pageHadith.cleanNarrator?.let { "عن $it" }
                if (prefs.showIsnad && !narratorLine.isNullOrBlank()) {
                    val displayIsnad = remember(narratorLine, prefs.showTashkeel) {
                        if (prefs.showTashkeel) narratorLine else ArabicNormalizer.stripTashkeelForDisplay(narratorLine)
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .detailSectionReveal(key = pageHadith.uniqueId, index = 0, reducedMotion = staggerReduced)
                            .testTag("detail_isnad_section")
                    ) {
                        Text(
                            text = "الإسناد والراوي",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = displayIsnad,
                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = readingFont),
                            color = extColors.isnadText,
                            modifier = Modifier.testTag("detail_isnad_text")
                        )
                    }
                }

                if (pageGradeEntry?.category == HadithGradeCategory.FABRICATED) {
                    FabricatedHadithWarningBanner(scholar = pageGradeEntry?.scholar.orEmpty())
                }

                // Matn (Highlighted & Spacious) — OR explicit missing-Matn notice (never display Isnad alone as complete Matn)
                val fs = prefs.readingFontSize + if (prefs.comfortableReadingMode) 1.5f else 0f
                val lineMult = prefs.readingLineSpacing + if (prefs.comfortableReadingMode) 0.15f else 0f
                val lh = fs * lineMult
                MatnSurfaceBox(
                    withBorder = true,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(20.dp),
                    modifier = Modifier
                        .onGloballyPositioned { matnBoxTopY = it.positionInParent().y }
                        .testTag("detail_matn_box")
                ) {
                    if (pageHadith.hasMissingMatn) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_missing_matn_notice")
                        ) {
                            Text(
                                text = "تنبيه التحقق: المتن النبوي غير متوفر في المصدر لهذا السجل (ورد الإسناد فقط)، ولا يُعرض كحديث مكتمل.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Text(
                            text = if (pageHadith.isChapterHeadingOnly) "عنوان باب" else "المتن النبوي",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = pageHighlightedText,
                            style = HadithLargeStyle.copy(
                                fontFamily = readingFont,
                                fontSize = fs.sp,
                                lineHeight = lh.sp
                            ),
                            color = extColors.onMatnSurface,
                            onTextLayout = { layoutResult ->
                                val firstRange = pageQueryMatchRanges.minByOrNull { it.first }
                                if (firstRange != null && firstRange.first in 0 until pageHighlightedText.length) {
                                    val box = layoutResult.getBoundingBox(firstRange.first)
                                    firstMatchLineTopY = box.top
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { matnTextTopY = it.positionInParent().y }
                                .testTag("detail_matn_text")
                        )
                    }
                }
                if (pageDetail.siblings.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .detailSectionReveal(key = pageHadith.uniqueId, index = 0, reducedMotion = staggerReduced),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MishkatIconBoxButton(
                            iconRes = R.drawable.ic_lucide_arrow_right,
                            contentDescription = "الحديث السابق",
                            circular = true,
                            reduceMotion = reducedMotion,
                            modifier = Modifier.testTag("detail_inline_prev_btn"),
                            onClick = {
                                if (detail.currentIndex > 0) viewModel.navigateDetailSibling(-1)
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = extColors.surfaceContainer,
                            shape = CircleShape,
                            border = BorderStroke(0.7.dp, extColors.cardBorder)
                        ) {
                            Text(
                                text = "${pageDetail.currentIndex + 1} / ${pageDetail.siblings.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        MishkatIconBoxButton(
                            iconRes = R.drawable.ic_lucide_arrow_left,
                            contentDescription = "الحديث التالي",
                            circular = true,
                            reduceMotion = reducedMotion,
                            modifier = Modifier.testTag("detail_inline_next_btn"),
                            onClick = {
                                if (detail.currentIndex < detail.siblings.lastIndex) viewModel.navigateDetailSibling(1)
                            }
                        )
                    }
                }

                // Unified 3x2 Hadith Actions Grid
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { actionBarTopY = it.positionInParent().y }
                        .then(
                            if (isCurrentActivePage) Modifier.spotlightTarget(SpotlightKeys.DETAIL_ACTION_BAR, 16f)
                            else Modifier
                        )
                        .detailSectionReveal(key = pageHadith.uniqueId, index = 1, reducedMotion = staggerReduced)
                ) {
                    HadithActionsGrid(
                        hadith = pageHadith,
                        collectionName = pageCollectionName,
                        viewModel = viewModel
                    )
                }

                // Station 4: Unified Explanation Accordion ("الشرح") + Metadata & Takhrij Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { takhrijTopY = it.positionInParent().y }
                        .then(
                            if (isCurrentActivePage) Modifier.spotlightTarget(SpotlightKeys.DETAIL_EXPLANATION_TAKHRIJ, 18f)
                            else Modifier
                        ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!pageHadith.hasMissingMatn && !pageHadith.isChapterHeadingOnly) {
                        Box(
                            modifier = Modifier.detailSectionReveal(key = pageHadith.uniqueId, index = 2, reducedMotion = staggerReduced)
                        ) {
                            HadithGlossAccordion(
                                hadithUid = pageGlossUid,
                                fillWidth = true
                            )
                        }
                    }

                    MishkatCard(
                        reduceMotion = reducedMotion,
                        modifier = Modifier.detailSectionReveal(key = pageHadith.uniqueId, index = 3, reducedMotion = staggerReduced)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            pageHadith.cleanNarrator?.let { DetailMetaRow("الراوي الأعلى", it) }
                            DetailMetaRow("المصنف", pageCollectionName)
                            pageHadith.bookNameAr?.let { DetailMetaRow("الكتاب / الباب", it) }
                            pageHadith.reference?.let { DetailMetaRow("المرجع", it) }
                            pageHadith.closingAr?.takeIf { it.isNotBlank() }?.let { DetailMetaRow("التخريج", it) }
                            Spacer(modifier = Modifier.height(4.dp))
                            MishkatSecondaryButton(
                                text = "عرض التخريج والمعلومات التفصيلية",
                                iconRes = R.drawable.ic_lucide_book_open,
                                onClick = { viewModel.openHadithReference(pageHadith, pageCollectionName) },
                                modifier = Modifier.fillMaxWidth(),
                                reduceMotion = reducedMotion
                            )
                        }
                    }
                }

                // Personal Collections & Tags Card (clickable colored chips + inline add/remove)
                MishkatCard(
                    reduceMotion = reducedMotion,
                    modifier = Modifier.detailSectionReveal(key = pageHadith.uniqueId, index = 4, reducedMotion = staggerReduced)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "المجموعات الشخصية والوسوم",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                softWrap = true
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showQuickCollectionsSheet = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("detail_add_collection_text_btn")
                                ) {
                                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("+ مجموعة", maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = { showTagsSheet = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("detail_add_tag_text_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("+ وسم", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                        if (pageAssignedCollections.isEmpty() && pageAssignedTags.isEmpty()) {
                            Text(
                                text = "لم تُضف مجموعات أو وسوماً لهذا الحديث بعد.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pageAssignedCollections.forEach { col ->
                                    UserAccentChip(
                                        label = col.name,
                                        colorKey = col.colorKey,
                                        iconKey = col.iconKey,
                                        onClick = {
                                            viewModel.closeHadithDetail()
                                            viewModel.openPersonalCollectionsScreen(col.collectionId)
                                        }
                                    )
                                }
                                pageAssignedTags.forEach { tag ->
                                    UserAccentChip(
                                        label = tag.name,
                                        colorKey = tag.colorKey,
                                        iconKey = tag.iconKey,
                                        onClick = {
                                            viewModel.closeHadithDetail()
                                            viewModel.openTagsScreen(tag.tagId)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Optional separate full Isnad toggle when available
                if (!pageResolvedIsnad.isNullOrBlank()) {
                    MishkatTextIconButton(
                        text = if (pageShowIsnadPanel) "إخفاء الإسناد المفصل" else "عرض الإسناد في بطاقة مستقلة",
                        iconRes = if (pageShowIsnadPanel) R.drawable.ic_lucide_chevron_up else R.drawable.ic_lucide_chevron_down,
                        reduceMotion = reducedMotion,
                        onClick = { pageShowIsnadPanel = !pageShowIsnadPanel }
                    )
                    AnimatedVisibility(
                        visible = pageShowIsnadPanel,
                        enter = if (reducedMotion) EnterTransition.None else expandVertically(tween(190, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeIn(tween(170, easing = androidx.compose.animation.core.FastOutSlowInEasing)),
                        exit = if (reducedMotion) ExitTransition.None else shrinkVertically(tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeOut(tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                    ) {
                        val pageIsnadDisplay = remember(pageResolvedIsnad, prefs.showTashkeel) {
                            if (prefs.showTashkeel) pageResolvedIsnad
                            else ArabicNormalizer.stripTashkeelForDisplay(pageResolvedIsnad)
                        }
                        Surface(
                            color = extColors.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = pageIsnadDisplay,
                                style = MaterialTheme.typography.bodyMedium,
                                color = extColors.isnadText,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                // Related Topics (shown on active page)
                if (pageHadith.uniqueId == hadith.uniqueId && relatedTopics.isNotEmpty()) {
                    MishkatCard(reduceMotion = reducedMotion) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "الموضوعات المرتبطة بالحديث",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                relatedTopics.forEach { topic ->
                                    MishkatCapsuleButton(
                                        label = "${topic.title} (${topic.hadithCount})",
                                        selected = false,
                                        iconRes = R.drawable.ic_lucide_book_open,
                                        reduceMotion = reducedMotion,
                                        onClick = {
                                            viewModel.closeHadithDetail()
                                            viewModel.selectTopic(topic, fromOutside = true)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Reviewed Offline Vocabulary Meanings (shown only when trusted entries exist)
                if (pageHadith.uniqueId == hadith.uniqueId && approvedVocabEntries.isNotEmpty()) {
                    MishkatCard(reduceMotion = reducedMotion) {
                        Column(
                            modifier = Modifier.padding(14.dp).testTag("hadith_vocab_card"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "معاني المفردات الغريبة",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            approvedVocabEntries.forEach { entry ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${entry.wordOriginal}: ${entry.shortMeaning}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "المصدر: ${entry.sourceName}" + (entry.sourceRef.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Station 5: Unified Personal Notes ("فوائدي وملاحظاتي") + Related Hadiths ("أحاديث ذات صلة")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { notesTopY = it.positionInParent().y }
                        .then(
                            if (isCurrentActivePage) Modifier.spotlightTarget(SpotlightKeys.DETAIL_NOTES_RELATED, 18f)
                            else Modifier
                        ),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    HadithNotesSection(
                        hadithUid = pageHadith.uniqueId,
                        notes = pageNotes,
                        reduceMotion = reducedMotion,
                        onAddNote = { text -> viewModel.addHadithNote(pageHadith.uniqueId, text) },
                        onUpdateNote = { noteId, newText -> viewModel.updateHadithNote(noteId, newText) },
                        onDeleteNote = { noteId -> viewModel.deleteHadithNote(noteId) },
                        modifier = Modifier.detailSectionReveal(key = pageHadith.uniqueId, index = 5, reducedMotion = staggerReduced)
                    )

                    if (pageHadith.uniqueId == hadith.uniqueId) {
                        if (isLoadingRelated) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("related_hadiths_loading"),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MishkatSectionHeader(
                                    title = "أحاديث ذات صلة",
                                    subtitle = "جارٍ تحليل الروايات والموضوعات والمعاني محلياً..."
                                )
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = extColors.surfaceContainerLow,
                                    border = BorderStroke(1.dp, extColors.cardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = "يتم البحث عن أقرب الروايات والأحاديث المرتبطة...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else if (relatedHadithsEnhanced.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .detailSectionReveal(key = pageHadith.uniqueId, index = 6, reducedMotion = staggerReduced)
                                    .testTag("related_hadiths_section"),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MishkatSectionHeader(
                                    title = "أحاديث ذات صلة (${relatedHadithsEnhanced.size})",
                                    subtitle = "ترتيب محلي ذكي حسب الرواية والمعنى والموضوع واللفظ"
                                )
                                val visibleRelated = if (showAllRelated) relatedHadithsEnhanced else relatedHadithsEnhanced.take(4)
                                visibleRelated.forEachIndexed { idx, rel ->
                                    val badgeColor = when (rel.relationType) {
                                        RelatedRelationType.OTHER_NARRATION -> MaterialTheme.colorScheme.primary
                                        RelatedRelationType.PARALLEL_COLLECTION_NARRATION -> MaterialTheme.colorScheme.primary
                                        RelatedRelationType.MEANING_SIMILARITY -> MaterialTheme.colorScheme.tertiary
                                        RelatedRelationType.TOPIC_SIMILARITY -> MaterialTheme.colorScheme.secondary
                                        RelatedRelationType.WORDING_SIMILARITY -> MaterialTheme.colorScheme.primary
                                        RelatedRelationType.COMPLEMENTARY_MEANING -> MaterialTheme.colorScheme.tertiary
                                        RelatedRelationType.APPARENT_CONFLICT -> MaterialTheme.colorScheme.error
                                    }
                                    MishkatCard(
                                        modifier = Modifier.testTag("related_hadith_card_$idx"),
                                        onClick = {
                                            viewModel.openHadithDetail(
                                                rel.hadith,
                                                rel.collectionName,
                                                relatedHadithsEnhanced.map { it.hadith to it.collectionName }
                                            )
                                        },
                                        reduceMotion = reducedMotion
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = badgeColor.copy(alpha = 0.12f)
                                                ) {
                                                    Text(
                                                        text = rel.relationType.labelAr,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = badgeColor,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                                Text(
                                                    text = rel.strengthLabelAr,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }

                                            val metaLine = buildString {
                                                append(rel.collectionName)
                                                rel.bookName.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                                rel.hadith.displayNumber?.let { append(" · حديث $it") }
                                            }
                                            Text(
                                                text = metaLine,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            val narratorText = rel.hadith.narrator?.takeIf { it.isNotBlank() }
                                            val gradeText = rel.hadith.gradeAr?.takeIf { it.isNotBlank() }
                                            if (narratorText != null || gradeText != null) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (narratorText != null) {
                                                        Text(
                                                            text = "الراوي: $narratorText",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                    }
                                                    if (gradeText != null) {
                                                        MishkatGradeBadge(grade = gradeText)
                                                    }
                                                }
                                            }

                                            val snippetSource = rel.hadith.matnAr?.takeIf { it.isNotBlank() } ?: rel.hadith.fullText
                                            Text(
                                                text = if (prefs.showTashkeel) snippetSource else ArabicNormalizer.stripTashkeelForDisplay(snippetSource),
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )

                                            Text(
                                                text = "السبب: ${rel.reasonAr}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                if (relatedHadithsEnhanced.size > 4) {
                                    TextButton(
                                        onClick = { showAllRelated = !showAllRelated },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("related_show_more_btn")
                                    ) {
                                        Text(
                                            text = if (showAllRelated) {
                                                "عرض أقل"
                                            } else {
                                                "عرض المزيد (${relatedHadithsEnhanced.size - 4} أحاديث إضافية)"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom breathing clearance (180.dp during active Spotlight Tour)
                Spacer(modifier = Modifier.height(if (spotlight?.isActive == true) 180.dp else 12.dp))
            }
        } // end HorizontalPager

        // 4. Pinned Previous / Next Hadith Footer
        if (detail.siblings.size > 1) {
            HorizontalDivider(color = extColors.cardBorder)
            Surface(color = extColors.surfaceContainerLow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MishkatSecondaryButton(
                        text = "الحديث السابق",
                        iconRes = R.drawable.ic_lucide_arrow_right,
                        enabled = detail.currentIndex > 0,
                        pillShape = true,
                        onClick = { viewModel.navigateDetailSibling(-1) },
                        modifier = Modifier.weight(1f).testTag("detail_prev_btn"),
                        reduceMotion = reducedMotion
                    )
                    MishkatSecondaryButton(
                        text = "الحديث التالي",
                        trailingIconRes = R.drawable.ic_lucide_arrow_left,
                        enabled = detail.currentIndex < detail.siblings.lastIndex,
                        selected = true,
                        pillShape = true,
                        onClick = { viewModel.navigateDetailSibling(1) },
                        modifier = Modifier.weight(1f).testTag("detail_next_btn"),
                        reduceMotion = reducedMotion
                    )
                }
            }
        }
    }

    if (showQuickCollectionsSheet) {
        QuickCollectionBottomSheet(
            hadithUid = hadith.uniqueId,
            collections = personalCollections,
            assignedCollectionIds = assignedCollectionIds,
            onToggleCollection = { col, shouldAdd ->
                if (shouldAdd) {
                    val res = viewModel.userDataRepo.addHadithToCollection(col.collectionId, hadith.uniqueId)
                    if (res.added) viewModel.showMessage("أُضيف إلى «${col.name}»")
                } else {
                    viewModel.userDataRepo.removeHadithFromCollection(col.collectionId, hadith.uniqueId)
                    viewModel.showMessage("أُزيل من «${col.name}»")
                }
            },
            onCreateNewClicked = {
                createCollectionError = null
                showCreateCollectionDialog = true
            },
            onDismiss = { showQuickCollectionsSheet = false }
        )
    }

    if (showCreateCollectionDialog) {
        PersonalCollectionEditorDialog(
            title = "إنشاء مجموعة شخصية جديدة",
            confirmLabel = "إنشاء وإضافة الحديث",
            autoAddNote = "سيُضاف هذا الحديث تلقائياً إلى المجموعة الجديدة فور حفظها.",
            errorMessage = createCollectionError,
            onConfirm = { name, desc, iconKey, colorKey ->
                when (val res = viewModel.userDataRepo.createPersonalCollection(name, desc, iconKey, colorKey, autoAddHadithUid = hadith.uniqueId)) {
                    is CollectionMutationResult.Success -> {
                        showCreateCollectionDialog = false
                        viewModel.showMessage("تم إنشاء «${res.collection.name}» وإضافة الحديث إليها")
                    }
                    is CollectionMutationResult.Error -> createCollectionError = res.messageAr
                }
            },
            onDismiss = { showCreateCollectionDialog = false }
        )
    }

    if (showTagsSheet) {
        HadithTagsBottomSheet(
            tags = userTags,
            assignedTagIds = assignedTagIds,
            onToggleTag = { tag, shouldAttach ->
                if (shouldAttach) {
                    viewModel.userDataRepo.attachTagToHadith(hadith.uniqueId, tag.tagId)
                } else {
                    viewModel.userDataRepo.detachTagFromHadith(hadith.uniqueId, tag.tagId)
                }
            },
            onCreateTagAndAssign = { name, colorKey, iconKey ->
                when (val res = viewModel.userDataRepo.createTag(name, colorKey, iconKey)) {
                    is TagMutationResult.Success -> {
                        viewModel.userDataRepo.attachTagToHadith(hadith.uniqueId, res.tag.tagId)
                        viewModel.showMessage("تم إنشاء الوسم «${res.tag.name}» وربطه بالحديث")
                        null
                    }
                    is TagMutationResult.Error -> res.messageAr
                }
            },
            onDismiss = { showTagsSheet = false }
        )
    }

    if (activeGradeDialogEntry != null) {
        HadithGradeExplanationDialog(
            entry = activeGradeDialogEntry!!,
            onDismiss = { activeGradeDialogEntry = null }
        )
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.34f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(0.66f)
        )
    }
}
