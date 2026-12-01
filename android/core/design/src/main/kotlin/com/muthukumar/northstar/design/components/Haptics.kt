package com.muthukumar.northstar.design.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

/** Haptic intensity setting (design-system haptics table): Full, Subtle (only the key moments), Off. */
enum class NsHapticsLevel { Full, Subtle, Off }

val LocalNsHapticsLevel = staticCompositionLocalOf { NsHapticsLevel.Full }

/**
 * Named haptic moments from design/docs/03-design-system.md. Each maps to the closest platform
 * constant, with fallbacks for older API levels.
 */
@Stable
class NsHaptics(private val view: View, private val level: NsHapticsLevel) {
    private fun perform(constant: Int, fallback: Int, key: Boolean) {
        if (level == NsHapticsLevel.Off || (level == NsHapticsLevel.Subtle && !key)) return
        view.performHapticFeedback(constant.takeIf { it >= 0 } ?: fallback)
    }
    private fun api(min: Int, c: Int) = if (Build.VERSION.SDK_INT >= min) c else -1

    /** A task completed. */
    fun complete() = perform(api(30, HapticFeedbackConstants.CONFIRM), HapticFeedbackConstants.VIRTUAL_KEY, key = true)
    /** A completion was undone (uncheck). */
    fun uncomplete() = perform(api(34, HapticFeedbackConstants.TOGGLE_OFF), HapticFeedbackConstants.CLOCK_TICK, key = false)
    /** A swipe crossed its action threshold. */
    fun threshold() = perform(api(34, HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE), HapticFeedbackConstants.CLOCK_TICK, key = true)
    /** Drag picked up a row. */
    fun pickUp() = perform(HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.LONG_PRESS, key = true)
    /** Drag moved across a slot / date. */
    fun tick() = perform(api(34, HapticFeedbackConstants.SEGMENT_TICK), HapticFeedbackConstants.CLOCK_TICK, key = false)
    /** Fine-grained scrubbing (time wheels). */
    fun frequentTick() = perform(api(34, HapticFeedbackConstants.SEGMENT_FREQUENT_TICK), HapticFeedbackConstants.CLOCK_TICK, key = false)
    /** Drag or swipe ended. */
    fun gestureEnd() = perform(api(30, HapticFeedbackConstants.GESTURE_END), HapticFeedbackConstants.CLOCK_TICK, key = false)
    fun toggle(on: Boolean) = perform(
        api(34, if (on) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF),
        HapticFeedbackConstants.CLOCK_TICK, key = false,
    )
    /** Quick Add saved a task. */
    fun saved() = perform(HapticFeedbackConstants.CONTEXT_CLICK, HapticFeedbackConstants.CONTEXT_CLICK, key = true)
    /** Something was refused (validation, sign-in error). */
    fun reject() = perform(api(30, HapticFeedbackConstants.REJECT), HapticFeedbackConstants.LONG_PRESS, key = true)
}

@Composable
fun rememberNsHaptics(): NsHaptics {
    val view = LocalView.current
    val level = LocalNsHapticsLevel.current
    return remember(view, level) { NsHaptics(view, level) }
}
