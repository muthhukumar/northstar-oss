package com.muthukumar.northstar.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.tokens.NsRadius
import com.muthukumar.northstar.design.tokens.NsSize
import com.muthukumar.northstar.design.tokens.NsSpace

// ---------------------------------------------------------------- press feedback

/** Scales the element down slightly while pressed, springing back on release. */
fun Modifier.pressScale(interaction: MutableInteractionSource, pressed: Float = 0.96f): Modifier = composed {
    val isPressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) pressed else 1f, Ns.motion.bouncy(), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Gold focus ring for keyboard / switch-access focus. */
fun Modifier.focusRing(interaction: MutableInteractionSource, shape: androidx.compose.ui.graphics.Shape): Modifier = composed {
    val focused by interaction.collectIsFocusedAsState()
    if (focused) border(2.dp, Ns.colors.focusRing, shape) else this
}

// ---------------------------------------------------------------- icons

@Composable
fun NsIcon(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = Ns.colors.textSecondary, size: Dp = NsSize.iconMd, contentDescription: String? = null) {
    Icon(icon, contentDescription, modifier.size(size), tint = tint)
}

private val northStarPath = PathParser().parsePathString("M12 1.44Q12.96 11.04 20.16 12Q12.96 12.96 12 20.16Q11.04 12.96 3.84 12Q11.04 11.04 12 1.44Z").toPath()

/** The north star: four-point star with a longer north ray. Filled. */
@Composable
fun NorthStarGlyph(modifier: Modifier = Modifier, color: Color = Ns.colors.accentInk, size: Dp = NsSize.iconMd) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 24f
        drawContext.transform.scale(s, s, Offset.Zero)
        drawPath(northStarPath, color)
    }
}

// ---------------------------------------------------------------- button

enum class NsButtonKind { Primary, Secondary, Ghost, Destructive }

@Composable
fun NsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: NsButtonKind = NsButtonKind.Primary,
    small: Boolean = false,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
) {
    val c = Ns.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(NsRadius.radiusSm)
    val bg = when (kind) { NsButtonKind.Primary -> c.accent; NsButtonKind.Secondary -> c.surface; else -> Color.Transparent }
    val fg = when (kind) { NsButtonKind.Primary -> c.onAccent; NsButtonKind.Destructive -> c.danger; else -> c.text }
    val alpha by animateFloatAsState(if (enabled) 1f else 0.38f, Ns.motion.fast(), label = "btnAlpha")
    Row(
        modifier
            .pressScale(interaction)
            .graphicsLayer { this.alpha = alpha }
            .heightIn(min = if (small) 32.dp else 48.dp)
            .clip(shape)
            .background(bg)
            .then(if (kind == NsButtonKind.Secondary) Modifier.border(1.dp, c.line, shape) else Modifier)
            .focusRing(interaction, shape)
            .clickable(interaction, androidx.compose.material3.ripple(color = fg), enabled = enabled && !loading, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (small) NsSpace.space3 else NsSpace.space5),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            StarSpinner(color = fg, size = 16.dp)
            Spacer(Modifier.width(NsSpace.space2))
        } else if (icon != null) {
            NsIcon(icon, tint = fg, size = if (small) 16.dp else 18.dp)
            Spacer(Modifier.width(NsSpace.space2))
        }
        Text(text, style = (if (small) Ns.type.footnote else Ns.type.body).copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = fg, maxLines = 1)
    }
}

/** Loading indicator: the north star, twinkling (scale + fade). Not a spinner wheel. */
@Composable
fun StarSpinner(modifier: Modifier = Modifier, color: Color = Ns.colors.accentInk, size: Dp = 20.dp) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "twinkle")
    val reduced = Ns.motion.reduced
    val s by t.animateFloat(
        0.72f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(tween(if (reduced) 1 else 700, easing = com.muthukumar.northstar.design.tokens.NsMotion.standard), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "twinkleScale",
    )
    NorthStarGlyph(modifier.graphicsLayer { scaleX = s; scaleY = s; alpha = 0.55f + 0.45f * (s - 0.72f) / 0.28f }, color, size)
}

// ---------------------------------------------------------------- chip

