package com.example.mishkat.ui.components

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.local.userdb.*
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.model.HadithType
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.screens.RootExplanationBottomSheet
import com.example.mishkat.ui.screens.WordExplanationHintBanner
import com.example.mishkat.ui.screens.WordExplanationToggleButton
import com.example.mishkat.ui.screens.applySelectedWordHighlight
import com.example.mishkat.ui.screens.findTappedWordAtOffset
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily
import com.example.mishkat.util.HadithCopyHelper
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HadithCard(
    hadith: Hadith,
    collectionName: String,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    matchBadge: String? = null,
    highlightQueryTerms: List<String> = emptyList(),
    accentStartBar: Boolean = false,
    onOpenDetail: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val prefs = viewModel.prefsFlow.collectAsState().value
    val reducedMotion = LocalReducedMotion.current || prefs.reduceMotion
    val extColors = LocalMishkatColors.current
    val readingFont = LocalReadingFontFamily.current
    val isSaved by remember(hadith.uniqueId) {
        viewModel.savedHadithsFlow.map { list -> list.any { it.id == hadith.uniqueId } }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.savedHadithsFlow.value.any { it.id == hadith.uniqueId })
    val isRead by remember(hadith.uniqueId) {
        viewModel.readStatesFlow.map { it.containsKey(hadith.uniqueId) }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.readStatesFlow.value.containsKey(hadith.uniqueId))
    val isMemorizing by remember(hadith.uniqueId) {
        viewModel.memorizationFlow.map { list -> list.any { it.hadithUid == hadith.uniqueId } }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.memorizationFlow.value.any { it.hadithUid == hadith.uniqueId })

    val debouncedOpenDetail = rememberDebouncedAction(cooldownMs = 300L) {
        onOpenDetail?.invoke()
    }
    val debouncedShare = rememberDebouncedAction(cooldownMs = 350L) {
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "من مكتبة مِشكاة:\n\n${hadith.fullText}\n\nالمصدر: $collectionName" +
                    (hadith.displayNumber?.let { " (حديث $it)" } ?: "")
            )
        }
        context.startActivity(Intent.createChooser(shareIntent, "مشاركة الحديث"))
    }
    val debouncedOpenCardDialog = rememberDebouncedAction(cooldownMs = 300L) {
        viewModel.openCardDialog(hadith, collectionName)
    }

    val resolvedIsnad = hadith.resolvedIsnad
    val resolvedMatn = hadith.resolvedMatn
    val hasSeparatedMatn = hadith.hasSeparateIsnadAndMatn && resolvedMatn != null
    val displayBodyText = if (hasSeparatedMatn) resolvedMatn!! else (resolvedMatn ?: "")
    val isLongText = displayBodyText.length > 360
    var expanded by remember(hadith.uniqueId) { mutableStateOf(!isLongText) }
    var moreMenuExpanded by remember(hadith.uniqueId) { mutableStateOf(false) }
    var showCollectionsSheet by remember(hadith.uniqueId) { mutableStateOf(false) }
    var showCreateColDialog by remember(hadith.uniqueId) { mutableStateOf(false) }
    var createColError by remember(hadith.uniqueId) { mutableStateOf<String?>(null) }
    var showTagsSheet by remember(hadith.uniqueId) { mutableStateOf(false) }
    var explanationModeEnabled by rememberSaveable(hadith.uniqueId) { mutableStateOf(false) }
    var selectedExplanationWord by remember(hadith.uniqueId) { mutableStateOf<String?>(null) }
    var selectedWordRange by remember(hadith.uniqueId) { mutableStateOf<IntRange?>(null) }
    var matnTextLayout by remember(hadith.uniqueId) { mutableStateOf<TextLayoutResult?>(null) }

    val accentColor = when {
        accentStartBar || hadith.hadithType == HadithType.QUDSI -> MaterialTheme.colorScheme.secondary
        hadith.hadithType == HadithType.ATHAR -> extColors.gradeHasanText.copy(alpha = 0.78f)
        hadith.hadithType == HadithType.DHIKR -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        hadith.hadithType == HadithType.CHAPTER_HEADING -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.primary
    }

    val isDarkSurface = MaterialTheme.colorScheme.background.let { (0.299f * it.red + 0.587f * it.green + 0.114f * it.blue) < 0.5f }
    val cardContainer = if (isDarkSurface) {
        extColors.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val cardBorderCol = when {
        accentStartBar || hadith.hadithType == HadithType.QUDSI ->
            MaterialTheme.colorScheme.secondary.copy(alpha = if (isDarkSurface) 0.42f else 0.35f)
        else ->
            extColors.cardBorder.copy(alpha = if (isDarkSurface) 0.8f else 0.55f)
    }

    val matnAnnotated = remember(
        hadith.uniqueId,
        displayBodyText,
        resolvedIsnad,
        resolvedMatn,
        highlightQueryTerms,
        prefs.highlightMatnEnabled,
        prefs.showTashkeel,
        extColors.matnHighlightBg,
        extColors.queryHighlightBg,
        extColors.queryHighlightText,
        extColors.isnadText
    ) {
        HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
            fullText = displayBodyText,
            isnadAr = if (hasSeparatedMatn) null else resolvedIsnad,
            matnAr = resolvedMatn,
            matnHighlightBg = extColors.matnHighlightBg,
            queryTerms = highlightQueryTerms,
            queryHighlightBg = extColors.queryHighlightBg,
            queryHighlightTextColor = extColors.queryHighlightText,
            isnadColor = extColors.isnadText,
            highlightMatn = prefs.highlightMatnEnabled && !hadith.hasMissingMatn,
            showTashkeel = prefs.showTashkeel
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onOpenDetail != null && !reducedMotion) 0.988f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
        label = "HadithCardPress"
    )
    val cardShape = RoundedCornerShape(22.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (reducedMotion) Modifier
                else Modifier.animateContentSize(animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f))
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag("hadith_card_${hadith.uniqueId}"),
        shape = cardShape,
        color = cardContainer,
        shadowElevation = if (isDarkSurface) 0.dp else 2.dp,
        tonalElevation = if (isDarkSurface) 2.dp else 0.dp,
        border = BorderStroke(
            width = if (accentStartBar || hadith.hadithType == HadithType.QUDSI) 1.dp else 0.8.dp,
            color = if (isPressed && onOpenDetail != null) accentColor.copy(alpha = 0.65f) else cardBorderCol
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onOpenDetail != null) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = accentColor.copy(alpha = 0.14f)),
                            role = Role.Button,
                            onClick = debouncedOpenDetail
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            // Subtle ornamental quote watermark in the reading zone, clear of header metadata
            if (!hadith.hasMissingMatn && hadith.hadithType != HadithType.CHAPTER_HEADING) {
                Text(
                    text = "»",
                    fontFamily = readingFont,
                    fontSize = 72.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor.copy(alpha = if (isDarkSurface) 0.08f else 0.055f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 14.dp, bottom = 12.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                // Vertical identity ribbon along the RTL start edge
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .padding(vertical = 18.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.95f),
                                    accentColor.copy(alpha = 0.30f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 14.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Calm editorial source line (never crushed by pills!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(accentColor)
                            )
                            Text(
                                text = collectionName,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        hadith.displayNumber?.let { num ->
                            Surface(
                                color = accentColor.copy(alpha = if (isDarkSurface) 0.18f else 0.09f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "# $num",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // 2. Graceful FlowRow metadata chips (wraps cleanly on narrow phones)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MishkatHadithTypeBadge(type = hadith.hadithType)
                        hadith.cleanGrade?.let { MishkatGradeBadge(grade = it) }
                        if (isRead) {
                            HadithReadStateBadge(isRead = true, compact = true)
                        }
                        if (!matchBadge.isNullOrBlank()) {
                            Surface(
                                color = extColors.surfaceContainer,
                                shape = CircleShape,
                                border = BorderStroke(0.5.dp, extColors.cardBorder.copy(alpha = 0.7f))
                            ) {
                                Text(
                                    text = matchBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // 3. Quiet Isnad / Narrator line with delicate vertical hairline
                    val narratorHeader = when {
                        hasSeparatedMatn && !resolvedIsnad.isNullOrBlank() -> resolvedIsnad
                        !hadith.cleanNarrator.isNullOrBlank() -> "عن ${hadith.cleanNarrator}"
                        !resolvedIsnad.isNullOrBlank() -> resolvedIsnad
                        else -> null
                    }
                    if (prefs.showIsnad && !narratorHeader.isNullOrBlank()) {
                        val headerDisplay = if (prefs.showTashkeel) {
                            narratorHeader
                        } else {
                            ArabicNormalizer.stripTashkeelForDisplay(narratorHeader)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .fillMaxHeight()
                                    .padding(vertical = 2.dp)
                                    .clip(CircleShape)
                                    .background(extColors.cardBorder)
                            )
                            Text(
                                text = headerDisplay,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = readingFont,
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp
                                ),
                                color = extColors.isnadText,
                                fontWeight = FontWeight.Medium,
                                maxLines = if (expanded) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // 4. Open, unboxed prophetic Matn sanctuary with generous breathing room
                    val fontSize = prefs.readingFontSize
                    val baseLineMult = if (prefs.comfortableReadingMode) {
                        prefs.readingLineSpacing + 0.15f
                    } else {
                        prefs.readingLineSpacing
                    }
                    val lineHeight = fontSize * baseLineMult

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        if (hadith.hasMissingMatn) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "تنبيه: المتن النبوي غير متوفر في المصدر لهذا السجل (ورد الإسناد فقط).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            if (explanationModeEnabled) {
                                WordExplanationHintBanner(
                                    modifier = Modifier
                                        .padding(bottom = 8.dp)
                                        .testTag("card_word_explanation_hint_${hadith.uniqueId}")
                                )
                            }
                            val renderedMatn = remember(
                                matnAnnotated,
                                explanationModeEnabled,
                                selectedWordRange,
                                extColors.queryHighlightBg,
                                extColors.queryHighlightText
                            ) {
                                if (explanationModeEnabled) {
                                    applySelectedWordHighlight(
                                        base = matnAnnotated,
                                        selectedRange = selectedWordRange,
                                        highlightBg = extColors.queryHighlightBg,
                                        highlightText = extColors.queryHighlightText
                                    )
                                } else {
                                    matnAnnotated
                                }
                            }
                            Text(
                                text = renderedMatn,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = readingFont,
                                    fontSize = fontSize.sp,
                                    lineHeight = lineHeight.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.sp
                                ),
                                color = extColors.onMatnSurface,
                                maxLines = if (expanded || explanationModeEnabled) Int.MAX_VALUE else 6,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { matnTextLayout = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (explanationModeEnabled) {
                                            Modifier.pointerInput(hadith.uniqueId, renderedMatn.text) {
                                                detectTapGestures { offset ->
                                                    val layout = matnTextLayout ?: return@detectTapGestures
                                                    val hit = findTappedWordAtOffset(renderedMatn.text, layout, offset)
                                                    if (hit != null) {
                                                        selectedExplanationWord = hit.first
                                                        selectedWordRange = hit.second
                                                    }
                                                }
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                            )

                            if (isLongText && !explanationModeEnabled) {
                                Spacer(modifier = Modifier.height(4.dp))
                                MishkatTextIconButton(
                                    text = if (expanded) "طيّ النص" else "إظهار النص كاملاً",
                                    iconRes = if (expanded) R.drawable.ic_lucide_chevron_up else R.drawable.ic_lucide_chevron_down,
                                    reduceMotion = reducedMotion,
                                    contentColor = accentColor,
                                    onClick = { expanded = !expanded }
                                )
                            }
                        }
                    }

                    // 5. Subtle chapter / closing caption + standalone word explanation toggle button
                    val bookOrClosing = hadith.bookNameAr ?: hadith.closingAr?.takeIf { it.isNotBlank() }
                    if (!bookOrClosing.isNullOrBlank()) {
                        Text(
                            text = bookOrClosing,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!hadith.hasMissingMatn && !hadith.isChapterHeadingOnly) {
                        WordExplanationToggleButton(
                            enabled = explanationModeEnabled,
                            onToggle = {
                                val next = !explanationModeEnabled
                                explanationModeEnabled = next
                                if (!next) {
                                    selectedExplanationWord = null
                                    selectedWordRange = null
                                }
                            },
                            modifier = Modifier.testTag("card_word_explanation_toggle_${hadith.uniqueId}")
                        )
                    }

                    HorizontalDivider(
                        thickness = 0.7.dp,
                        color = extColors.cardBorder.copy(alpha = if (isDarkSurface) 0.55f else 0.45f)
                    )

                    // 6. Quiet, borderless ghost action bar + refined Read pill CTA
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(0.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InteractiveHadithCopyControl(
                                contentDescription = "نسخ الحديث",
                                reduceMotion = reducedMotion,
                                modifier = Modifier.testTag("copy_hadith_btn"),
                                onCopy = { withTashkeel ->
                                    val attribution = buildString {
                                        append("\n\n— ")
                                        append(collectionName)
                                        hadith.displayNumber?.let { append(" (#$it)") }
                                    }
                                    HadithCopyHelper.copyHadithToClipboard(
                                        context = context,
                                        hadithBody = hadith.fullText,
                                        withTashkeel = withTashkeel,
                                        attributionSuffix = attribution,
                                        clipLabel = "Hadith"
                                    )
                                    viewModel.showMessage(HadithCopyHelper.copyMessage(withTashkeel))
                                }
                            ) { isPressed, isMenuActive ->
                                val copyTint = if (isMenuActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                val copyScale by animateFloatAsState(
                                    targetValue = if (isPressed && !reducedMotion) 0.84f else 1f,
                                    animationSpec = spring(dampingRatio = 0.48f, stiffness = 540f),
                                    label = "CopyGhostScale"
                                )
                                val copyBg by animateColorAsState(
                                    targetValue = when {
                                        isMenuActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        isPressed -> copyTint.copy(alpha = 0.14f)
                                        else -> Color.Transparent
                                    },
                                    animationSpec = tween(durationMillis = 120),
                                    label = "CopyGhostBg"
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(48.dp)
                                        .graphicsLayer {
                                            scaleX = copyScale
                                            scaleY = copyScale
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(copyBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_lucide_copy),
                                            contentDescription = "نسخ الحديث",
                                            tint = copyTint,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }

                            HadithGhostActionButton(
                                iconRes = R.drawable.ic_lucide_share_2,
                                contentDescription = "مشاركة الحديث",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                reduceMotion = reducedMotion,
                                modifier = Modifier.testTag("share_hadith_btn"),
                                onClick = debouncedShare
                            )

                            HadithGhostActionButton(
                                iconRes = if (isSaved) R.drawable.ic_lucide_heart_filled else R.drawable.ic_lucide_heart,
                                contentDescription = if (isSaved) "إزالة من المفضلة" else "إضافة إلى المفضلة",
                                tint = if (isSaved) extColors.warmGoldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                activeBg = if (isSaved) extColors.warmGoldAccent.copy(alpha = 0.14f) else Color.Transparent,
                                reduceMotion = reducedMotion,
                                modifier = Modifier.testTag("save_hadith_btn"),
                                onClick = { viewModel.toggleSaveHadith(hadith, collectionName) }
                            )

                            Box {
                                HadithGhostActionButton(
                                    iconRes = R.drawable.ic_lucide_ellipsis,
                                    contentDescription = "المزيد",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    reduceMotion = reducedMotion,
                                    modifier = Modifier.testTag("more_hadith_btn"),
                                    onClick = { moreMenuExpanded = true }
                                )
                                DropdownMenu(
                                    expanded = moreMenuExpanded,
                                    onDismissRequest = { moreMenuExpanded = false }
                                ) {
                                    if (onOpenDetail != null) {
                                        DropdownMenuItem(
                                            text = { Text("فتح صفحة الحديث المستقلة") },
                                            leadingIcon = {
                                                Icon(
                                                    painterResource(R.drawable.ic_lucide_book_open),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                moreMenuExpanded = false
                                                debouncedOpenDetail()
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("إضافة إلى مجموعة") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.CreateNewFolder,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("menu_add_to_collection_btn"),
                                        onClick = {
                                            moreMenuExpanded = false
                                            showCollectionsSheet = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("إدارة الوسوم") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Label,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("menu_manage_tags_btn"),
                                        onClick = {
                                            moreMenuExpanded = false
                                            showTagsSheet = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isMemorizing) "إزالة من الحفظ" else "إضافة للحفظ") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Psychology,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("menu_memorize_btn"),
                                        onClick = {
                                            moreMenuExpanded = false
                                            if (isMemorizing) {
                                                viewModel.userDataRepo.removeMemorizationItem(hadith.uniqueId)
                                                viewModel.showMessage("أُزيل الحديث من الحفظ")
                                            } else {
                                                viewModel.userDataRepo.addOrUpdateMemorization(hadith.uniqueId, collectionName)
                                                viewModel.showMessage("أُضيف الحديث للحفظ والمراجعة")
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("التخريج والمعلومات") },
                                        leadingIcon = {
                                            Icon(
                                                painterResource(R.drawable.ic_lucide_sliders),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            moreMenuExpanded = false
                                            viewModel.openHadithReference(hadith, collectionName)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("حفظ كصورة") },
                                        leadingIcon = {
                                            Icon(
                                                painterResource(R.drawable.ic_lucide_image),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("menu_save_hadith_image_btn"),
                                        onClick = {
                                            moreMenuExpanded = false
                                            debouncedOpenCardDialog()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("تصميم بطاقة حديث") },
                                        leadingIcon = {
                                            Icon(
                                                painterResource(R.drawable.ic_lucide_bookmark),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            moreMenuExpanded = false
                                            debouncedOpenCardDialog()
                                        }
                                    )
                                }
                            }
                        }

                        if (onOpenDetail != null) {
                            val readView = LocalView.current
                            val readInteraction = remember { MutableInteractionSource() }
                            val readPressed by readInteraction.collectIsPressedAsState()
                            val readScale by animateFloatAsState(
                                targetValue = if (readPressed && !reducedMotion) 0.92f else 1f,
                                animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f),
                                label = "ReadPillScale"
                            )
                            val readBg by animateColorAsState(
                                targetValue = accentColor.copy(
                                    alpha = when {
                                        readPressed -> if (isDarkSurface) 0.28f else 0.18f
                                        else -> if (isDarkSurface) 0.16f else 0.09f
                                    }
                                ),
                                animationSpec = tween(durationMillis = 120),
                                label = "ReadPillBg"
                            )
                            Surface(
                                onClick = {
                                    readView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    debouncedOpenDetail()
                                },
                                interactionSource = readInteraction,
                                shape = CircleShape,
                                color = readBg,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .graphicsLayer {
                                        scaleX = readScale
                                        scaleY = readScale
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_lucide_book_open),
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "قراءة",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = accentColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCollectionsSheet) {
        val personalCollections = viewModel.personalCollectionsFlow.collectAsState().value
        val assignedCollectionIds = viewModel.hadithCollectionsMapFlow.collectAsState().value[hadith.uniqueId].orEmpty().toSet()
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
                createColError = null
                showCreateColDialog = true
            },
            onDismiss = { showCollectionsSheet = false }
        )
    }

    if (showCreateColDialog) {
        PersonalCollectionEditorDialog(
            title = "إنشاء مجموعة شخصية جديدة",
            confirmLabel = "إنشاء وإضافة الحديث",
            autoAddNote = "سيُضاف هذا الحديث تلقائياً إلى المجموعة الجديدة فور حفظها.",
            errorMessage = createColError,
            onConfirm = { name, desc, iconKey, colorKey ->
                when (val res = viewModel.userDataRepo.createPersonalCollection(name, desc, iconKey, colorKey, autoAddHadithUid = hadith.uniqueId)) {
                    is CollectionMutationResult.Success -> {
                        showCreateColDialog = false
                        viewModel.showMessage("تم إنشاء «${res.collection.name}» وإضافة الحديث إليها")
                    }
                    is CollectionMutationResult.Error -> createColError = res.messageAr
                }
            },
            onDismiss = { showCreateColDialog = false }
        )
    }

    if (showTagsSheet) {
        val userTags = viewModel.userTagsFlow.collectAsState().value
        val assignedTagIds = viewModel.hadithTagsMapFlow.collectAsState().value[hadith.uniqueId].orEmpty().toSet()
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

    if (selectedExplanationWord != null) {
        RootExplanationBottomSheet(
            word = selectedExplanationWord!!,
            hadithUid = hadith.uid?.takeIf { it.isNotBlank() } ?: hadith.uniqueId,
            onDismiss = {
                selectedExplanationWord = null
                selectedWordRange = null
            }
        )
    }
}

@Composable
private fun HadithGhostActionButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    activeBg: Color = Color.Transparent
) {
    val view = LocalView.current
    val effectiveReduceMotion = LocalReducedMotion.current || reduceMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !effectiveReduceMotion) 0.84f else 1f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 540f),
        label = "GhostActionScale"
    )
    val bg by animateColorAsState(
        targetValue = if (isPressed) tint.copy(alpha = 0.14f) else activeBg,
        animationSpec = tween(durationMillis = 120),
        label = "GhostActionBg"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = tint.copy(alpha = 0.2f)),
                role = Role.Button,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}
