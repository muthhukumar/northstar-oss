package com.muthukumar.northstar.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth as fmw
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.tokens.NsMotion
import com.muthukumar.northstar.design.tokens.NsRadius
import com.muthukumar.northstar.design.tokens.NsSize
import com.muthukumar.northstar.design.tokens.NsSpace
import kotlinx.coroutines.launch

val LocalNsSparkle = androidx.compose.runtime.staticCompositionLocalOf { true }

/**
 * The task check: 22dp circle in a 48dp touch target. Completion follows design-system §9.4:
 * gold fill pops from the centre (bouncy), ring overshoots 1→1.12→1, the tick draws, a four-point
 * sparkle bursts and fades. Reduced motion: fill and tick appear at once, no sparkle.
 */
@Composable
fun TaskCheck(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    priority: Int = 4,
    square: Boolean = false,
    contentDescription: String = "Complete",
) {
    val c = Ns.colors
    val motion = Ns.motion
    val haptics = rememberNsHaptics()
    val sparkleOn = LocalNsSparkle.current && !motion.reduced
    val fill = remember { Animatable(if (checked) 1f else 0f) }
    val ring = remember { Animatable(1f) }
    val tick = remember { Animatable(if (checked) 1f else 0f) }
    val spark = remember { Animatable(0f) }
    var userToggled by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    LaunchedEffect(checked) {
        if (!userToggled || motion.reduced) {
            fill.snapTo(if (checked) 1f else 0f); tick.snapTo(if (checked) 1f else 0f); ring.snapTo(1f)
            return@LaunchedEffect
        }
        userToggled = false
        if (checked) {
            launch { fill.animateTo(1f, motion.bouncy()) }
            launch { ring.animateTo(1.12f, tween(120, easing = NsMotion.standard)); ring.animateTo(1f, motion.bouncy()) }
            launch { kotlinx.coroutines.delay(40); tick.animateTo(1f, tween(NsMotion.fastMs, easing = NsMotion.standard)) }
            if (sparkleOn) launch { kotlinx.coroutines.delay(60); spark.snapTo(0f); spark.animateTo(1f, tween(NsMotion.deliberateMs, easing = NsMotion.enter)) }
        } else {
            launch { tick.animateTo(0f, tween(NsMotion.instantMs)) }
            launch { fill.animateTo(0f, motion.snappy()) }
        }
    }
    val ringColor = when {
        checked -> c.accent
        square -> c.lineStrong
        priority == 1 -> c.accentInk
        priority == 2 -> c.priority2
        else -> c.textTertiary
    }
    val pressScale by animateFloatAsState(if (pressed) 0.9f else 1f, motion.snappy(), label = "checkPress")
    Box(
        modifier
            .size(NsSize.touchMin)
            .semantics { this.contentDescription = contentDescription }
            .toggleable(checked, interaction, indication = null, role = Role.Checkbox) {
                userToggled = true
                if (it) haptics.complete() else haptics.uncomplete()
                onCheckedChange(it)
            },
        contentAlignment = Alignment.Center,
    ) {
        val onAccent = c.onAccent
        val accent = c.accent
        Canvas(Modifier.size(44.dp)) {
            val center = Offset(size.width / 2, size.height / 2)
            val r = (if (square) 9.dp else 11.dp).toPx()
            // sparkle: four rays expanding 0→10dp beyond the ring and fading
            val sp = spark.value
            if (sp > 0f && sp < 1f) {
                val alpha = if (sp < 0.3f) sp / 0.3f else 1f - (sp - 0.3f) / 0.7f
                rotate(12f * sp, center) {
                    for (i in 0 until 4) {
                        val angle = Math.toRadians(i * 90.0 - 90.0)
                        val inner = r + 2.dp.toPx() + 4.dp.toPx() * sp
                        val outer = inner + 10.dp.toPx() * (0.4f + 0.6f * sp) * (if (i == 0) 1.3f else 1f)
                        drawLine(
                            accent.copy(alpha = alpha.coerceIn(0f, 1f)),
                            Offset(center.x + (inner * kotlin.math.cos(angle)).toFloat(), center.y + (inner * kotlin.math.sin(angle)).toFloat()),
                            Offset(center.x + (outer * kotlin.math.cos(angle)).toFloat(), center.y + (outer * kotlin.math.sin(angle)).toFloat()),
                            strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
                        )
                    }
                }
            }
            val scale = ring.value * pressScale
            val rr = r * scale
            val sw = (if (square) 1.5.dp else 1.75.dp).toPx()
            if (square) {
                val corner = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx() * scale)
                drawRoundRect(ringColor, Offset(center.x - rr + sw / 2, center.y - rr + sw / 2), androidx.compose.ui.geometry.Size(2 * rr - sw, 2 * rr - sw), corner, style = Stroke(sw))
                val f = rr * fill.value
                if (f > 0f) drawRoundRect(accent, Offset(center.x - f, center.y - f), androidx.compose.ui.geometry.Size(2 * f, 2 * f), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx() * fill.value))
            } else {
                drawCircle(ringColor, rr - sw / 2, center, style = Stroke(sw))
                if (fill.value > 0f) drawCircle(accent, rr * fill.value.coerceAtMost(1.05f), center)
            }
            // tick: path trim
            if (tick.value > 0f) {
                val u = rr / 11f
                val path = Path().apply {
                    moveTo(center.x - 4.6f * u, center.y + 0.2f * u)
                    lineTo(center.x - 1.4f * u, center.y + 3.4f * u)
                    lineTo(center.x + 4.8f * u, center.y - 3.2f * u)
                }
                val measure = PathMeasure().apply { setPath(path, false) }
                val out = Path()
                measure.getSegment(0f, measure.length * tick.value, out, true)
                drawPath(out, onAccent, style = Stroke(2.4.dp.toPx() * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

// ---------------------------------------------------------------- task row

enum class MetaTone { Normal, Today, Late, Accent, Info }

/** One item in a task row's metadata line. */
@Immutable
data class TaskMeta(
    val text: String = "",
    val icon: ImageVector? = null,
    val dot: Color? = null,
    val tone: MetaTone = MetaTone.Normal,
    val description: String? = null,
)

/**
 * A task row (list layout). Title, then a wrapping metadata line. On completion the title
 * strikes through left→right and the row fades to tertiary; the list keeps it visible for the
 * 1.2s hold before removing it (see TaskListState in the app).
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TaskRow(
    title: String,
    done: Boolean,
    onCheck: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    priority: Int = 4,
    meta: List<TaskMeta> = emptyList(),
    northStar: Boolean = false,
    selected: Boolean = false,
    recurring: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    background: Color = Color.Unspecified,
) {
    val c = Ns.colors
    val motion = Ns.motion
    val density = Ns.density
    val bg by animateColorAsState(
        when { selected -> c.accentSoft; northStar && !done -> c.accentSoft; background != Color.Unspecified -> background; else -> c.canvas }, motion.fast(), label = "rowBg",
    )
    val titleColor by animateColorAsState(if (done) c.textTertiary else c.text, motion.base(), label = "title")
    val metaBase by animateColorAsState(if (done) c.textTertiary else c.textSecondary, motion.base(), label = "meta")
    val strike = remember { Animatable(if (done) 1f else 0f) }
    LaunchedEffect(done) {
        if (motion.reduced) strike.snapTo(if (done) 1f else 0f)
        else if (done) { kotlinx.coroutines.delay(120); strike.animateTo(1f, tween(NsMotion.baseMs, easing = NsMotion.standard)) }
        else strike.animateTo(0f, tween(NsMotion.fastMs))
    }
    val interaction = remember { MutableInteractionSource() }
    val strikeColor = c.textTertiary
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = density.rowHeight)
            .clip(RoundedCornerShape(NsRadius.radiusMd))
            .background(bg)
            .combinedClickable(interaction, androidx.compose.material3.ripple(), onLongClick = onLongClick, onClick = onClick)
            .padding(start = 3.dp, end = NsSpace.space4),
        verticalAlignment = Alignment.Top,
    ) {
        // The 48dp check target overhangs the 22dp ring by 13dp; centre the ring on the first title line.
        TaskCheck(done, onCheck, Modifier.offset(y = density.rowTop + 11.dp - 24.dp), priority = priority, contentDescription = if (done) "Mark not done" else "Complete $title")
        Column(Modifier.weight(1f).padding(top = density.rowTop, bottom = density.rowBottom), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (northStar) {
                    NorthStarGlyph(Modifier.padding(end = 6.dp), size = 14.dp)
                }
                Text(
                    title.ifBlank { "Untitled" },
                    style = if (northStar) Ns.type.bodyStrong else Ns.type.body,
                    color = titleColor,
                    maxLines = if (density.compact) 1 else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.drawWithContent {
                        drawContent()
                        val s = strike.value
                        if (s > 0f) {
                            val y = size.height / 2
                            drawLine(strikeColor, Offset(0f, y), Offset(size.width * s, y), strokeWidth = 1.5.dp.toPx())
                        }
                    },
                )
            }
            if (meta.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    meta.forEach { m -> MetaItem(m, metaBase, done) }
                }
            }
        }
        if (trailing != null) Box(Modifier.padding(start = NsSpace.space2, top = 2.dp)) { trailing() }
    }
}

@Composable
private fun MetaItem(m: TaskMeta, base: Color, done: Boolean) {
    val c = Ns.colors
    val color = if (done) base else when (m.tone) {
        MetaTone.Normal -> base; MetaTone.Today -> c.accentInk; MetaTone.Late -> c.danger; MetaTone.Accent -> c.accentInk; MetaTone.Info -> c.info
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = if (m.description != null) Modifier.semantics { contentDescription = m.description } else Modifier,
    ) {
        if (m.dot != null) { ColorDot(m.dot, Modifier.padding(end = 6.dp)) }
        if (m.icon != null) NsIcon(m.icon, Modifier.padding(end = if (m.text.isEmpty()) 0.dp else 4.dp), tint = color, size = 14.dp)
        if (m.text.isNotEmpty()) Text(m.text, style = Ns.type.footnote, color = color, maxLines = 1)
    }
}

/** Placeholder row shown while the first snapshot loads. A single gentle shimmer, not a loop of spinners. */
@Composable
fun TaskRowSkeleton(modifier: Modifier = Modifier, widthFraction: Float = 0.6f) {
    val c = Ns.colors
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = NsSpace.space4, vertical = 17.dp), horizontalArrangement = Arrangement.spacedBy(NsSpace.space3)) {
        Box(Modifier.size(22.dp).clip(RoundedCornerShape(11.dp)).background(c.surface))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.padding(top = 3.dp).fmw(widthFraction).height(14.dp).clip(RoundedCornerShape(6.dp)).background(c.surface))
            Box(Modifier.fmw(widthFraction * 0.5f).height(10.dp).clip(RoundedCornerShape(6.dp)).background(c.surface))
        }
    }
}

