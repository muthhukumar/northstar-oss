package com.muthukumar.northstar.design.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ripple
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muthukumar.northstar.design.R
import com.muthukumar.northstar.design.tokens.DaylightColors
import com.muthukumar.northstar.design.tokens.NightColors
import com.muthukumar.northstar.design.tokens.NorthstarColors
import com.muthukumar.northstar.design.tokens.NorthstarType
import com.muthukumar.northstar.design.tokens.NsMotion
import com.muthukumar.northstar.design.tokens.NsSize
import com.muthukumar.northstar.design.tokens.northstarType

/** Geist and Geist Mono ship as variable fonts; each weight is an instance of the same file. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun variableFamily(res: Int) = FontFamily(
    listOf(400, 500, 600, 700).map { w ->
        Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

object NsFonts {
    val Sans = variableFamily(R.font.geist_variable)
    val Mono = variableFamily(R.font.geist_mono_variable)
}

enum class NsMode { Night, Daylight }

/** Colour family; each has a dark (Night) and light (Daylight) variant. */
enum class NsPalette { Northstar, Geist }

fun colorsFor(palette: NsPalette, mode: NsMode): NorthstarColors = when (palette) {
    NsPalette.Northstar -> if (mode == NsMode.Night) NightColors else DaylightColors
    NsPalette.Geist -> if (mode == NsMode.Night) com.muthukumar.northstar.design.tokens.GeistDarkColors else com.muthukumar.northstar.design.tokens.GeistLightColors
}

val LocalNsPalette = staticCompositionLocalOf { NsPalette.Northstar }

/** Row height and paddings for the Comfortable / Compact density setting. */
@Immutable
data class NsDensity(val compact: Boolean) {
    val rowHeight: Dp get() = if (compact) NsSize.touchMin else NsSize.rowComfortable
    /** Space above the first title line / below the last metadata line. */
    val rowTop: Dp get() = if (compact) 13.dp else 17.dp
    val rowBottom: Dp get() = if (compact) 11.dp else 15.dp
}

/** Motion: springs and durations from the tokens, collapsing to fades when reduce motion is on. */
@Immutable
class NsMotionScheme(val reduced: Boolean) {
    fun <T> snappy(): FiniteAnimationSpec<T> = if (reduced) tween(0) else spring(NsMotion.snappyDamping, NsMotion.snappyStiffness)
    fun <T> bouncy(): FiniteAnimationSpec<T> = if (reduced) tween(0) else spring(NsMotion.bouncyDamping, NsMotion.bouncyStiffness)
    fun <T> gentle(): FiniteAnimationSpec<T> = if (reduced) tween(NsMotion.fastMs) else spring(NsMotion.gentleDamping, NsMotion.gentleStiffness)
    fun <T> drag(): FiniteAnimationSpec<T> = spring(NsMotion.dragDamping, NsMotion.dragStiffness)
    fun <T> fast(): FiniteAnimationSpec<T> = tween(if (reduced) 0 else NsMotion.fastMs, easing = NsMotion.standard)
    fun <T> base(): FiniteAnimationSpec<T> = tween(if (reduced) 0 else NsMotion.baseMs, easing = NsMotion.standard)
    fun <T> enter(): FiniteAnimationSpec<T> = tween(if (reduced) NsMotion.fastMs else NsMotion.baseMs, easing = NsMotion.enter)
    fun <T> exit(): FiniteAnimationSpec<T> = tween(if (reduced) NsMotion.instantMs else NsMotion.fastMs, easing = NsMotion.exit)
    /**
     * Fade-through for swapping whole content (tabs, layouts, loading → list): the old content leaves first,
     * then the new arrives, so two half-transparent layouts never sit on top of each other.
     */
    fun fadeThroughIn(): androidx.compose.animation.EnterTransition =
        androidx.compose.animation.fadeIn(tween(if (reduced) 0 else 210, delayMillis = if (reduced) 0 else 90, easing = NsMotion.enter))
    fun fadeThroughOut(): androidx.compose.animation.ExitTransition =
        androidx.compose.animation.fadeOut(tween(if (reduced) 0 else 90, easing = NsMotion.exit))
    /** Used for colour cross-fades (theme switch, selection tint). */
    fun <T> color(): FiniteAnimationSpec<T> = tween(if (reduced) 0 else NsMotion.slowMs, easing = NsMotion.standard)
}

val LocalNsColors = staticCompositionLocalOf { NightColors }
val LocalNsType = staticCompositionLocalOf { northstarType(FontFamily.Default, FontFamily.Monospace) }
val LocalNsMode = staticCompositionLocalOf { NsMode.Night }
val LocalNsDensity = staticCompositionLocalOf { NsDensity(compact = false) }
val LocalNsMotion = staticCompositionLocalOf { NsMotionScheme(reduced = false) }

