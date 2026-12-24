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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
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
import com.example.mishkat.ui.HadithDetailContext
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.HadithLargeStyle
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily
import com.example.mishkat.util.HadithCopyHelper
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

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
    val savedList = viewModel.savedHadithsFlow.collectAsState().value
    val bookmarks = viewModel.bookmarkFlow.collectAsState().value
    val notes = viewModel.notesFlow.collectAsState().value
    val userTags = viewModel.userTagsFlow.collectAsState().value
    val hadithTagsMap = viewModel.hadithTagsMapFlow.collectAsState().value
    val personalCollections = viewModel.personalCollectionsFlow.collectAsState().value
    val hadithCollectionsMap = viewModel.hadithCollectionsMapFlow.collectAsState().value
    val readStates = viewModel.readStatesFlow.collectAsState().value
    val memorizationList = viewModel.memorizationFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val systemDark = isSystemInDarkTheme()
    val currentlyDark = when (prefs.themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }

    val isSaved = savedList.any { it.id == hadith.uniqueId }
    val isBookmarked = bookmarks.any { it.id == hadith.uniqueId }
    val existingNote = notes.find { it.hadithId == hadith.uniqueId }?.note ?: ""
    var noteText by remember(hadith.uniqueId, existingNote) { mutableStateOf(existingNote) }
    var showIsnadPanel by remember(hadith.uniqueId) { mutableStateOf(false) }

    val assignedTagIds = remember(hadith.uniqueId, hadithTagsMap) {
        hadithTagsMap[hadith.uniqueId].orEmpty().toSet()
    }
    val assignedTags = remember(userTags, assignedTagIds) {
        userTags.filter { it.tagId in assignedTagIds }
    }
    val assignedCollectionIds = remember(hadith.uniqueId, hadithCollectionsMap) {
        hadithCollectionsMap[hadith.uniqueId].orEmpty().toSet()
    }
    val assignedCollections = remember(personalCollections, assignedCollectionIds) {
        personalCollections.filter { it.collectionId in assignedCollectionIds }
    }
    val readState = readStates[hadith.uniqueId]
    val memItem = memorizationList.find { it.hadithUid == hadith.uniqueId }

    var showQuickCollectionsSheet by remember { mutableStateOf(false) }
    var showCreateCollectionDialog by remember { mutableStateOf(false) }
    var createCollectionError by remember { mutableStateOf<String?>(null) }
    var showTagsSheet by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    var matnBoxTopY by remember(hadith.uniqueId) { mutableFloatStateOf(0f) }
    var matnTextTopY by remember(hadith.uniqueId) { mutableFloatStateOf(0f) }
    var firstMatchLineTopY by remember(hadith.uniqueId, detail.highlightQueryTerms) { mutableStateOf<Float?>(null) }
    var autoScrolledForQuery by remember(hadith.uniqueId, detail.highlightQueryTerms) { mutableStateOf(false) }

    // Restore saved reading position offset when resuming
    LaunchedEffect(hadith.uniqueId) {
        val targetOffset = viewModel.pendingDetailScrollOffset
        if (targetOffset > 0) {
            scrollState.scrollTo(targetOffset)
            viewModel.pendingDetailScrollOffset = 0
        } else if (detail.highlightQueryTerms.isEmpty()) {
            scrollState.scrollTo(0)
        }
    }

    // Auto-scroll to first matched search term when opened from Search
    LaunchedEffect(hadith.uniqueId, detail.highlightQueryTerms, firstMatchLineTopY, matnBoxTopY, matnTextTopY) {
        if (!autoScrolledForQuery && detail.highlightQueryTerms.isNotEmpty() && firstMatchLineTopY != null) {
            val targetPx = (matnBoxTopY + matnTextTopY + firstMatchLineTopY!! - 180f).toInt().coerceAtLeast(0)
            if (prefs.reduceMotion) {
                scrollState.scrollTo(targetPx)
            } else {
                scrollState.animateScrollTo(targetPx)
            }
            autoScrolledForQuery = true
        }
    }

    // Persist separate last_reading_position (distinct from reading_history)
    LaunchedEffect(hadith.uniqueId, scrollState) {
        snapshotFlow { scrollState.value }
            .distinctUntilChanged()
            .debounce(450L)
            .collect { offset ->
                viewModel.userDataRepo.saveLastReadingPosition(
                    LastReadingPosition(
                        collectionId = hadith.collectionId.orEmpty(),
                        collectionName = collectionName,
                        bookKey = hadith.bookNumber ?: hadith.bookNameAr ?: "",
                        bookName = hadith.bookNameAr ?: "",
                        pageIndex = viewModel.currentPageIndex,
                        hadithUid = hadith.uniqueId,
                        scrollOffset = offset,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
    }

    val relatedTopics = viewModel.detailRelatedTopics
    val relatedHadiths = viewModel.detailRelatedHadiths

    val resolvedIsnad = hadith.resolvedIsnad
    val resolvedMatn = hadith.resolvedMatn
    val hasSeparatedMatn = hadith.hasSeparateIsnadAndMatn && resolvedMatn != null

    val targetBodyText = remember(hadith.uniqueId, hasSeparatedMatn, resolvedMatn) {
        if (hasSeparatedMatn) resolvedMatn!! else (resolvedMatn ?: "")
    }
    val displayBodyForMatch = remember(targetBodyText, prefs.showTashkeel) {
        if (prefs.showTashkeel) targetBodyText else ArabicNormalizer.stripTashkeelForDisplay(targetBodyText)
    }
    val queryMatchRanges = remember(displayBodyForMatch, detail.highlightQueryTerms) {
        HadithTextHighlighter.findQueryMatchRanges(displayBodyForMatch, detail.highlightQueryTerms)
    }

    val highlightedText = remember(
        hadith.uniqueId,
        targetBodyText,
        resolvedIsnad,
        resolvedMatn,
        detail.highlightQueryTerms,
        prefs.highlightMatnEnabled,
        prefs.showTashkeel,
        extColors.matnHighlightBg,
        extColors.queryHighlightBg,
        extColors.queryHighlightText,
        extColors.isnadText
    ) {
        HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
            fullText = targetBodyText,
            isnadAr = if (hasSeparatedMatn) null else resolvedIsnad,
            matnAr = resolvedMatn,
            matnHighlightBg = extColors.matnHighlightBg,
            queryTerms = detail.highlightQueryTerms,
            queryHighlightBg = extColors.queryHighlightBg,
            queryHighlightTextColor = extColors.queryHighlightText,
            isnadColor = extColors.isnadText,
            highlightMatn = prefs.highlightMatnEnabled && !hadith.hasMissingMatn,
            showTashkeel = prefs.showTashkeel
        )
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
                    MishkatIconBoxButton(
                        iconRes = R.drawable.ic_lucide_arrow_right,
                        contentDescription = "رجوع",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        onClick = { viewModel.closeHadithDetail() },
                        modifier = Modifier.testTag("detail_back_btn")
                    )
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
                    MishkatIconBoxButton(
                        iconRes = if (currentlyDark) R.drawable.ic_lucide_sun else R.drawable.ic_lucide_moon,
                        contentDescription = if (currentlyDark) "الوضع الفاتح" else "الوضع الليلي",
                        circular = true,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("detail_theme_toggle_btn"),
                        onClick = { viewModel.setTheme(if (currentlyDark) "light" else "dark") }
                    )
                    MishkatIconBoxButton(
                        iconRes = R.drawable.ic_lucide_bookmark,
                        contentDescription = "علامة مرجعية",
                        circular = true,
                        selected = isBookmarked,
                        activeTint = MaterialTheme.colorScheme.primary,
                        reduceMotion = prefs.reduceMotion,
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

        HorizontalDivider(color = extColors.cardBorder)

        // 2. Font Size Quick Control Strip (أ- / size / أ+)
        Surface(color = extColors.surfaceContainerLow) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "حجم خط القراءة",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "أ-",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = "${prefs.readingFontSize.toInt()}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )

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
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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

        HorizontalDivider(color = extColors.cardBorder)

        // 3. Focused Reading Canvas (with RTL horizontal swipe between sibling hadiths + subtle transition)
        var cumulativeDrag by remember(hadith.uniqueId) { mutableFloatStateOf(0f) }
        val readingFont = LocalReadingFontFamily.current
        AnimatedContent(
            targetState = hadith.uniqueId,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                if (prefs.reduceMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                }
            },
            label = "HadithDetailSwap"
        ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(hadith.uniqueId, detail.siblings.size, detail.currentIndex) {
                    if (detail.siblings.size <= 1) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { cumulativeDrag = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            cumulativeDrag += dragAmount
                        },
                        onDragEnd = {
                            if (cumulativeDrag < -140f && detail.currentIndex < detail.siblings.lastIndex) {
                                viewModel.navigateDetailSibling(1)
                            } else if (cumulativeDrag > 140f && detail.currentIndex > 0) {
                                viewModel.navigateDetailSibling(-1)
                            }
                            cumulativeDrag = 0f
                        },
                        onDragCancel = { cumulativeDrag = 0f }
                    )
                }
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Number, Type, Grade & Read State Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = hadith.displayNumber?.let { "الحديث رقم $it" } ?: collectionName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HadithReadStateBadge(
                        isRead = readState != null,
                        readCount = readState?.readCount ?: 0
                    )
                    hadith.cleanGrade?.let { MishkatGradeBadge(grade = it) }
                    MishkatHadithTypeBadge(type = hadith.hadithType)
                }
            }

            // Search Highlight Clear Chip
            if (detail.highlightQueryTerms.isNotEmpty()) {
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
                            text = if (queryMatchRanges.isNotEmpty()) {
                                "تم تمييز ${queryMatchRanges.size} تطابق للبحث"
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
            val narratorLine = resolvedIsnad ?: hadith.cleanNarrator?.let { "عن $it" }
            if (prefs.showIsnad && !narratorLine.isNullOrBlank()) {
                val displayIsnad = if (prefs.showTashkeel) narratorLine else ArabicNormalizer.stripTashkeelForDisplay(narratorLine)
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.testTag("detail_isnad_section")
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
                if (hadith.hasMissingMatn) {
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
                        text = if (hadith.isChapterHeadingOnly) "عنوان باب" else "المتن النبوي",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = highlightedText,
                        style = HadithLargeStyle.copy(
                            fontFamily = readingFont,
                            fontSize = fs.sp,
                            lineHeight = lh.sp
                        ),
                        color = extColors.onMatnSurface,
                        onTextLayout = { layoutResult ->
                            val firstRange = queryMatchRanges.minByOrNull { it.first }
                            if (firstRange != null && firstRange.first in 0 until highlightedText.length) {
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
            if (detail.siblings.size > 1) {
                Text(
                    text = "اسحب يميناً أو يساراً للتنقل بين الأحاديث (${detail.currentIndex + 1} / ${detail.siblings.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 4-Column Visible Primary Action Row (نسخ / مشاركة / مفضلة / مجموعة)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InteractiveHadithCopyControl(
                    contentDescription = "نسخ",
                    reduceMotion = prefs.reduceMotion,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("detail_copy_hadith_btn"),
                    onCopy = { withTashkeel ->
                        HadithCopyHelper.copyHadithToClipboard(
                            context = context,
                            hadithBody = hadith.fullText,
                            withTashkeel = withTashkeel,
                            clipLabel = "Hadith"
                        )
                        viewModel.showMessage(HadithCopyHelper.copyMessage(withTashkeel))
                    }
                ) { isPressed, isMenuActive ->
                    val scale by animateFloatAsState(
                        targetValue = if (isPressed && !prefs.reduceMotion) 0.945f else 1f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
                        label = "DetailCopyScale"
                    )
                    val bgColor by animateColorAsState(
                        targetValue = when {
                            isMenuActive -> MaterialTheme.colorScheme.secondaryContainer
                            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                            else -> extColors.surfaceContainerLow
                        },
                        animationSpec = tween(durationMillis = 140),
                        label = "DetailCopyBg"
                    )
                    val fgColor by animateColorAsState(
                        targetValue = when {
                            isMenuActive -> MaterialTheme.colorScheme.onSecondaryContainer
                            isPressed -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        animationSpec = tween(durationMillis = 120),
                        label = "DetailCopyFg"
                    )
                    val borderCol by animateColorAsState(
                        targetValue = when {
                            isMenuActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else -> extColors.cardBorder
                        },
                        animationSpec = tween(durationMillis = 140),
                        label = "DetailCopyBorder"
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = bgColor,
                        contentColor = fgColor,
                        border = BorderStroke(1.dp, borderCol),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_copy),
                                contentDescription = null,
                                tint = fgColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "نسخ",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = fgColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                MishkatSecondaryButton(
                    text = "مشاركة",
                    iconRes = R.drawable.ic_lucide_share_2,
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "من مكتبة مِشكاة:\n\n${hadith.fullText}\n\nالمصدر: $collectionName")
                        }
                        context.startActivity(Intent.createChooser(intent, "مشاركة الحديث"))
                    },
                    modifier = Modifier.weight(1f),
                    reduceMotion = prefs.reduceMotion
                )
                MishkatSecondaryButton(
                    text = if (isSaved) "مفضل" else "حفظ",
                    iconRes = if (isSaved) R.drawable.ic_lucide_heart_filled else R.drawable.ic_lucide_heart,
                    selected = isSaved,
                    onClick = { viewModel.toggleSaveHadith(hadith, collectionName) },
                    modifier = Modifier.weight(1f),
                    reduceMotion = prefs.reduceMotion
                )
                InteractiveCollectionActionButton(
                    hadithUid = hadith.uniqueId,
                    collections = personalCollections,
                    assignedCollectionIds = assignedCollectionIds,
                    reduceMotion = prefs.reduceMotion,
                    onSingleTapOpenSheet = { showQuickCollectionsSheet = true },
                    onSwipeCreateNew = {
                        createCollectionError = null
                        showCreateCollectionDialog = true
                    },
                    onSwipeAddToCollection = { col ->
                        val res = viewModel.userDataRepo.addHadithToCollection(col.collectionId, hadith.uniqueId)
                        if (res.added) {
                            viewModel.showMessage("أُضيف الحديث إلى «${col.name}»")
                        } else if (res.alreadyExists) {
                            viewModel.showMessage("الحديث موجود بالفعل في «${col.name}»")
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("detail_collection_action_btn")
                )
            }

            // Secondary copy options strictly when Isnad & Matn are separated in source
            if (hasSeparatedMatn && !resolvedIsnad.isNullOrBlank()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = {
                            HadithCopyHelper.copyHadithToClipboard(context, hadith.fullText, prefs.showTashkeel, clipLabel = "FullHadith")
                            viewModel.showMessage("تم نسخ الحديث كاملاً")
                        },
                        label = { Text("نسخ الكامل") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("detail_copy_full_chip")
                    )
                    AssistChip(
                        onClick = {
                            HadithCopyHelper.copyHadithToClipboard(context, resolvedMatn, prefs.showTashkeel, clipLabel = "Matn")
                            viewModel.showMessage("تم نسخ المتن فقط")
                        },
                        label = { Text("نسخ المتن") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("detail_copy_matn_chip")
                    )
                    AssistChip(
                        onClick = {
                            HadithCopyHelper.copyHadithToClipboard(context, resolvedIsnad, prefs.showTashkeel, clipLabel = "Isnad")
                            viewModel.showMessage("تم نسخ الإسناد فقط")
                        },
                        label = { Text("نسخ الإسناد") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("detail_copy_isnad_chip")
                    )
                }
            }

            // Save as Image & Memorization Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MishkatSecondaryButton(
                    text = "حفظ كصورة",
                    iconRes = R.drawable.ic_lucide_image,
                    onClick = { viewModel.openCardDialog(hadith, collectionName) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("detail_save_image_btn"),
                    reduceMotion = prefs.reduceMotion
                )
                val isMemorizing = memItem != null
                Surface(
                    onClick = {
                        if (isMemorizing) {
                            viewModel.userDataRepo.removeMemorizationItem(hadith.uniqueId)
                            viewModel.showMessage("أُزيل الحديث من قائمة الحفظ")
                        } else {
                            viewModel.userDataRepo.addOrUpdateMemorization(hadith.uniqueId, collectionName, MemorizationStatus.IN_PROGRESS)
                            viewModel.showMessage("أُضيف الحديث إلى قائمة الحفظ والمراجعة")
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isMemorizing) MaterialTheme.colorScheme.secondaryContainer else extColors.surfaceContainerLow,
                    border = BorderStroke(1.dp, if (isMemorizing) MaterialTheme.colorScheme.secondary else extColors.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("detail_memorize_toggle_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = if (isMemorizing) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isMemorizing) memItem!!.status.labelAr else "إضافة للحفظ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isMemorizing) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Personal Collections & Tags Card (clickable colored chips + inline add/remove)
            MishkatCard(reduceMotion = prefs.reduceMotion) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "المجموعات الشخصية والوسوم",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { showQuickCollectionsSheet = true },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("detail_add_collection_text_btn")
                            ) {
                                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("مجموعة")
                            }
                            TextButton(
                                onClick = { showTagsSheet = true },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("detail_add_tag_text_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("وسم")
                            }
                        }
                    }
                    if (assignedCollections.isEmpty() && assignedTags.isEmpty()) {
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
                            assignedCollections.forEach { col ->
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
                            assignedTags.forEach { tag ->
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

            // Metadata & Takhrij Card
            MishkatCard(reduceMotion = prefs.reduceMotion) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    hadith.cleanNarrator?.let { DetailMetaRow("الراوي الأعلى", it) }
                    DetailMetaRow("المصنف", collectionName)
                    hadith.bookNameAr?.let { DetailMetaRow("الكتاب / الباب", it) }
                    hadith.reference?.let { DetailMetaRow("المرجع", it) }
                    hadith.closingAr?.takeIf { it.isNotBlank() }?.let { DetailMetaRow("التخريج", it) }
                    Spacer(modifier = Modifier.height(4.dp))
                    MishkatSecondaryButton(
                        text = "عرض التخريج والمعلومات التفصيلية",
                        iconRes = R.drawable.ic_lucide_book_open,
                        onClick = { viewModel.openExplanation(hadith, collectionName) },
                        modifier = Modifier.fillMaxWidth(),
                        reduceMotion = prefs.reduceMotion
                    )
                }
            }

            // Optional separate full Isnad toggle when available
            if (!resolvedIsnad.isNullOrBlank()) {
                MishkatTextIconButton(
                    text = if (showIsnadPanel) "إخفاء الإسناد المفصل" else "عرض الإسناد في بطاقة مستقلة",
                    iconRes = if (showIsnadPanel) R.drawable.ic_lucide_chevron_up else R.drawable.ic_lucide_chevron_down,
                    onClick = { showIsnadPanel = !showIsnadPanel }
                )
                AnimatedVisibility(visible = showIsnadPanel) {
                    Surface(
                        color = extColors.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (prefs.showTashkeel) resolvedIsnad else ArabicNormalizer.stripTashkeelForDisplay(resolvedIsnad),
                            style = MaterialTheme.typography.bodyMedium,
                            color = extColors.isnadText,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // Related Topics
            if (relatedTopics.isNotEmpty()) {
                MishkatCard(reduceMotion = prefs.reduceMotion) {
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
                                    reduceMotion = prefs.reduceMotion,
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

            // Personal Note Card
            MishkatCard(reduceMotion = prefs.reduceMotion) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "فائدتي وملاحظتي على الحديث",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("اكتب فائدة أو تأملاً شخصياً للحفظ محلياً...") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp)
                    )
                    MishkatPrimaryButton(
                        text = "حفظ الملاحظة",
                        icon = Icons.Rounded.Save,
                        pillShape = true,
                        onClick = { viewModel.saveHadithNote(hadith.uniqueId, noteText) },
                        modifier = Modifier.fillMaxWidth(),
                        reduceMotion = prefs.reduceMotion
                    )
                }
            }

            // Related Hadiths
            if (relatedHadiths.isNotEmpty()) {
                MishkatSectionHeader(
                    title = "أحاديث ذات صلة",
                    subtitle = "أحاديث تشترك مع هذا الحديث في نفس الموضوع"
                )
                relatedHadiths.forEach { rel ->
                    MishkatCard(
                        onClick = {
                            viewModel.openHadithDetail(
                                rel.hadith,
                                rel.collectionName,
                                relatedHadiths.map { it.hadith to it.collectionName }
                            )
                        },
                        reduceMotion = prefs.reduceMotion
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = rel.collectionName + (rel.bookName.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (prefs.showTashkeel) rel.hadith.fullText else ArabicNormalizer.stripTashkeelForDisplay(rel.hadith.fullText),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
        } // end AnimatedContent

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
                        reduceMotion = prefs.reduceMotion
                    )
                    MishkatSecondaryButton(
                        text = "الحديث التالي",
                        trailingIconRes = R.drawable.ic_lucide_arrow_left,
                        enabled = detail.currentIndex < detail.siblings.lastIndex,
                        selected = true,
                        pillShape = true,
                        onClick = { viewModel.navigateDetailSibling(1) },
                        modifier = Modifier.weight(1f).testTag("detail_next_btn"),
                        reduceMotion = prefs.reduceMotion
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
