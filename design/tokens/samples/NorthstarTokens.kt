// Northstar — generated from design/tokens/northstar.tokens.json. Do not edit.
// Sample output of the build-phase generator.
package app.northstar.design.tokens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class NorthstarColors(
    val canvas: Color,
    val surface: Color,
    val raised: Color,
    val overlay: Color,
    val scrim: Color,
    val lineSubtle: Color,
    val line: Color,
    val lineStrong: Color,
    val text: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textDisabled: Color,
    val accent: Color,
    val accentInk: Color,
    val accentPressed: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val focusRing: Color,
    val danger: Color,
    val dangerSoft: Color,
    val info: Color,
    val infoSoft: Color,
    val priority1: Color,
    val priority2: Color,
    val priority3: Color,
    val projectSky: Color,
    val projectMint: Color,
    val projectLilac: Color,
    val projectRose: Color,
    val projectSand: Color,
    val projectSage: Color,
    val projectCoral: Color,
    val projectSlate: Color,
)

val NightColors = NorthstarColors(
    canvas = Color(0xFF000000),
    surface = Color(0xFF141416),
    raised = Color(0xFF1C1C1F),
    overlay = Color(0xFF242428),
    scrim = Color(0xB3000000),
    lineSubtle = Color(0xFF1E1E22),
    line = Color(0xFF2A2A2F),
    lineStrong = Color(0xFF5C5C66),
    text = Color(0xFFEDEDEF),
    textSecondary = Color(0xFFA1A1AA),
    textTertiary = Color(0xFF8A8A93),
    textDisabled = Color(0xFF4A4A52),
    accent = Color(0xFFF2C14E),
    accentInk = Color(0xFFF2C14E),
    accentPressed = Color(0xFFDDAA35),
    accentSoft = Color(0xFF2A2312),
    onAccent = Color(0xFF000000),
    focusRing = Color(0xFFF2C14E),
    danger = Color(0xFFFF6B5E),
    dangerSoft = Color(0xFF2E1512),
    info = Color(0xFF7AB8FF),
    infoSoft = Color(0xFF0F1C2E),
    priority1 = Color(0xFFF2C14E),
    priority2 = Color(0xFFEDEDEF),
    priority3 = Color(0xFF8A8A93),
    projectSky = Color(0xFF7AB8FF),
    projectMint = Color(0xFF5FD3B0),
    projectLilac = Color(0xFFB39DFF),
    projectRose = Color(0xFFFF8FB1),
    projectSand = Color(0xFFD9B88C),
    projectSage = Color(0xFF9CC98A),
    projectCoral = Color(0xFFFF8A65),
    projectSlate = Color(0xFF9AA4B2),
)

val DaylightColors = NorthstarColors(
    canvas = Color(0xFFF7F7F5),
    surface = Color(0xFFFFFFFF),
    raised = Color(0xFFFFFFFF),
    overlay = Color(0xFFFFFFFF),
    scrim = Color(0x66111113),
    lineSubtle = Color(0xFFEDEDEA),
    line = Color(0xFFE2E2DE),
    lineStrong = Color(0xFF8E8E88),
    text = Color(0xFF111113),
    textSecondary = Color(0xFF55555D),
    textTertiary = Color(0xFF6B6B73),
    textDisabled = Color(0xFFB4B4B0),
    accent = Color(0xFFF2C14E),
    accentInk = Color(0xFF8A6100),
    accentPressed = Color(0xFFE0AE3A),
    accentSoft = Color(0xFFFCF1D2),
    onAccent = Color(0xFF000000),
    focusRing = Color(0xFF8A6100),
    danger = Color(0xFFB83025),
    dangerSoft = Color(0xFFFCE9E7),
    info = Color(0xFF2463B8),
    infoSoft = Color(0xFFE6EFFB),
    priority1 = Color(0xFF8A6100),
    priority2 = Color(0xFF111113),
    priority3 = Color(0xFF6B6B73),
    projectSky = Color(0xFF2F7FD9),
    projectMint = Color(0xFF138A6C),
    projectLilac = Color(0xFF6E54D9),
    projectRose = Color(0xFFD6457A),
    projectSand = Color(0xFF9A7546),
    projectSage = Color(0xFF4F8A3C),
    projectCoral = Color(0xFFD4552E),
    projectSlate = Color(0xFF5E6A7A),
)

object NsSpace {
    val space0 = 0.dp
    val space05 = 2.dp
    val space1 = 4.dp
    val space2 = 8.dp
    val space3 = 12.dp
    val space4 = 16.dp
    val space5 = 20.dp
    val space6 = 24.dp
    val space8 = 32.dp
    val space10 = 40.dp
    val space14 = 56.dp
    val space18 = 72.dp
}

object NsSize {
    val touchMin = 48.dp
    val rowComfortable = 56.dp
    val rowCompact = 36.dp
    val checkSize = 22.dp
    val fabSize = 56.dp
    val iconSm = 16.dp
    val iconMd = 20.dp
    val iconLg = 24.dp
}

object NsRadius {
    val radiusXs = 6.dp
    val radiusSm = 10.dp
    val radiusMd = 14.dp
    val radiusLg = 18.dp
    val radiusXl = 28.dp
    val radiusFull = 999.dp
}

object NsType {
    val display = TextStyle(fontFamily = Geist, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight(600), letterSpacing = -0.7.sp)
    val title1 = TextStyle(fontFamily = Geist, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight(600), letterSpacing = -0.5.sp)
    val title2 = TextStyle(fontFamily = Geist, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight(600), letterSpacing = -0.3.sp)
    val title3 = TextStyle(fontFamily = Geist, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight(600), letterSpacing = -0.1.sp)
    val body = TextStyle(fontFamily = Geist, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight(400), letterSpacing = 0.sp)
    val bodyStrong = TextStyle(fontFamily = Geist, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight(500), letterSpacing = 0.sp)
    val callout = TextStyle(fontFamily = Geist, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight(400), letterSpacing = 0.sp)
    val footnote = TextStyle(fontFamily = Geist, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight(400), letterSpacing = 0.sp)
    val caption = TextStyle(fontFamily = Geist, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight(500), letterSpacing = 0.1.sp)
    val overline = TextStyle(fontFamily = Geist, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight(600), letterSpacing = 0.9.sp)
    val mono = TextStyle(fontFamily = GeistMono, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight(500), letterSpacing = 0.sp)
    val numeral = TextStyle(fontFamily = Geist, fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight(600), letterSpacing = -1.2.sp)
}

object NsMotion {
    const val instantMs = 90
    const val fastMs = 150
    const val baseMs = 220
    const val slowMs = 300
    const val deliberateMs = 420
    val standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val enter = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val exit = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val linear = CubicBezierEasing(0f, 0f, 1f, 1f)
    fun <T> snappySpring() = spring<T>(dampingRatio = 0.9f, stiffness = 700f)
    fun <T> bouncySpring() = spring<T>(dampingRatio = 0.55f, stiffness = 500f)
    fun <T> gentleSpring() = spring<T>(dampingRatio = 1.0f, stiffness = 380f)
    fun <T> dragSpring() = spring<T>(dampingRatio = 0.8f, stiffness = 1500f)
}