object Ns {
    val colors: NorthstarColors @Composable @ReadOnlyComposable get() = LocalNsColors.current
    val type: NorthstarType @Composable @ReadOnlyComposable get() = LocalNsType.current
    val mode: NsMode @Composable @ReadOnlyComposable get() = LocalNsMode.current
    val density: NsDensity @Composable @ReadOnlyComposable get() = LocalNsDensity.current
    val motion: NsMotionScheme @Composable @ReadOnlyComposable get() = LocalNsMotion.current
}

@Composable
fun systemReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            .getOrDefault(false)
    }
}

/**
 * The Northstar theme. Night (true black) is the default; Daylight is the optional light theme.
 * Colours cross-fade when the mode changes. A Material 3 scheme is bridged so stock M3 pieces
 * (text selection handles, date pickers) pick up the palette.
 */
@Composable
fun NsTheme(
    mode: NsMode = if (isSystemInDarkTheme()) NsMode.Night else NsMode.Daylight,
    palette: NsPalette = NsPalette.Northstar,
    compact: Boolean = false,
    reduceMotion: Boolean = systemReducedMotion(),
    content: @Composable () -> Unit,
) {
    val motion = remember(reduceMotion) { NsMotionScheme(reduceMotion) }
    val target = colorsFor(palette, mode)
    val colors = animatedColors(target, motion)
    val type = remember { northstarType(NsFonts.Sans, NsFonts.Mono) }
    val m3 = if (mode == NsMode.Night) {
        darkColorScheme(
            primary = colors.accent, onPrimary = colors.onAccent, background = colors.canvas, onBackground = colors.text,
            surface = colors.canvas, onSurface = colors.text, surfaceVariant = colors.surface, onSurfaceVariant = colors.textSecondary,
            surfaceContainer = colors.surface, surfaceContainerHigh = colors.raised, surfaceContainerHighest = colors.overlay,
            outline = colors.line, outlineVariant = colors.lineSubtle, error = colors.danger, scrim = colors.scrim,
            secondary = colors.accent, tertiary = colors.info,
        )
    } else {
        lightColorScheme(
            primary = colors.accentInk, onPrimary = colors.onAccent, background = colors.canvas, onBackground = colors.text,
            surface = colors.canvas, onSurface = colors.text, surfaceVariant = colors.surface, onSurfaceVariant = colors.textSecondary,
            surfaceContainer = colors.surface, surfaceContainerHigh = colors.raised, surfaceContainerHighest = colors.overlay,
            outline = colors.line, outlineVariant = colors.lineSubtle, error = colors.danger, scrim = colors.scrim,
            secondary = colors.accentInk, tertiary = colors.info,
        )
    }
    val selection = TextSelectionColors(handleColor = colors.accent, backgroundColor = colors.accent.copy(alpha = 0.3f))
    MaterialTheme(colorScheme = m3) {
        CompositionLocalProvider(
            LocalNsColors provides colors,
            LocalNsType provides type,
            LocalNsMode provides mode,
            LocalNsPalette provides palette,
            LocalNsDensity provides NsDensity(compact),
            LocalNsMotion provides motion,
            LocalTextSelectionColors provides selection,
            LocalIndication provides ripple(color = colors.text),
            content = content,
        )
    }
}

@Composable
private fun animatedColors(target: NorthstarColors, motion: NsMotionScheme): NorthstarColors {
    @Composable fun a(c: Color): Color = animateColorAsState(c, motion.color(), label = "theme").value
    return NorthstarColors(
        canvas = a(target.canvas), surface = a(target.surface), raised = a(target.raised), overlay = a(target.overlay),
        scrim = a(target.scrim), lineSubtle = a(target.lineSubtle), line = a(target.line), lineStrong = a(target.lineStrong),
        text = a(target.text), textSecondary = a(target.textSecondary), textTertiary = a(target.textTertiary),
        textDisabled = a(target.textDisabled), accent = a(target.accent), accentInk = a(target.accentInk),
        accentPressed = a(target.accentPressed), accentSoft = a(target.accentSoft), onAccent = a(target.onAccent),
        focusRing = a(target.focusRing), danger = a(target.danger), dangerSoft = a(target.dangerSoft), info = a(target.info),
        infoSoft = a(target.infoSoft), priority1 = a(target.priority1), priority2 = a(target.priority2),
        priority3 = a(target.priority3), projectSky = a(target.projectSky), projectMint = a(target.projectMint),
        projectLilac = a(target.projectLilac), projectRose = a(target.projectRose), projectSand = a(target.projectSand),
        projectSage = a(target.projectSage), projectCoral = a(target.projectCoral), projectSlate = a(target.projectSlate),
    )
}

/** The accent used for text and icons: gold on Night, the darker ink on Daylight for contrast. */
val NorthstarColors.accentText: Color get() = accentInk
