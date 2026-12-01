package com.muthukumar.northstar.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.tokens.NsRadius
import kotlinx.coroutines.launch

private enum class SwipeZone { None, Right, Left, LongLeft }

/**
 * Swipe actions (design-system §9.6): right = complete (gold track), left = schedule (info track),
 * long left = delete (danger track). Crossing 30% of the width fires a threshold haptic and saturates
 * the track; releasing past it commits. Right and long-left fly the row out before calling back.
 * Pass null for an action to disable that direction.
 */
@Composable
fun SwipeActions(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onComplete: (() -> Unit)? = null,
    onSchedule: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (!enabled || (onComplete == null && onSchedule == null && onDelete == null)) { Box(modifier) { content() }; return }
    val c = Ns.colors
    val motion = Ns.motion
    val haptics = rememberNsHaptics()
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var zone by remember { mutableStateOf(SwipeZone.None) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = with(density) { maxWidth.toPx() }
        fun zoneFor(x: Float) = when {
            x > width * 0.3f && onComplete != null -> SwipeZone.Right
            x < -width * 0.6f && onDelete != null -> SwipeZone.LongLeft
            x < -width * 0.3f && (onSchedule != null || onDelete != null) -> if (onSchedule != null) SwipeZone.Left else SwipeZone.LongLeft
            else -> SwipeZone.None
        }
        val x = offset.value
        val active = zone != SwipeZone.None
        val track by animateColorAsState(
            when {
                x > 0 -> if (active) c.accent else c.accentSoft
                x < 0 && zone == SwipeZone.LongLeft -> c.danger
                x < 0 -> if (active) c.info else c.infoSoft
                else -> Color.Transparent
            }, motion.fast(), label = "track",
        )
        val iconScale by animateFloatAsState(if (active) 1f else 0.8f, motion.bouncy(), label = "swipeIcon")
        val iconTint = when {
            x > 0 -> if (active) c.onAccent else c.accentInk
            zone == SwipeZone.LongLeft -> c.onAccent
            active -> c.canvas
            else -> c.info
        }
        if (x != 0f) {
            Box(Modifier.matchParentSize().padding(horizontal = 4.dp).clip(RoundedCornerShape(NsRadius.radiusMd)).background(track)) {
                val icon = when { x > 0 -> NsIcons.Check; zone == SwipeZone.LongLeft -> NsIcons.Trash2; else -> NsIcons.Calendar }
                NsIcon(
                    icon,
                    Modifier.align(if (x > 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 24.dp)
                        .graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                    tint = iconTint, size = 22.dp,
                )
            }
        }
        Box(
            Modifier
                .graphicsLayer { translationX = offset.value }
                .pointerInput(onComplete, onSchedule, onDelete, width) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val z = zoneFor(offset.value)
                            scope.launch {
                                when (z) {
                                    SwipeZone.Right -> { offset.animateTo(width, motion.drag()); onComplete?.invoke(); offset.snapTo(0f) }
                                    SwipeZone.LongLeft -> { offset.animateTo(-width, motion.drag()); onDelete?.invoke(); offset.snapTo(0f) }
                                    SwipeZone.Left -> { offset.animateTo(0f, motion.snappy()); onSchedule?.invoke() }
                                    SwipeZone.None -> offset.animateTo(0f, motion.snappy())
                                }
                                zone = SwipeZone.None
                            }
                            haptics.gestureEnd()
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f, motion.snappy()) }; zone = SwipeZone.None },
                    ) { change, drag ->
                        change.consume()
                        val next = (offset.value + drag).let {
                            when {
                                it > 0 && onComplete == null -> 0f
                                it < 0 && onSchedule == null && onDelete == null -> 0f
                                else -> it
                            }
                        }
                        scope.launch { offset.snapTo(next) }
                        val z = zoneFor(next)
                        if (z != zone) {
                            if (z != SwipeZone.None) haptics.threshold() else haptics.tick()
                            zone = z
                        }
                    }
                },
        ) { content() }
    }
}
