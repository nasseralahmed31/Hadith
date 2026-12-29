package com.example.mishkat.ui.components

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

/**
 * Centralized motion tokens for Mishkat.
 * Keep all durations, curves, and spring physics consistent across the entire app.
 */
object MishkatMotion {
    const val FAST_MS = 140
    const val STANDARD_MS = 220
    const val EMPHASIZED_MS = 280
    const val STAGGER_STEP_MS = 38
    const val MAX_STAGGER_ITEMS = 8
    const val COPY_CHECK_HOLD_MS = 1000L

    val StandardEasing = FastOutSlowInEasing

    fun <T> standardTween(durationMs: Int = STANDARD_MS) =
        tween<T>(durationMillis = durationMs, easing = StandardEasing)

    val popSpring = spring<Float>(
        dampingRatio = 0.45f,
        stiffness = 620f
    )

    val indicatorSpringDp = spring<Dp>(
        dampingRatio = 0.78f,
        stiffness = 460f
    )

    val contentSpring = spring<IntSize>(
        dampingRatio = 0.82f,
        stiffness = 420f
    )

    val boundsSpring = spring<Float>(
        dampingRatio = 0.84f,
        stiffness = 380f
    )

    @OptIn(ExperimentalSharedTransitionApi::class)
    val sharedBoundsTransform = BoundsTransform { _, _ ->
        tween(durationMillis = EMPHASIZED_MS, easing = StandardEasing)
    }
}

/**
 * Provides the effective reduce-motion flag (app preference OR OS animator scale == 0).
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * Provides [SharedTransitionScope] from the root container so cards and detail screen
 * can coordinate smooth shared element transitions without threading scopes through every screen.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/**
 * Provides the current [AnimatedVisibilityScope] (tab host or detail overlay).
 */
val LocalAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Tracks the single hadith UID currently participating in a shared transition so only the
 * tapped card binds a shared element key (prevents duplicate key crashes and keeps scrolling fast).
 */
val LocalActiveSharedHadithUid = compositionLocalOf<String?> { null }

/**
 * Marks the container of a hadith card or the detail screen surface as participating
 * in the shared bounds transition when the UID matches [LocalActiveSharedHadithUid].
 */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.mishkatSharedHadithBounds(
    hadithUid: String,
    reducedMotion: Boolean,
    isDetailDestination: Boolean = false
): Modifier = composed {
    val sharedScope = LocalSharedTransitionScope.current
    val visibilityScope = LocalAnimatedVisibilityScope.current
    val activeUid = LocalActiveSharedHadithUid.current
    if (
        reducedMotion ||
        sharedScope == null ||
        visibilityScope == null ||
        activeUid.isNullOrBlank() ||
        activeUid != hadithUid
    ) {
        this
    } else {
        with(sharedScope) {
            this@composed.sharedBounds(
                sharedContentState = rememberSharedContentState(key = "hadith_card_$hadithUid"),
                animatedVisibilityScope = visibilityScope,
                boundsTransform = MishkatMotion.sharedBoundsTransform,
                resizeMode = if (isDetailDestination) {
                    SharedTransitionScope.ResizeMode.RemeasureToBounds
                } else {
                    SharedTransitionScope.ResizeMode.ScaleToBounds()
                }
            )
        }
    }
}

/**
 * Marks a hadith source/title label as participating in the shared element transition.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.mishkatSharedHadithTitle(
    hadithUid: String,
    reducedMotion: Boolean
): Modifier = composed {
    val sharedScope = LocalSharedTransitionScope.current
    val visibilityScope = LocalAnimatedVisibilityScope.current
    val activeUid = LocalActiveSharedHadithUid.current
    if (
        reducedMotion ||
        sharedScope == null ||
        visibilityScope == null ||
        activeUid.isNullOrBlank() ||
        activeUid != hadithUid
    ) {
        this
    } else {
        with(sharedScope) {
            this@composed.sharedElement(
                state = rememberSharedContentState(key = "hadith_title_$hadithUid"),
                animatedVisibilityScope = visibilityScope,
                boundsTransform = MishkatMotion.sharedBoundsTransform
            )
        }
    }
}

/**
 * Remembers which list item keys have already played their entrance animation
 * so recompositions and scrolling back never replay staggered animations.
 */
class StaggeredEntranceTracker {
    private val seenKeys = mutableSetOf<String>()

    fun shouldAnimate(key: String, index: Int): Boolean {
        if (index >= MishkatMotion.MAX_STAGGER_ITEMS) {
            seenKeys.add(key)
            return false
        }
        return seenKeys.add(key)
    }

    fun hasSeen(key: String): Boolean = key in seenKeys
}

@Composable
fun rememberStaggeredEntranceTracker(scopeKey: Any? = Unit): StaggeredEntranceTracker =
    remember(scopeKey) { StaggeredEntranceTracker() }

/**
 * Applies a subtle fade-in + vertical slide entrance once per item key
 * for the first [MishkatMotion.MAX_STAGGER_ITEMS] visible cards.
 */
