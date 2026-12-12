package com.forge2d.studio.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* ------------------------------------------------------------------ */
/* panels                                                              */
/* ------------------------------------------------------------------ */
@Composable
fun SectionLabel(text: String, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(width = 2.dp, height = 10.dp).background(Forge.accent, Forge.r2))
        Spacer(Modifier.width(6.dp))
        Text(
            text.uppercase(),
            color = Forge.textDim,
            fontSize = 10.sp,
            fontFamily = Forge.mono,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp
        )
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Square icon button with a flat pressed feel, used by toolbars. */
@Composable
fun IconAction(
    icon: ImageVector,
    tint: Color = Forge.textDim,
    size: Dp = 20.dp,
    background: Color = Color.Transparent,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(38.dp)
            .clip(Forge.r6)
            .background(background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size))
    }
}

@Composable
fun PanelCard(
    modifier: Modifier = Modifier,
    color: Color = Forge.panel,
    border: Color = Forge.stroke,
    content: @Composable () -> Unit
) {
    Box(
        modifier
            .clip(Forge.r10)
            .background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.92f))))
            .border(1.dp, border, Forge.r10)
    ) { content() }
}

/* ------------------------------------------------------------------ */
/* small bits                                                          */
/* ------------------------------------------------------------------ */
@Composable
fun Pill(
    text: String,
    color: Color = Forge.accent,
    bg: Color = Forge.panelHi,
    onClick: () -> Unit = {}
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(100))
            .background(bg.copy(alpha = 0.85f))
            .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(100))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(4.dp).clip(RoundedCornerShape(100)).background(color))
            Spacer(Modifier.width(4.dp))
            Text(
                text,
                color = color,
                fontSize = 10.sp,
                fontFamily = Forge.mono,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
        }
    }
}

@Composable
fun RailButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tint by animateColorAsState(if (selected) Forge.accent else Forge.textFaint, tween(160), label = "railTint")
    val bg by animateColorAsState(if (selected) Forge.accentSoft else Color.Transparent, tween(160), label = "railBg")
    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 2.dp)
                .size(width = 2.dp, height = if (selected) 20.dp else 0.dp)
                .background(Forge.accent, Forge.r2)
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(34.dp).clip(Forge.r10).background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.height(3.dp))
            Text(
                label,
                color = tint.copy(alpha = if (selected) 1f else 0.75f),
                fontSize = 9.sp,
                fontFamily = Forge.mono
            )
        }
    }
}

@Composable
fun Hairline() {
    Box(Modifier.padding(horizontal = 1.dp).size(width = 1.dp, height = 9.dp).background(Forge.stroke))
}

@Composable
fun DividerLine(alpha: Float = 1f) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Forge.stroke.copy(alpha = alpha)))
}

@Composable
fun StatChip(label: String, value: String, accent: Color = Forge.accent) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono, letterSpacing = 0.5.sp)
        Spacer(Modifier.width(5.dp))
        Text(value, color = accent, fontSize = 10.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(12.dp))
    }
}

@Composable
fun EmptyHint(text: String) {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("◇", color = Forge.strokeHi, fontSize = 26.sp)
            Spacer(Modifier.height(6.dp))
            Text(text, color = Forge.textFaint, fontSize = 12.sp, fontFamily = Forge.mono)
        }
    }
}

@Composable
fun RowSpacer(w: Int = 6) {
    Spacer(Modifier.width(w.dp))
}

@Composable
fun ColSpacer(h: Int = 6) {
    Spacer(Modifier.height(h.dp))
}

@Composable
fun LabeledValue(label: String, value: String, valueColor: Color = Forge.text) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Forge.textDim, fontSize = 12.sp)
        Text(value, color = valueColor, fontSize = 12.sp, fontFamily = Forge.mono)
    }
}

/** primary call-to-action used on the home screen */
@Composable
fun AccentButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(if (enabled) 1f else 0.98f, label = "btnScale")
    Box(
        modifier
            .scale(scale)
            .clip(Forge.r6)
            .background(
                if (enabled) Brush.horizontalGradient(listOf(Forge.accent, Color(0xFF12A48D)))
                else Brush.horizontalGradient(listOf(Forge.panelHi, Forge.panelHi))
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (enabled) Forge.onAccent else Forge.textFaint,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.5.sp
        )
    }
}