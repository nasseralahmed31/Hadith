package com.example.mishkat.ui.components

import com.example.mishkat.ui.icons.MishkatIcons

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.mishkat.data.local.userdb.PersonalCollection
import com.example.mishkat.ui.theme.LocalMishkatColors

private const val OPTION_CREATE_NEW = "__CREATE_NEW_COLLECTION__"

/**
 * Visible Personal Collections action control placed directly in HadithDetailScreen's action row.
 * - Single Tap: opens Quick Collections Bottom Sheet ("إنشاء مجموعة شخصية جديدة" FIRST).
 * - Long Press + Swipe-to-Select: real `awaitEachGesture` floating Popup anchored near the button;
 *   dragging over any collection or "إنشاء مجموعة جديدة" highlights it with haptic feedback;
 *   lifting executes ONCE; lifting outside cancels cleanly with zero mutation.
 */
@Composable
fun InteractiveCollectionActionButton(
    hadithUid: String,
    collections: List<PersonalCollection>,
    assignedCollectionIds: Set<String>,
    reduceMotion: Boolean,
    onSingleTapOpenSheet: () -> Unit,
    onSwipeCreateNew: () -> Unit,
    onSwipeAddToCollection: (PersonalCollection) -> Unit,
    modifier: Modifier = Modifier,
    labelText: String = "مجموعة",
    showAllCollectionsInPopup: Boolean = false,
    customContent: (@Composable (isPressed: Boolean, isMenuActive: Boolean) -> Unit)? = null
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val extColors = LocalMishkatColors.current

    val gapPx = with(density) { 10.dp.roundToPx() }
    val marginHPx = with(density) { 12.dp.roundToPx() }
    val hitSlopPx = with(density) { 5.dp.toPx() }
    val edgeScrollZonePx = with(density) { 36.dp.toPx() }
    val maxScrollStepPx = with(density) { 9.dp.toPx() }
    val safeTopPx = WindowInsets.safeDrawing.getTop(density) + with(density) { 8.dp.roundToPx() }
    val safeBottomPx = WindowInsets.safeDrawing.getBottom(density) + with(density) { 8.dp.roundToPx() }

    val positionProvider = remember(gapPx, marginHPx, safeTopPx, safeBottomPx) {
        ScreenClampedPopupPositionProvider(gapPx, marginHPx, safeTopPx, safeBottomPx)
    }

    var buttonCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var isPressed by remember { mutableStateOf(false) }
    var menuVisible by remember { mutableStateOf(false) }
    var tapInteractiveMode by remember { mutableStateOf(false) }
    var highlightedOptionKey by remember { mutableStateOf<String?>(null) }
    var listViewportBounds by remember { mutableStateOf<Rect?>(null) }
    var lastFingerInPopup by remember { mutableStateOf<Offset?>(null) }
    var autoScrollSpeed by remember { mutableFloatStateOf(0f) }
    val optionBoundsMap = remember { mutableStateMapOf<String, Rect>() }
    val popupScrollState = rememberScrollState()

    val currentOnTap by rememberUpdatedState(onSingleTapOpenSheet)
    val currentOnCreateNew by rememberUpdatedState(onSwipeCreateNew)
    val currentOnAdd by rememberUpdatedState(onSwipeAddToCollection)
    val currentCollections by rememberUpdatedState(collections)
    val currentView by rememberUpdatedState(view)

    val menuTransition = remember { MutableTransitionState(false) }
    val visiblePopupCollections = remember(collections, showAllCollectionsInPopup) {
        if (showAllCollectionsInPopup) collections else collections.take(6)
    }
    val isInAnyCollection = assignedCollectionIds.isNotEmpty()

    fun setMenuOpen(open: Boolean, tapMode: Boolean = false) {
        if (open) {
            tapInteractiveMode = tapMode
            highlightedOptionKey = null
            autoScrollSpeed = 0f
            lastFingerInPopup = null
            menuVisible = true
            menuTransition.targetState = true
        } else {
            menuVisible = false
            menuTransition.targetState = false
            highlightedOptionKey = null
            tapInteractiveMode = false
            autoScrollSpeed = 0f
            lastFingerInPopup = null
            listViewportBounds = null
        }
    }

    fun hitTestInPopup(fingerInPopup: Offset): String? {
        val viewport = listViewportBounds
        if (showAllCollectionsInPopup && viewport != null) {
            val paddedViewport = viewport.inflate(hitSlopPx)
            if (!paddedViewport.contains(fingerInPopup)) return null
        }
        optionBoundsMap.forEach { (key, rawRect) ->
            val effectiveRect = if (showAllCollectionsInPopup && viewport != null) {
                rawRect.intersect(viewport)
            } else {
                rawRect
            }
            if (!effectiveRect.isEmpty && effectiveRect.inflate(hitSlopPx).contains(fingerInPopup)) {
                return key
            }
        }
        return null
    }

    LaunchedEffect(menuVisible, autoScrollSpeed) {
        if (menuVisible && autoScrollSpeed != 0f) {
            while (true) {
                withFrameNanos { }
                val delta = autoScrollSpeed
                val consumed = popupScrollState.scrollBy(delta)
                if (consumed != 0f) {
                    val p = lastFingerInPopup
                    if (p != null) {
                        val hovered = hitTestInPopup(p)
                        if (hovered != highlightedOptionKey) {
                            highlightedOptionKey = hovered
                            if (hovered != null) {
                                currentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                    }
                }
            }
        }
    }

    val shouldMountPopup = menuVisible || menuTransition.currentState || menuTransition.targetState

    Box(
        modifier = modifier
            .onGloballyPositioned { buttonCoords = it }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = "إضافة الحديث إلى مجموعة شخصية") {
                    currentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    currentOnTap()
                    true
                }
                onLongClick(label = "سحب واختيار مجموعة شخصية بسرعة") {
                    currentView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    setMenuOpen(open = true, tapMode = true)
                    true
                }
            }
            .pointerInput(hadithUid) {
                val touchSlop = viewConfiguration.touchSlop
                val longPressTimeout = viewConfiguration.longPressTimeoutMillis

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (menuVisible && tapInteractiveMode) {
                        setMenuOpen(open = false)
                        return@awaitEachGesture
                    }

                    isPressed = true
                    val pointerId = down.id
                    var totalDrag = Offset.Zero
                    var cancelled = false
                    var liftedEarly = false

                    val beforeTimeout = withTimeoutOrNull(longPressTimeout) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null || change.isConsumed) {
                                cancelled = true
                                break
                            }
                            if (change.changedToUpIgnoreConsumed()) {
                                change.consume()
                                liftedEarly = true
                                break
                            }
                            totalDrag += change.positionChange()
                            if (totalDrag.getDistance() > touchSlop) {
                                cancelled = true
                                break
                            }
                        }
                    }

                    if (beforeTimeout != null) {
                        isPressed = false
                        if (liftedEarly && !cancelled) {
                            currentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            currentOnTap()
                        }
                        return@awaitEachGesture
                    }

                    // Long press triggered -> launch swipe-to-select popup
                    down.consume()
                    currentView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    optionBoundsMap.clear()
                    setMenuOpen(open = true, tapMode = false)

                    var lastKey: String? = null
                    var pointerLifted = false
                    var actionDispatched = false
                    var finalSelectedKey: String? = null
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            change.consume()

                            val coords = buttonCoords
                            if (coords != null && coords.isAttached) {
                                val fingerWindow = coords.localToWindow(change.position)
                                val origin = positionProvider.lastPopupOffset
                                val fingerInPopup = Offset(
                                    x = fingerWindow.x - origin.x.toFloat(),
                                    y = fingerWindow.y - origin.y.toFloat()
                                )
                                lastFingerInPopup = fingerInPopup

                                val viewport = listViewportBounds
                                if (showAllCollectionsInPopup && viewport != null &&
                                    fingerInPopup.x in (viewport.left - hitSlopPx)..(viewport.right + hitSlopPx)
                                ) {
                                    autoScrollSpeed = when {
                                        fingerInPopup.y < viewport.top + edgeScrollZonePx &&
                                            fingerInPopup.y >= viewport.top - edgeScrollZonePx -> -maxScrollStepPx
                                        fingerInPopup.y > viewport.bottom - edgeScrollZonePx &&
                                            fingerInPopup.y <= viewport.bottom + edgeScrollZonePx -> maxScrollStepPx
                                        else -> 0f
                                    }
                                } else {
                                    autoScrollSpeed = 0f
                                }

                                val hovered = hitTestInPopup(fingerInPopup)
                                if (hovered != lastKey) {
                                    lastKey = hovered
                                    highlightedOptionKey = hovered
                                    if (hovered != null) {
                                        currentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                }
                            }
                            if (!change.pressed) {
                                pointerLifted = true
                                finalSelectedKey = highlightedOptionKey
                                break
                            }
                        }
                    } finally {
                        isPressed = false
                        setMenuOpen(open = false)
                    }

                    // Strict swipe-to-select: execute ONCE only when lifted directly over an option.
                    // Lifting outside all options or cancelling executes nothing.
                    if (pointerLifted && finalSelectedKey != null && !actionDispatched) {
                        actionDispatched = true
                        currentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        if (finalSelectedKey == OPTION_CREATE_NEW) {
                            currentOnCreateNew()
                        } else {
                            currentCollections.find { it.collectionId == finalSelectedKey }?.let { col ->
                                currentOnAdd(col)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (customContent != null) {
            customContent(isPressed, menuVisible)
        } else {
        val scale by animateFloatAsState(
            targetValue = if (isPressed && !reduceMotion) 0.94f else 1f,
            animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
            label = "ColBtnScale"
        )
        val bg by animateColorAsState(
            targetValue = when {
                menuVisible -> MaterialTheme.colorScheme.secondaryContainer
                isInAnyCollection -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                else -> extColors.surfaceContainerLow
            },
            animationSpec = tween(140),
            label = "ColBtnBg"
        )
        val fg by animateColorAsState(
            targetValue = when {
                menuVisible -> MaterialTheme.colorScheme.onSecondaryContainer
                isInAnyCollection -> MaterialTheme.colorScheme.onPrimaryContainer
                isPressed -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            },
            animationSpec = tween(120),
            label = "ColBtnFg"
        )
        val borderCol by animateColorAsState(
            targetValue = when {
                menuVisible || isInAnyCollection -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                else -> extColors.cardBorder
            },
            animationSpec = tween(140),
            label = "ColBtnBorder"
        )

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bg,
            contentColor = fg,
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
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (isInAnyCollection) MishkatIcons.CreateNewFolder else MishkatIcons.FolderOpen,
                    contentDescription = labelText,
                    tint = fg,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (assignedCollectionIds.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = assignedCollectionIds.size.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = fg
                        )
                    }
                }
            }
        }
        }

        if (shouldMountPopup) {
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = { if (tapInteractiveMode) setMenuOpen(open = false) },
                properties = PopupProperties(
                    focusable = tapInteractiveMode,
                    dismissOnBackPress = tapInteractiveMode,
                    dismissOnClickOutside = tapInteractiveMode,
                    clippingEnabled = true
                )
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    val originY = if (positionProvider.placedAbove) 1f else 0f
                    val enterAnim = if (reduceMotion) fadeIn(tween(1)) else fadeIn(tween(150)) + scaleIn(
                        initialScale = 0.88f,
                        transformOrigin = TransformOrigin(0.5f, originY),
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 540f)
                    )
                    val exitAnim = if (reduceMotion) fadeOut(tween(1)) else fadeOut(tween(120)) + scaleOut(
                        targetScale = 0.9f,
                        transformOrigin = TransformOrigin(0.5f, originY),
                        animationSpec = tween(120)
                    )
                    AnimatedVisibility(visibleState = menuTransition, enter = enterAnim, exit = exitAnim) {
                        CollectionSwipeMenuCard(
                            collections = visiblePopupCollections,
                            assignedIds = assignedCollectionIds,
                            highlightedKey = highlightedOptionKey,
                            tapInteractive = tapInteractiveMode,
                            collectionsOnlyMode = showAllCollectionsInPopup,
                            scrollState = popupScrollState,
                            onViewportBoundsUpdated = { listViewportBounds = it },
                            onBoundsUpdated = { k, rect -> optionBoundsMap[k] = rect },
                            onTapOption = { key ->
                                if (tapInteractiveMode) {
                                    currentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    setMenuOpen(open = false)
                                    if (key == OPTION_CREATE_NEW) currentOnCreateNew()
                                    else currentCollections.find { it.collectionId == key }?.let(currentOnAdd)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionSwipeMenuCard(
    collections: List<PersonalCollection>,
    assignedIds: Set<String>,
    highlightedKey: String?,
    tapInteractive: Boolean,
    collectionsOnlyMode: Boolean,
    scrollState: androidx.compose.foundation.ScrollState,
    onViewportBoundsUpdated: (Rect) -> Unit,
    onBoundsUpdated: (String, Rect) -> Unit,
    onTapOption: (String) -> Unit
) {
    val extColors = LocalMishkatColors.current
    val shape = RoundedCornerShape(18.dp)

    Surface(
        modifier = Modifier
            .testTag("collection_swipe_popup")
            .widthIn(min = 216.dp, max = 276.dp)
            .shadow(12.dp, shape, ambientColor = Color.Black.copy(alpha = 0.16f), spotColor = Color.Black.copy(alpha = 0.20f)),
        shape = shape,
        color = extColors.surfaceBright,
        border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.85f))
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (!collectionsOnlyMode) {
                CollectionSwipeOptionRow(
                    label = "إنشاء مجموعة شخصية جديدة",
                    subtitle = "مع إضافة الحديث تلقائياً",
                    icon = MishkatIcons.CreateNewFolder,
                    accentColor = MaterialTheme.colorScheme.primary,
                    highlighted = highlightedKey == OPTION_CREATE_NEW,
                    alreadyAdded = false,
                    tapInteractive = tapInteractive,
                    testTag = "swipe_opt_create_new",
                    onBoundsChanged = { onBoundsUpdated(OPTION_CREATE_NEW, it) },
                    onTap = { onTapOption(OPTION_CREATE_NEW) }
                )
            }

            if (collections.isEmpty()) {
                Text(
                    text = "لا توجد مجموعات شخصية بعد.\nاضغط ضغطة عادية لإنشاء مجموعة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                )
            } else {
                if (!collectionsOnlyMode) {
                    HorizontalDivider(
                        color = extColors.cardBorder.copy(alpha = 0.45f),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .onGloballyPositioned { onViewportBoundsUpdated(it.boundsInWindow()) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        collections.forEach { col ->
                            val accent = resolveUserAccentColors(col.colorKey)
                            val isAdded = col.collectionId in assignedIds
                            CollectionSwipeOptionRow(
                                label = col.name,
                                subtitle = if (isAdded) "مضاف بالفعل" else "${col.hadithCount} حديثاً",
                                icon = resolveUserIconVector(col.iconKey),
                                accentColor = accent.content,
                                highlighted = highlightedKey == col.collectionId,
                                alreadyAdded = isAdded,
                                tapInteractive = tapInteractive,
                                testTag = "swipe_opt_${col.collectionId}",
                                onBoundsChanged = { onBoundsUpdated(col.collectionId, it) },
                                onTap = { onTapOption(col.collectionId) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionSwipeOptionRow(
    label: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    highlighted: Boolean,
    alreadyAdded: Boolean,
    tapInteractive: Boolean,
    testTag: String,
    onBoundsChanged: (Rect) -> Unit,
    onTap: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(100),
        label = "SwipeOptBg"
    )
    val fg by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(100),
        label = "SwipeOptFg"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { onBoundsChanged(it.boundsInWindow()) }
            .testTag(testTag)
    ) {
        Surface(
            color = bg,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .then(if (tapInteractive) Modifier.clickable(role = Role.Button, onClick = onTap) else Modifier)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (highlighted) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f) else accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (alreadyAdded && !highlighted) Icons.Rounded.Check else icon,
                        contentDescription = null,
                        tint = if (highlighted) MaterialTheme.colorScheme.onPrimary else accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = fg,
                        fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (highlighted) fg.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Quick Bottom Sheet opened by single-tapping the Collection Action Icon.
 * Keeps "إنشاء مجموعة شخصية جديدة" FIRST, allows multi-adding without dismissing,
 * and prevents duplicates cleanly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCollectionBottomSheet(
    hadithUid: String,
    collections: List<PersonalCollection>,
    assignedCollectionIds: Set<String>,
    onToggleCollection: (PersonalCollection, Boolean) -> Unit,
    onCreateNewClicked: () -> Unit,
    onDismiss: () -> Unit
) {
    val extColors = LocalMishkatColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = extColors.surfaceBright
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("quick_collections_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "المجموعات الشخصية",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "يمكنك إضافة الحديث إلى عدة مجموعات معاً",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("تم")
                }
            }

            // FIRST item at top: Create new personal collection
            Surface(
                onClick = onCreateNewClicked,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("sheet_create_collection_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = MishkatIcons.CreateNewFolder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "إنشاء مجموعة شخصية جديدة",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "سيُضاف هذا الحديث إليها تلقائياً",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            if (collections.isEmpty()) {
                Surface(
                    color = extColors.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "لا توجد مجموعات شخصية بعد. أنشئ أول مجموعة لك من الزر أعلاه.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(collections, key = { it.collectionId }, contentType = { "sheet_collection" }) { col ->
                        val isAdded = col.collectionId in assignedCollectionIds
                        val accent = resolveUserAccentColors(col.colorKey)
                        Surface(
                            onClick = { onToggleCollection(col, !isAdded) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isAdded) accent.container.copy(alpha = 0.72f) else extColors.surfaceContainerLow,
                            border = BorderStroke(if (isAdded) 1.4.dp else 0.8.dp, if (isAdded) accent.content.copy(alpha = 0.55f) else extColors.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("sheet_collection_row_${col.collectionId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    color = accent.container,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = resolveUserIconVector(col.iconKey),
                                            contentDescription = null,
                                            tint = accent.content,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (col.isPinned) {
                                            Icon(
                                                imageVector = MishkatIcons.PushPin,
                                                contentDescription = "مثبتة",
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        Text(
                                            text = col.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = if (isAdded) "مضاف بالفعل · ${col.hadithCount} حديثاً" else "${col.hadithCount} حديثاً",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isAdded) accent.content else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Checkbox(
                                    checked = isAdded,
                                    onCheckedChange = { checked -> onToggleCollection(col, checked) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog for creating or editing a Personal Collection (name required, description optional, icon & color pickers).
 */
@Composable
fun PersonalCollectionEditorDialog(
    title: String,
    confirmLabel: String,
    initialName: String = "",
    initialDescription: String = "",
    initialIconKey: String = "folder",
    initialColorKey: String = "emerald",
    autoAddNote: String? = null,
    errorMessage: String? = null,
    onConfirm: (name: String, description: String, iconKey: String, colorKey: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    var iconKey by remember { mutableStateOf(initialIconKey) }
    var colorKey by remember { mutableStateOf(initialColorKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!autoAddNote.isNullOrBlank()) {
                    Text(
                        text = autoAddNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم المجموعة (مطلوب)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("collection_editor_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("وصف مختصر (اختياري)") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("collection_editor_desc_input")
                )
                Text("لون المجموعة", style = MaterialTheme.typography.labelMedium)
                ColorKeyPickerRow(selectedKey = colorKey, onSelect = { colorKey = it })
                Text("أيقونة المجموعة", style = MaterialTheme.typography.labelMedium)
                IconKeyPickerRow(selectedKey = iconKey, colorKey = colorKey, onSelect = { iconKey = it })
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, description, iconKey, colorKey) },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("collection_editor_save_btn")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