fun Modifier.staggeredEntrance(
    key: String,
    index: Int,
    tracker: StaggeredEntranceTracker,
    reducedMotion: Boolean
): Modifier = composed {
    if (reducedMotion || index >= MishkatMotion.MAX_STAGGER_ITEMS) {
        return@composed this
    }
    val shouldPlay = remember(key, tracker) { tracker.shouldAnimate(key, index) }
    val alphaAnim = remember(key, tracker) { Animatable(if (shouldPlay) 0f else 1f) }
    val offsetPxTarget = with(LocalDensity.current) { 12.dp.toPx() }
    val offsetAnim = remember(key, tracker) { Animatable(if (shouldPlay) offsetPxTarget else 0f) }

    LaunchedEffect(key, shouldPlay) {
        if (shouldPlay) {
            val delayMs = (index.coerceAtLeast(0) * MishkatMotion.STAGGER_STEP_MS).coerceAtMost(240)
            if (delayMs > 0) delay(delayMs.toLong())
            alphaAnim.animateTo(1f, animationSpec = MishkatMotion.standardTween(MishkatMotion.STANDARD_MS))
        }
    }
    LaunchedEffect(key, shouldPlay) {
        if (shouldPlay) {
            val delayMs = (index.coerceAtLeast(0) * MishkatMotion.STAGGER_STEP_MS).coerceAtMost(240)
            if (delayMs > 0) delay(delayMs.toLong())
            offsetAnim.animateTo(
                0f,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)
            )
        }
    }

    this.graphicsLayer {
        alpha = alphaAnim.value
        translationY = offsetAnim.value
    }
}

/**
 * Lightweight nested scroll helper driving smooth collapsible header progress (0f expanded -> 1f collapsed).
 */
class CollapsibleHeaderState(
    private val maxCollapsePx: Float
) {
    var collapseOffsetPx by mutableFloatStateOf(0f)
        private set

    val collapseFraction: Float
        get() = if (maxCollapsePx <= 0f) 0f else (collapseOffsetPx / maxCollapsePx).coerceIn(0f, 1f)

    fun reset() {
        collapseOffsetPx = 0f
    }

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (maxCollapsePx <= 0f) return Offset.Zero
            val deltaY = available.y
            // Scroll down (finger drags up => deltaY < 0) collapses first
            if (deltaY < 0f && collapseOffsetPx < maxCollapsePx) {
                val next = (collapseOffsetPx - deltaY).coerceIn(0f, maxCollapsePx)
                val consumed = collapseOffsetPx - next
                collapseOffsetPx = next
                return Offset(0f, consumed)
            }
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (maxCollapsePx <= 0f) return Offset.Zero
            val deltaY = available.y
            // When list hits top or user overscrolls down (deltaY > 0), expand header smoothly
            if (deltaY > 0f && collapseOffsetPx > 0f) {
                val next = (collapseOffsetPx - deltaY).coerceIn(0f, maxCollapsePx)
                val taken = collapseOffsetPx - next
                collapseOffsetPx = next
                return Offset(0f, taken)
            }
            return Offset.Zero
        }
    }
}

@Composable
fun rememberCollapsibleHeaderState(maxCollapseDp: Dp = 88.dp): CollapsibleHeaderState {
    val maxPx = with(LocalDensity.current) { maxCollapseDp.toPx() }
    return remember(maxPx) { CollapsibleHeaderState(maxPx) }
}

fun isSystemReduceMotionEnabled(context: Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) == 0f
} catch (_: Throwable) {
    false
}

@Composable
fun rememberEffectiveReduceMotion(prefReduceMotion: Boolean): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var systemReduced by remember(context) { mutableStateOf(isSystemReduceMotionEnabled(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                systemReduced = isSystemReduceMotionEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return prefReduceMotion || systemReduced
}

/**
 * Subtle tactile feedback that naturally respects device haptic settings (never passes FLAG_IGNORE_VIEW_SETTING).
 */
fun View.performSubtleTickHaptic() {
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

fun View.performSubtleLongPressHaptic() {
    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
}

/**
 * Wraps one-shot actions (e.g., launching share intents or opening modals) to avoid duplicate
 * rapid double-tap execution within [cooldownMs].
 */
@Composable
fun rememberDebouncedAction(
    cooldownMs: Long = 320L,
    onAction: () -> Unit
): () -> Unit {
    val currentAction by rememberUpdatedState(onAction)
    var lastTriggeredAt by remember { mutableLongStateOf(0L) }
    return remember(cooldownMs) {
        {
            val now = SystemClock.elapsedRealtime()
            if (now - lastTriggeredAt >= cooldownMs) {
                lastTriggeredAt = now
                currentAction()
            }
        }
    }
}

@Composable
fun animateThemeColor(
    targetColor: Color,
    reducedMotion: Boolean,
    label: String
): State<Color> = if (reducedMotion) {
    rememberUpdatedState(targetColor)
} else {
    animateColorAsState(
        targetValue = targetColor,
        animationSpec = MishkatMotion.standardTween(MishkatMotion.STANDARD_MS),
        label = label
    )
}
