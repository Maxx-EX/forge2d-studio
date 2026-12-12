package com.forge2d.studio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Forge {
    val bg = Color(0xFF06080D)
    val panel = Color(0xFF0D1119)
    val panelAlt = Color(0xFF131924)
    val panelHi = Color(0xFF1A2230)
    val stroke = Color(0xFF202A38)
    val strokeHi = Color(0xFF2E3B4D)
    val accent = Color(0xFF3BE0C0)
    val accentDim = Color(0xFF1B7F6E)
    val warn = Color(0xFFFF7A45)
    val danger = Color(0xFFFF5273)
    val violet = Color(0xFF9A6BD6)
    val text = Color(0xFFE7EDF7)
    val textDim = Color(0xFF8492A6)
    val textFaint = Color(0xFF55637A)

    val mono = FontFamily.Monospace
}

private val scheme = darkColorScheme(
    primary = Forge.accent,
    onPrimary = Color(0xFF00201A),
    secondary = Forge.violet,
    background = Forge.bg,
    onBackground = Forge.text,
    surface = Forge.panel,
    onSurface = Forge.text,
    surfaceVariant = Forge.panelAlt,
    onSurfaceVariant = Forge.textDim,
    outline = Forge.stroke,
    error = Forge.danger
)

private val type = Typography(
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 11.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp)
)

@Composable
fun ForgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}