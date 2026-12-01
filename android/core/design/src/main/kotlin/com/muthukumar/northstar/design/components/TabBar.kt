package com.muthukumar.northstar.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns

private val BarShape = RoundedCornerShape(50)
private val BarHeight = 64.dp

/**
 * The hovering tab bar (after Atlas): a rounded bar floating above the gesture bar with every tab
 * visible (icon over label) and a soft pill that slides to the open tab, then the gold + as its own
 * circle. When something can be undone, an "Undo" pill appears between them (after Daybook) with a
 * line around its border that runs down until the undo expires; the bar narrows to make room.
 */
@Composable
fun NsTabBar(
    items: List<NsNavItem>,
    selected: String,
    onSelect: (String) -> Unit,
    onCapture: () -> Unit,
    undo: NsSnackbarState,
    modifier: Modifier = Modifier,
) {
    val motion = Ns.motion
    val shown = undo.current
    // Keep the last entry while the pill animates out.
    var last by remember { mutableStateOf(shown) }
    if (shown != null) last = shown
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Bar(items, selected, onSelect, Modifier.weight(1f))
        AnimatedVisibility(
            shown != null,
            enter = expandHorizontally(if (motion.reduced) tween(0) else spring(dampingRatio = 0.85f, stiffness = 600f, visibilityThreshold = IntSize.VisibilityThreshold), expandFrom = Alignment.Start) +
                scaleIn(if (motion.reduced) tween(0) else spring(dampingRatio = 0.6f, stiffness = 600f), initialScale = 0.6f) + fadeIn(tween(140)),
            exit = shrinkHorizontally(if (motion.reduced) tween(0) else spring(dampingRatio = 1f, stiffness = 600f, visibilityThreshold = IntSize.VisibilityThreshold), shrinkTowards = Alignment.Start) +
                scaleOut(tween(160), targetScale = 0.6f) + fadeOut(tween(120)),
            label = "undo",
        ) {
            last?.let { s -> Box(Modifier.padding(start = 8.dp)) { UndoPill(s) { s.onAction?.invoke(); undo.dismiss(s.id) } } }
        }
        Spacer(Modifier.width(8.dp))
        AddCircle(onCapture)
    }
}

@Composable
private fun Bar(items: List<NsNavItem>, selected: String, onSelect: (String) -> Unit, modifier: Modifier) {
    val c = Ns.colors
    val haptics = rememberNsHaptics()
    val index = items.indexOfFirst { it.key == selected }.coerceAtLeast(0)
    BoxWithConstraints(
        modifier
            .height(BarHeight)
            .shadow(10.dp, BarShape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
            .clip(BarShape)
            .background(c.raised)
            .border(1.dp, c.line, BarShape)
            .padding(5.dp),
    ) {
        val w = maxWidth / items.size
        val x by animateDpAsState(w * index, Ns.motion.snappy(), label = "tabPill")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().clip(BarShape).background(c.text.copy(alpha = 0.08f)))
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            items.forEach { item ->
                val active = item.key == selected
                val fg by animateColorAsState(if (active) c.text else c.textTertiary, Ns.motion.fast(), label = "tabFg")
                val iconTint by animateColorAsState(if (active) c.accentInk else c.textTertiary, Ns.motion.fast(), label = "tabIcon")
                val interaction = remember { MutableInteractionSource() }
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(BarShape)
                        .pressScale(interaction, 0.92f)
                        .selectable(active, interaction, null, role = Role.Tab) { if (!active) haptics.tick(); onSelect(item.key) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box {
                        if (item.northStar) NorthStarGlyph(color = iconTint, size = 22.dp)
                        else if (item.icon != null) NsIcon(item.icon, tint = iconTint, size = 22.dp)
                        if (item.badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-1).dp).size(7.dp).clip(CircleShape).background(c.accent))
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.label, maxLines = 1, color = fg,
                        style = Ns.type.caption.copy(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
                    )
                }
            }
        }
    }
}

/** "Undo" in a pill whose border is a line running down (clockwise from the top) until the undo expires. */
@Composable
private fun UndoPill(s: NsSnack, onUndo: () -> Unit) {
    val c = Ns.colors
    // The snack's id is its creation time (nanoTime), so the line keeps its place if the bar hides and returns.
    var remaining by remember(s.id) { mutableFloatStateOf(1f) }
    LaunchedEffect(s.id) {
        while (remaining > 0f) withFrameNanos { now -> remaining = (1f - (now - s.id) / (s.durationMs * 1_000_000f)).coerceIn(0f, 1f) }
    }
    val interaction = remember { MutableInteractionSource() }
    val track = c.line
    val ring = c.accentInk
    val path = remember { Path() }
    val seg = remember { Path() }
    val measure = remember { PathMeasure() }
    Box(
        Modifier
            .pressScale(interaction, 0.88f)
            .height(48.dp)
            .shadow(8.dp, BarShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
            .clip(BarShape)
            .background(c.raised)
            .clickable(interaction, androidx.compose.material3.ripple(), role = Role.Button, onClick = onUndo)
            .semantics { contentDescription = "Undo: ${s.message}"; liveRegion = LiveRegionMode.Polite }
            .drawWithContent {
                drawContent()
                val sw = 2.dp.toPx()
                val i = sw / 2 + 1.dp.toPx()
                val h = size.height - 2 * i
                val r = h / 2
                val l = i; val t = i; val rgt = size.width - i; val b = size.height - i
                path.reset()
                path.moveTo(size.width / 2, t)
                path.lineTo(rgt - r, t)
                path.arcTo(Rect(rgt - h, t, rgt, b), -90f, 180f, false)
                path.lineTo(l + r, b)
                path.arcTo(Rect(l, t, l + h, b), 90f, 180f, false)
                path.close()
                drawPath(path, track, style = Stroke(sw))
                measure.setPath(path, false)
                seg.reset()
                measure.getSegment(0f, measure.length * remaining, seg, true)
                drawPath(seg, ring, style = Stroke(sw, cap = StrokeCap.Round))
            }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("Undo", style = Ns.type.callout.copy(fontWeight = FontWeight.SemiBold), color = c.text, maxLines = 1)
    }
}

/** The gold + that opens New task. */
@Composable
private fun AddCircle(onClick: () -> Unit) {
    val c = Ns.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .pressScale(interaction, 0.86f)
            .size(56.dp)
            .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
            .clip(CircleShape)
            .background(c.accent)
            .clickable(interaction, androidx.compose.material3.ripple(color = c.onAccent), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "New task" },
        contentAlignment = Alignment.Center,
    ) { NsIcon(NsIcons.Plus, tint = c.onAccent, size = 24.dp) }
}
