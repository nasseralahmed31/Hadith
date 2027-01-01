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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
    val isRead by remember(hadith.uniqueId) {
        viewModel.readStatesFlow.map { it.containsKey(hadith.uniqueId) }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.readStatesFlow.value.containsKey(hadith.uniqueId))
    val gradeEntry by remember(hadith.uniqueId) {
        viewModel.gradesMapFlow.map { it[hadith.uniqueId] }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.gradesMapFlow.value[hadith.uniqueId])
    var showGradeDialog by remember(hadith.uniqueId) { mutableStateOf(false) }

    val debouncedOpenDetail = rememberDebouncedAction(cooldownMs = 300L) {
        onOpenDetail?.invoke()
    }
    val debouncedOpenCardDialog = rememberDebouncedAction(cooldownMs = 300L) {
        viewModel.openCardDialog(hadith, collectionName)
    }

    val resolvedIsnad = remember(hadith.uniqueId) { hadith.resolvedIsnad }
    val resolvedMatn = remember(hadith.uniqueId) { hadith.resolvedMatn }
    val hasSeparatedMatn = remember(hadith.uniqueId) { hadith.hasSeparateIsnadAndMatn && resolvedMatn != null }
    val displayBodyText = remember(hadith.uniqueId, hasSeparatedMatn, resolvedMatn) {
        if (hasSeparatedMatn) resolvedMatn!! else (resolvedMatn ?: "")
    }
    val isLongText = remember(hadith.uniqueId, displayBodyText) { displayBodyText.length > 360 }
    var expanded by remember(hadith.uniqueId) { mutableStateOf(!isLongText) }
    var moreMenuExpanded by remember(hadith.uniqueId) { mutableStateOf(false) }
    var showTagsSheet by remember(hadith.uniqueId) { mutableStateOf(false) }

    val accentColor = when {
        accentStartBar || hadith.hadithType == HadithType.QUDSI -> MaterialTheme.colorScheme.secondary
        hadith.hadithType == HadithType.ATHAR -> extColors.gradeHasanText.copy(alpha = 0.78f)
        hadith.hadithType == HadithType.DHIKR -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        hadith.hadithType == HadithType.CHAPTER_HEADING -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.primary
    }

    val isDarkSurface = extColors.isDark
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
    val cardShape = remember { RoundedCornerShape(22.dp) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (reducedMotion) Modifier
                else Modifier.animateContentSize(animationSpec = MishkatMotion.contentSpring)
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
                        if (gradeEntry != null) {
                            HadithGradePillBadge(
                                entry = gradeEntry!!,
                                onClick = { showGradeDialog = true }
                            )
                        } else {
                            hadith.cleanGrade?.let { MishkatGradeBadge(grade = it) }
                        }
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
                    val narratorHeader = remember(hadith.uniqueId, hasSeparatedMatn, resolvedIsnad, hadith.cleanNarrator) {
                        when {
                            hasSeparatedMatn && !resolvedIsnad.isNullOrBlank() -> resolvedIsnad
                            !hadith.cleanNarrator.isNullOrBlank() -> "عن ${hadith.cleanNarrator}"
                            !resolvedIsnad.isNullOrBlank() -> resolvedIsnad
                            else -> null
                        }
                    }
                    if (prefs.showIsnad && !narratorHeader.isNullOrBlank()) {
                        val headerDisplay = remember(narratorHeader, prefs.showTashkeel) {
                            if (prefs.showTashkeel) {
                                narratorHeader
                            } else {
                                ArabicNormalizer.stripTashkeelForDisplay(narratorHeader)
                            }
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
                            Text(
                                text = matnAnnotated,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = readingFont,
                                    fontSize = fontSize.sp,
                                    lineHeight = lineHeight.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.sp
                                ),
                                color = extColors.onMatnSurface,
                                maxLines = if (expanded) Int.MAX_VALUE else 6,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (isLongText) {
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
                    val bookOrClosing = remember(hadith.uniqueId) {
                        hadith.bookNameAr ?: hadith.closingAr?.takeIf { it.isNotBlank() }
                    }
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
                        val glossUid = remember(hadith.uid, hadith.uniqueId) {
                            hadith.uid?.takeIf { it.isNotBlank() } ?: hadith.uniqueId
                        }
                        HadithGlossAccordion(hadithUid = glossUid)
                    }

                    HorizontalDivider(
                        thickness = 0.7.dp,
                        color = extColors.cardBorder.copy(alpha = if (isDarkSurface) 0.55f else 0.45f)
                    )

                    // 6. Unified 3x2 Hadith Actions Grid
                    HadithActionsGrid(
                        hadith = hadith,
                        collectionName = collectionName,
                        viewModel = viewModel
                    )

                    // Secondary row: Overflow extras (non-duplicated) + Read pill CTA
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            MishkatTooltip(text = "المزيد من الخيارات") {
                                HadithGhostActionButton(
                                    iconRes = R.drawable.ic_lucide_ellipsis,
                                    contentDescription = "المزيد",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    reduceMotion = reducedMotion,
                                    modifier = Modifier.testTag("more_hadith_btn"),
                                    onClick = { moreMenuExpanded = true }
                                )
                            }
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
                                    text = { Text("إدارة الوسوم") },
                                    leadingIcon = {
                                        Icon(
                                            androidx.compose.material.icons.Icons.AutoMirrored.Rounded.Label,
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

    if (showGradeDialog && gradeEntry != null) {
        HadithGradeExplanationDialog(
            entry = gradeEntry!!,
            onDismiss = { showGradeDialog = false }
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