@Composable
fun NsChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    color: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = Ns.colors
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (selected) c.accentSoft else c.surface, Ns.motion.snappy(), label = "chipBg")
    val border by animateColorAsState(if (selected) c.accent else c.line, Ns.motion.fast(), label = "chipBorder")
    val fg = color ?: if (selected) c.accentInk else c.textSecondary
    val shape = RoundedCornerShape(NsRadius.radiusFull)
    Row(
        modifier
            .pressScale(interaction, 0.94f)
            .height(32.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .then(if (onClick != null) Modifier.clickable(interaction, androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = NsSpace.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        leading?.invoke()
        if (icon != null) NsIcon(icon, tint = fg, size = 14.dp)
        Text(text, style = Ns.type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = fg, maxLines = 1)
    }
}

/** Small coloured dot for projects / areas. */
@Composable
fun ColorDot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

// ---------------------------------------------------------------- switch

@Composable
/** [label] names the switch for TalkBack (the row text beside it isn't part of the toggle). */
fun NsSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, label: String? = null) {
    val c = Ns.colors
    val haptics = rememberNsHaptics()
    val motion = Ns.motion
    val track by animateColorAsState(if (checked) c.accent else Color.Transparent, motion.fast(), label = "track")
    val thumbColor by animateColorAsState(if (checked) c.onAccent else c.textSecondary, motion.fast(), label = "thumb")
    val thumbSize by animateDpAsState(if (checked) 24.dp else 16.dp, motion.snappy(), label = "thumbSize")
    // The thumb's centre travels the full track: 16dp (off, 8dp from the left edge) → 36dp (on, 4dp from the right).
    val thumbCenter by animateDpAsState(if (checked) 36.dp else 16.dp, motion.snappy(), label = "thumbX")
    val shape = RoundedCornerShape(NsRadius.radiusFull)
    Box(
        modifier
            .size(52.dp, 32.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .clip(shape)
            .background(track)
            .then(if (!checked) Modifier.border(2.dp, c.lineStrong, shape) else Modifier)
            .toggleable(checked, enabled = enabled, role = Role.Switch) { haptics.toggle(it); onCheckedChange(it) }
                .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
    ) {
        Box(
            Modifier
                .offset(x = thumbCenter - thumbSize / 2, y = (32.dp - thumbSize) / 2)
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

// ---------------------------------------------------------------- segmented control

@Composable
fun NsSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Ns.colors
    val haptics = rememberNsHaptics()
    val shape = RoundedCornerShape(NsRadius.radiusSm)
    BoxWithConstraints(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.line, shape)
            .padding(3.dp),
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * selected, Ns.motion.snappy(), label = "seg")
        Box(
            Modifier.offset(x = x).width(w).fillMaxHeight()
                .clip(RoundedCornerShape(8.dp)).background(c.overlay).border(1.dp, c.line, RoundedCornerShape(8.dp)),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { i, label ->
                val fg by animateColorAsState(if (i == selected) c.text else c.textSecondary, Ns.motion.fast(), label = "segFg")
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp))
                        .selectable(i == selected, role = Role.Tab) { if (i != selected) { haptics.tick(); onSelect(i) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = Ns.type.footnote.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- text field

@Composable
fun NsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    error: String? = null,
    help: String? = null,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onIme: () -> Unit = {},
    singleLine: Boolean = true,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = Ns.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val border by animateColorAsState(
        when { error != null -> c.danger; focused -> c.accentInk; else -> c.line }, Ns.motion.fast(), label = "fieldBorder",
    )
    val shape = RoundedCornerShape(NsRadius.radiusSm)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) Text(label, style = Ns.type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = c.textSecondary)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = Ns.type.body.copy(color = c.text),
            cursorBrush = SolidColor(c.accent),
            interactionSource = interaction,
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType, imeAction = imeAction),
            keyboardActions = KeyboardActions(onAny = { onIme() }),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(c.surface).border(1.dp, border, shape)
                        .padding(start = NsSpace.space4, end = if (trailing != null) NsSpace.space1 else NsSpace.space4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).padding(vertical = 13.dp)) {
                        if (value.isEmpty()) Text(placeholder, style = Ns.type.body, color = c.textTertiary)
                        inner()
                    }
                    trailing?.invoke()
                }
            },
        )
        AnimatedVisibility(error != null || help != null, enter = fadeIn(Ns.motion.fast()) + expandVertically(Ns.motion.snappy()), exit = fadeOut(Ns.motion.fast()) + shrinkVertically(Ns.motion.snappy())) {
            Text(error ?: help ?: "", style = Ns.type.caption, color = if (error != null) c.danger else c.textTertiary)
        }
    }
}

// ---------------------------------------------------------------- banner

enum class NsBannerKind { Info, Danger, Accent }

