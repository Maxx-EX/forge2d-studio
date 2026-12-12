package com.forge2d.studio.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Design tokens — "paper" edition (3.3).
 *
 * A low-glare daylight theme: warm off-white paper instead of pure white,
 * ink-grey text instead of black, and a single deep-teal accent. Contrast is
 * kept above WCAG AA for body copy so long coding sessions stay readable
 * without the glare of a full-white UI.
 *
 * Every screen reads from this object, so the whole app retunes from here.
 */
object Forge {
    /* surfaces, deepest shade → brightest paper */
    val bg = Color(0xFFF5F6F8)
    val bgDeep = Color(0xFFEDEFF3)
    val panel = Color(0xFFFCFCFD)
    val panelAlt = Color(0xFFF3F5F8)
    val panelHi = Color(0xFFE9EDF2)
    val panelTop = Color(0xFFFAFBFC)

    /* lines */
    val stroke = Color(0xFFE2E6EC)
    val strokeHi = Color(0xFFCBD3DC)

    /* brand */
    val accent = Color(0xFF0E8F7B)
    val accentDim = Color(0xFF0A6E5F)
    val accentSoft = Color(0xFFDDF0EC)
    val violet = Color(0xFF5F58B8)
    val warn = Color(0xFFD9752F)
    val amber = Color(0xFFB07C11)
    val danger = Color(0xFFC43D4B)

    /* type */
    val text = Color(0xFF1E2530)
    val textDim = Color(0xFF57616F)
    val textFaint = Color(0xFF8B95A3)
    val onAccent = Color(0xFFF7FFFD)

    /* overlays that sit on top of the dark GL canvas */
    val shade = Color(0xFF1B212B)
    val onShade = Color(0xFFE9EEF5)

    val mono = FontFamily.Monospace

    /* radii */
    val r2 = RoundedCornerShape(2.dp)
    val r4 = RoundedCornerShape(6.dp)
    val r6 = RoundedCornerShape(9.dp)
    val r10 = RoundedCornerShape(14.dp)
    val r14 = RoundedCornerShape(20.dp)
}

private val scheme = lightColorScheme(
    primary = Forge.accent,
    onPrimary = Forge.onAccent,
    primaryContainer = Forge.accentSoft,
    onPrimaryContainer = Forge.accentDim,
    secondary = Forge.violet,
    onSecondary = Color.White,
    tertiary = Forge.amber,
    background = Forge.bg,
    onBackground = Forge.text,
    surface = Forge.panel,
    onSurface = Forge.text,
    surfaceVariant = Forge.panelAlt,
    onSurfaceVariant = Forge.textDim,
    surfaceContainer = Forge.panelHi,
    outline = Forge.stroke,
    outlineVariant = Forge.strokeHi,
    error = Forge.danger
)

private val type = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
        fontSize = 32.sp, letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp, lineHeight = 19.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 0.3.sp)
)

@Composable
fun ForgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}