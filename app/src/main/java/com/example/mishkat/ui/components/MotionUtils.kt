package com.example.mishkat.ui.components

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Provides the effective reduce-motion flag (app preference OR OS animator scale == 0).
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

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
        animationSpec = tween(durationMillis = 220),
        label = label
    )
}