@Composable
fun NsBanner(
    text: String,
    modifier: Modifier = Modifier,
    kind: NsBannerKind = NsBannerKind.Info,
    title: String? = null,
    icon: ImageVector = com.muthukumar.northstar.design.icons.NsIcons.Info,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = Ns.colors
    val (bg, ic) = when (kind) { NsBannerKind.Info -> c.infoSoft to c.info; NsBannerKind.Danger -> c.dangerSoft to c.danger; NsBannerKind.Accent -> c.accentSoft to c.accent }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(NsRadius.radiusMd)).background(bg).padding(horizontal = NsSpace.space4, vertical = NsSpace.space3),
        horizontalArrangement = Arrangement.spacedBy(NsSpace.space3),
    ) {
        NsIcon(icon, Modifier.padding(top = 1.dp), tint = ic, size = 18.dp)
        Column(Modifier.weight(1f)) {
            if (title != null) Text(title, style = Ns.type.callout.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = c.text)
            Text(text, style = Ns.type.callout, color = c.text)
            if (actions != null) Row(Modifier.padding(top = NsSpace.space2), horizontalArrangement = Arrangement.spacedBy(NsSpace.space2), content = actions)
        }
    }
}

// ---------------------------------------------------------------- empty state

/** Star over a horizon line, with a title and one helpful line. */
@Composable
fun NsEmptyState(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val c = Ns.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = NsSpace.space4, vertical = NsSpace.space10),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NsSpace.space3),
    ) {
        Box(Modifier.size(120.dp, 56.dp)) {
            val line = c.lineStrong
            Canvas(Modifier.matchParentSize()) {
                drawLine(line, Offset(0f, size.height - 6f), Offset(size.width, size.height - 6f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
            }
            NorthStarGlyph(Modifier.align(Alignment.TopCenter), size = 28.dp)
        }
        Text(title, style = Ns.type.title3, color = c.text, textAlign = TextAlign.Center)
        Text(body, style = Ns.type.callout, color = c.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 280.dp))
        action?.invoke()
    }
}


// ---------------------------------------------------------------- progress ring

@Composable
fun NsProgressRing(progress: Float, modifier: Modifier = Modifier, size: Dp = 40.dp, stroke: Dp = 2.dp, center: (@Composable () -> Unit)? = null) {
    val c = Ns.colors
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), Ns.motion.gentle(), label = "ring")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val sw = stroke.toPx()
            val inset = sw / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - sw, this.size.height - sw)
            drawArc(c.line, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(sw))
            drawArc(c.accentInk, -90f, 360f * p, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round))
        }
        center?.invoke()
    }
}

// ---------------------------------------------------------------- section header & list rows

/** Group header inside a list ("FROM EARLIER", "TODAY"), with an optional action link on the right. */
@Composable
fun NsSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Ns.colors.textTertiary,
    leading: (@Composable () -> Unit)? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    trailing: String? = null,
) {
    Row(modifier.fillMaxWidth().heightIn(min = 36.dp).padding(start = NsSpace.space4, end = NsSpace.space4, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        leading?.let { Box(Modifier.padding(end = 6.dp)) { it() } }
        Text(text.uppercase(), style = Ns.type.overline, color = color, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) Text(trailing, style = Ns.type.caption, color = Ns.colors.textTertiary)
        if (action != null && onAction != null) {
            Text(
                action, style = Ns.type.footnote.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = Ns.colors.accentInk,
                modifier = Modifier.clip(RoundedCornerShape(NsRadius.radiusXs)).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
    }
}

/** A settings / browse list row: icon, label, value, chevron. */
@Composable
fun NsListRow(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = Ns.colors.textSecondary,
    leading: (@Composable () -> Unit)? = null,
    value: String? = null,
    chevron: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    labelColor: Color = Ns.colors.text,
    onClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp)
            .then(if (onClick != null) Modifier.clickable(interaction, androidx.compose.material3.ripple(), onClick = onClick) else Modifier)
            .padding(horizontal = NsSpace.space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NsSpace.space3),
    ) {
        leading?.invoke() ?: icon?.let { NsIcon(it, tint = iconTint) }
        Text(label, style = Ns.type.body, color = labelColor, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (value != null) Text(value, style = Ns.type.footnote, color = Ns.colors.textTertiary, maxLines = 1)
        trailing?.invoke()
        if (chevron && onClick != null) NsIcon(com.muthukumar.northstar.design.icons.NsIcons.ChevronRight, tint = Ns.colors.textTertiary, size = 18.dp)
    }
}

@Composable
fun NsDivider(modifier: Modifier = Modifier, inset: Dp = 0.dp) {
    Box(modifier.padding(start = inset).fillMaxWidth().height(1.dp).background(Ns.colors.lineSubtle))
}

