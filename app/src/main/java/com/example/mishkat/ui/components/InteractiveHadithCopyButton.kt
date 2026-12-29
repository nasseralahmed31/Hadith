package com.example.mishkat.ui.components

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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.R
import com.example.mishkat.ui.theme.LocalMishkatColors

enum class HadithCopyOption {
    WITH_TASHKEEL,
    WITHOUT_TASHKEEL
}

/**
 * Computes a Popup position anchored cleanly near the copy button:
 * - Prefers appearing ABOVE the button so the user's thumb doesn't cover the options.
 * - Automatically flips BELOW the button when close to the top safe area.
 * - Strictly clamps X and Y inside the visible screen bounds (with safe margins).
 */
internal class ScreenClampedPopupPositionProvider(
    private val gapPx: Int,
    private val marginHorizontalPx: Int,
    private val safeTopPx: Int,
    private val safeBottomPx: Int
) : PopupPositionProvider {

    var lastPopupOffset: IntOffset = IntOffset.Zero
        private set

    var placedAbove: Boolean = true
        private set

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val anchorCenterX = anchorBounds.left + anchorBounds.width / 2
        val rawX = anchorCenterX - popupContentSize.width / 2
        val maxX = (windowSize.width - popupContentSize.width - marginHorizontalPx)
            .coerceAtLeast(marginHorizontalPx)
        val x = rawX.coerceIn(marginHorizontalPx, maxX)

        val aboveY = anchorBounds.top - gapPx - popupContentSize.height
        val belowY = anchorBounds.bottom + gapPx
        val maxY = (windowSize.height - popupContentSize.height - safeBottomPx)
            .coerceAtLeast(safeTopPx)

        val fitsAbove = aboveY >= safeTopPx
        val fitsBelow = belowY + popupContentSize.height <= windowSize.height - safeBottomPx
        val preferAbove = fitsAbove || !fitsBelow
        placedAbove = preferAbove

        val rawY = if (preferAbove) aboveY else belowY
        val y = rawY.coerceIn(safeTopPx, maxY)

        val resolved = IntOffset(x, y)
        lastPopupOffset = resolved
        return resolved
    }
}

/**
 * Wraps any Mishkat copy button with a single unified gesture detector:
 * - Single Tap: invokes [onCopy](withTashkeel = true) immediately, zero delay change.
 * - Long Press: reveals a refined floating menu with 2 options ("مع التشكيل" / "بدون تشكيل").
 *   - While holding, sliding the finger onto an option highlights it with haptic feedback.
 *   - Releasing on an option executes it ONCE.
 *   - Releasing outside both options cancels cleanly without copying anything.
 *
 * Uses a single `awaitEachGesture` loop (never stacking `clickable` + `pointerInput`),
 * so single tap and long press never conflict or double-fire.
 */
