package com.example.mishkat.ui.components.spotlight

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

data class RegisteredSpotlightTarget(
    val rect: Rect,
    val cornerRadiusDp: Float
)

/**
 * Controller managing the manual glassmorphic spotlight walkthrough.
 * Strictly manual navigation (no auto-timers), dynamic filtering of hidden/missing
 * targets, automatic renumbering (`01 / N`), and 1:1 anchor binding via [SpotlightStep.targetKey].
 */
@Stable
class SpotlightTourController(
    val steps: List<SpotlightStep> = MishkatSpotlightSteps.all,
    private val onNavigateToScreen: (SpotlightScreen) -> Unit = {},
    private val onFinishedOrSkipped: () -> Unit = {}
) {
    var isActive by mutableStateOf(false)
        private set

    var activeSteps by mutableStateOf<List<SpotlightStep>>(steps)
        private set

    var currentIndex by mutableIntStateOf(0)
        private set

    val targets = mutableStateMapOf<String, RegisteredSpotlightTarget>()

    val currentStep: SpotlightStep?
        get() = if (isActive && currentIndex in activeSteps.indices) activeSteps[currentIndex] else null

    val totalSteps: Int get() = activeSteps.size
    val isFirstStep: Boolean get() = currentIndex <= 0
    val isLastStep: Boolean get() = currentIndex >= activeSteps.lastIndex

    var scrollRequestToken by mutableIntStateOf(0)
        private set

    private var lastNavDirection: Int = 1
    private var activeScreenCallback: ((SpotlightScreen) -> Unit)? = null
    private var activeFinishCallback: (() -> Unit)? = null
    private var activeStepVisibilityFilter: ((SpotlightStep) -> Boolean)? = null

    fun bindCallbacks(
        onNavigate: (SpotlightScreen) -> Unit,
        onFinish: () -> Unit,
        isStepVisible: ((SpotlightStep) -> Boolean)? = null
    ) {
        activeScreenCallback = onNavigate
        activeFinishCallback = onFinish
        activeStepVisibilityFilter = isStepVisible
    }

    fun registerTarget(key: String, rect: Rect, cornerRadiusDp: Float) {
        if (rect.isEmpty || rect.width <= 1f || rect.height <= 1f) {
            if (targets.containsKey(key)) {
                targets.remove(key)
            }
            return
        }
        val next = RegisteredSpotlightTarget(rect, cornerRadiusDp)
        if (targets[key] != next) {
            targets[key] = next
        }
    }

    fun unregisterTarget(key: String) {
        if (targets.containsKey(key)) {
            targets.remove(key)
        }
    }

    fun hasValidTarget(key: String): Boolean {
        val rect = targets[key]?.rect ?: return false
        return !rect.isEmpty && rect.width > 1f && rect.height > 1f
    }

    /**
     * Starts the walkthrough after filtering out steps whose target sections are hidden
     * in the current UI state, so the step counter (`01 / N`) matches only visible targets.
     */
    fun start(
        fromBeginning: Boolean = true,
        isStepVisibleOverride: ((SpotlightStep) -> Boolean)? = null
    ) {
        val predicate = isStepVisibleOverride ?: activeStepVisibilityFilter
        val filtered = if (predicate != null) {
            steps.filter { step ->
                !step.requiresTarget || predicate(step) || hasValidTarget(step.targetKey)
            }
        } else {
            steps
        }
        if (filtered.isEmpty()) {
            isActive = false
            return
        }
        activeSteps = filtered
        if (fromBeginning || currentIndex !in activeSteps.indices) {
            currentIndex = 0
        }
        lastNavDirection = 1
        isActive = true
        notifyNavigate(activeSteps[currentIndex].screen)
        scrollRequestToken++
    }

    fun next() {
        if (!isActive) return
        if (currentIndex < activeSteps.lastIndex) {
            val prevScreen = activeSteps[currentIndex].screen
            lastNavDirection = 1
            currentIndex++
            val nextScreen = activeSteps[currentIndex].screen
            if (nextScreen != prevScreen) {
                notifyNavigate(nextScreen)
            }
            scrollRequestToken++
        } else {
            finish()
        }
    }

    fun previous() {
        if (!isActive) return
        if (currentIndex > 0) {
            val prevScreen = activeSteps[currentIndex].screen
            lastNavDirection = -1
            currentIndex--
            val nextScreen = activeSteps[currentIndex].screen
            if (nextScreen != prevScreen) {
                notifyNavigate(nextScreen)
            }
            scrollRequestToken++
        }
    }

    /**
     * Removes the step at [currentIndex] when its anchor target is confirmed absent/empty
     * in the active screen, renumbering `01 / N` cleanly and advancing in [lastNavDirection].
     */
    fun skipCurrentUnavailableStep(direction: Int = lastNavDirection) {
        if (!isActive || currentIndex !in activeSteps.indices) return
        val removed = activeSteps[currentIndex]
        if (!removed.requiresTarget) return
        val updated = activeSteps.toMutableList().apply { removeAt(currentIndex) }
        if (updated.isEmpty()) {
            finish()
            return
        }
        activeSteps = updated
        val nextIndex = if (direction < 0) {
            (currentIndex - 1).coerceIn(0, updated.lastIndex)
        } else {
            currentIndex.coerceIn(0, updated.lastIndex)
        }
        currentIndex = nextIndex
        val nextStep = updated[currentIndex]
        if (nextStep.screen != removed.screen) {
            notifyNavigate(nextStep.screen)
        }
        scrollRequestToken++
    }

    fun skip() {
        if (!isActive) return
        isActive = false
        notifyFinish()
    }

    fun finish() {
        if (!isActive) return
        isActive = false
        notifyFinish()
    }

    fun requestCenterCurrentTarget() {
        scrollRequestToken++
    }

    private fun notifyNavigate(screen: SpotlightScreen) {
        (activeScreenCallback ?: onNavigateToScreen).invoke(screen)
    }

    private fun notifyFinish() {
        (activeFinishCallback ?: onFinishedOrSkipped).invoke()
    }
}

val LocalSpotlightController = compositionLocalOf<SpotlightTourController?> { null }

/**
 * Registers a Composable's root bounds with the active [SpotlightTourController].
 */
fun Modifier.spotlightTarget(
    controller: SpotlightTourController?,
    key: String,
    cornerRadiusDp: Float = 18f
): Modifier {
    if (controller == null) return this
    return this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            controller.registerTarget(key, coords.boundsInRoot(), cornerRadiusDp)
        }
    }
}

@Composable
fun Modifier.spotlightTarget(
    key: String,
    cornerRadiusDp: Float = 18f
): Modifier {
    val controller = LocalSpotlightController.current
    DisposableEffect(controller, key) {
        onDispose {
            controller?.unregisterTarget(key)
        }
    }
    return this.spotlightTarget(controller, key, cornerRadiusDp)
}