@Composable
fun InteractiveHadithCopyControl(
    onCopy: (withTashkeel: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "نسخ الحديث",
    reduceMotion: Boolean = false,
    content: @Composable (isPressed: Boolean, isMenuActive: Boolean) -> Unit
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val gapPx = with(density) { 10.dp.roundToPx() }
    val marginHPx = with(density) { 12.dp.roundToPx() }
    val hitSlopPx = with(density) { 6.dp.toPx() }
    val safeTopInset = WindowInsets.safeDrawing.getTop(density)
    val safeBottomInset = WindowInsets.safeDrawing.getBottom(density)
    val safeTopPx = safeTopInset + with(density) { 8.dp.roundToPx() }
    val safeBottomPx = safeBottomInset + with(density) { 8.dp.roundToPx() }

    val positionProvider = remember(gapPx, marginHPx, safeTopPx, safeBottomPx) {
        ScreenClampedPopupPositionProvider(
            gapPx = gapPx,
            marginHorizontalPx = marginHPx,
            safeTopPx = safeTopPx,
            safeBottomPx = safeBottomPx
        )
    }

    var buttonCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var isPressed by remember { mutableStateOf(false) }
    var menuVisible by remember { mutableStateOf(false) }
    var tapInteractiveMode by remember { mutableStateOf(false) }
    var selectedOption by remember { mutableStateOf<HadithCopyOption?>(null) }

    var withTashkeelBounds by remember { mutableStateOf<Rect?>(null) }
    var withoutTashkeelBounds by remember { mutableStateOf<Rect?>(null) }

    // Keep latest callback safe inside remember(Unit) pointerInput loop
    val currentOnCopy by rememberUpdatedState(onCopy)
    val currentView by rememberUpdatedState(view)

    val menuTransition = remember { MutableTransitionState(false) }

    fun setMenuOpen(open: Boolean, tapMode: Boolean = false) {
        if (open) {
            tapInteractiveMode = tapMode
            selectedOption = null
            menuVisible = true
            menuTransition.targetState = true
        } else {
            menuVisible = false
            menuTransition.targetState = false
            selectedOption = null
            tapInteractiveMode = false
        }
    }

    fun hitTestOption(fingerInHostWindow: Offset): HadithCopyOption? {
        val origin = positionProvider.lastPopupOffset
        val fingerInPopup = Offset(
            x = fingerInHostWindow.x - origin.x.toFloat(),
            y = fingerInHostWindow.y - origin.y.toFloat()
        )
        val withRect = withTashkeelBounds?.inflate(hitSlopPx)
        val withoutRect = withoutTashkeelBounds?.inflate(hitSlopPx)
        return when {
            withRect != null && withRect.contains(fingerInPopup) -> HadithCopyOption.WITH_TASHKEEL
            withoutRect != null && withoutRect.contains(fingerInPopup) -> HadithCopyOption.WITHOUT_TASHKEEL
            else -> null
        }
    }

    val shouldMountPopup = menuVisible || menuTransition.currentState || menuTransition.targetState

    Box(
        modifier = modifier
            .onGloballyPositioned { coords -> buttonCoords = coords }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = contentDescription) {
                    currentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    currentOnCopy(true)
                    true
                }
                onLongClick(label = "خيارات نسخ الحديث بالتشكيل أو بدونه") {
                    currentView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    setMenuOpen(open = true, tapMode = true)
                    true
                }
            }
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                val longPressTimeout = viewConfiguration.longPressTimeoutMillis

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (menuVisible && tapInteractiveMode) {
                        // Dismiss existing accessibility-opened menu cleanly
                        setMenuOpen(open = false)
                        return@awaitEachGesture
                    }

                    isPressed = true
                    val pointerId = down.id
                    var totalDrag = Offset.Zero
                    var gestureCancelled = false
                    var liftedBeforeTimeout = false

                    val timeoutResult = withTimeoutOrNull(longPressTimeout) {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null) {
                                gestureCancelled = true
                                break
                            }
                            if (change.isConsumed) {
                                gestureCancelled = true
                                break
                            }
                            if (change.changedToUpIgnoreConsumed()) {
                                change.consume()
                                liftedBeforeTimeout = true
                                break
                            }
                            totalDrag += change.positionChange()
                            if (totalDrag.getDistance() > touchSlop) {
                                // User is likely scrolling the parent list -> let parent handle it
                                gestureCancelled = true
                                break
                            }
                        }
                    }

                    if (timeoutResult != null) {
                        isPressed = false
                        if (liftedBeforeTimeout && !gestureCancelled) {
                            currentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            currentOnCopy(true)
                        }
                        return@awaitEachGesture
                    }

                    // Long press threshold reached -> reveal swipe-to-select menu
                    down.consume()
                    currentView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    setMenuOpen(open = true, tapMode = false)

                    // Track drag smoothly across the entire screen until pointer lifts or cancels
                    var lastOption: HadithCopyOption? = null
                    var lastPointerUp = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            change.consume()

                            val coords = buttonCoords
                            if (coords != null && coords.isAttached) {
                                val fingerInHostWindow = coords.localToWindow(change.position)
                                val hovered = hitTestOption(fingerInHostWindow)
                                if (hovered != lastOption) {
                                    lastOption = hovered
                                    selectedOption = hovered
                                    if (hovered != null) {
                                        currentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                }
                            }

                            if (!change.pressed) {
                                lastPointerUp = true
                                break
                            }
                        }
                    } finally {
                        isPressed = false
                        if (!lastPointerUp || lastOption != null) {
                            setMenuOpen(open = false)
                        } else {
                            // Keep menu open in tap-interactive mode when user lifts in place after long press
                            tapInteractiveMode = true
                            selectedOption = null
                        }
                    }

                    if (lastPointerUp && lastOption != null) {
                        currentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        currentOnCopy(lastOption == HadithCopyOption.WITH_TASHKEEL)
                    }
                    // If gesture cancelled -> silently close with NO copy!
                }
            },
        contentAlignment = Alignment.Center
    ) {
        content(isPressed, menuVisible)

        if (shouldMountPopup) {
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = {
                    if (tapInteractiveMode) setMenuOpen(open = false)
                },
                properties = PopupProperties(
                    focusable = tapInteractiveMode,
                    dismissOnBackPress = tapInteractiveMode,
                    dismissOnClickOutside = tapInteractiveMode,
                    clippingEnabled = true
                )
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    val originY = if (positionProvider.placedAbove) 1f else 0f
                    val enterAnim = if (reduceMotion) {
                        fadeIn(tween(1))
                    } else {
                        fadeIn(tween(160)) + scaleIn(
                            initialScale = 0.86f,
                            transformOrigin = TransformOrigin(0.5f, originY),
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = 560f
                            )
                        )
                    }
                    val exitAnim = if (reduceMotion) {
                        fadeOut(tween(1))
                    } else {
                        fadeOut(tween(130)) + scaleOut(
                            targetScale = 0.88f,
                            transformOrigin = TransformOrigin(0.5f, originY),
                            animationSpec = tween(130)
                        )
                    }

                    AnimatedVisibility(
                        visibleState = menuTransition,
                        enter = enterAnim,
                        exit = exitAnim
                    ) {
                        CopyOptionsMenuCard(
                            selectedOption = selectedOption,
                            tapInteractiveMode = tapInteractiveMode,
                            reduceMotion = reduceMotion,
                            onWithTashkeelBounds = { withTashkeelBounds = it },
                            onWithoutTashkeelBounds = { withoutTashkeelBounds = it },
                            onOptionTap = { option ->
                                if (tapInteractiveMode) {
                                    currentView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    setMenuOpen(open = false)
                                    currentOnCopy(option == HadithCopyOption.WITH_TASHKEEL)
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
private fun CopyOptionsMenuCard(
    selectedOption: HadithCopyOption?,
    tapInteractiveMode: Boolean,
    reduceMotion: Boolean,
    onWithTashkeelBounds: (Rect) -> Unit,
    onWithoutTashkeelBounds: (Rect) -> Unit,
    onOptionTap: (HadithCopyOption) -> Unit
) {
    val extColors = LocalMishkatColors.current
    val shape = RoundedCornerShape(18.dp)

    Surface(
        modifier = Modifier
            .testTag("copy_options_popup")
            .width(248.dp)
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.18f),
                spotColor = Color.Black.copy(alpha = 0.22f)
            ),
        shape = shape,
        color = extColors.surfaceContainerLow,
        border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.95f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Subtle header hint
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (tapInteractiveMode) "اختر طريقة النسخ" else "اسحب للاختيار",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    painter = painterResource(id = R.drawable.ic_lucide_copy),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(13.dp)
                )
            }

            CopyOptionRow(
                title = "نسخ الحديث بالتشكيل",
                glyphPreview = "بِـ",
                selected = selectedOption == HadithCopyOption.WITH_TASHKEEL,
                reduceMotion = reduceMotion,
                tapInteractive = tapInteractiveMode,
                testTag = "copy_option_with_tashkeel",
                onBoundsChanged = onWithTashkeelBounds,
                onTap = { onOptionTap(HadithCopyOption.WITH_TASHKEEL) }
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 10.dp),
                thickness = 0.6.dp,
                color = extColors.cardBorder.copy(alpha = 0.45f)
            )

            CopyOptionRow(
                title = "نسخ الحديث دون تشكيل",
                glyphPreview = "بـ",
                selected = selectedOption == HadithCopyOption.WITHOUT_TASHKEEL,
                reduceMotion = reduceMotion,
                tapInteractive = tapInteractiveMode,
                testTag = "copy_option_without_tashkeel",
                onBoundsChanged = onWithoutTashkeelBounds,
                onTap = { onOptionTap(HadithCopyOption.WITHOUT_TASHKEEL) }
            )

            if (!tapInteractiveMode) {
                Text(
                    text = if (selectedOption != null) "أفلت للنسخ" else "اسحب للاختيار أو ارفع إصبعك للنقر",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (selectedOption != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    },
                    fontWeight = if (selectedOption != null) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 2.dp, bottom = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun CopyOptionRow(
    title: String,
    glyphPreview: String,
    selected: Boolean,
    reduceMotion: Boolean,
    tapInteractive: Boolean,
    testTag: String,
    onBoundsChanged: (Rect) -> Unit,
    onTap: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (selected && !reduceMotion) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 560f),
        label = "CopyOptScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 120),
        label = "CopyOptBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 120),
        label = "CopyOptFg"
    )
    val badgeBg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)
        } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
        },
        animationSpec = tween(durationMillis = 120),
        label = "CopyOptBadgeBg"
    )
    val badgeFg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(durationMillis = 120),
        label = "CopyOptBadgeFg"
    )

    // Measure unscaled outer box so hit-testing bounds never jitter during spring scale pop.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                onBoundsChanged(coords.boundsInWindow())
            }
            .testTag(testTag)
    ) {
        Surface(
            shape = RoundedCornerShape(13.dp),
            color = bgColor,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(13.dp))
                .then(
                    if (tapInteractive) {
                        Modifier.clickable(role = Role.Button, onClick = onTap)
                    } else {
                        Modifier
                    }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = glyphPreview,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
