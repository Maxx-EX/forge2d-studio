package com.forge2d.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SectionLabel(text: String, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text.uppercase(),
            color = Forge.textFaint,
            fontSize = 9.sp,
            fontFamily = Forge.mono,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun Pill(
    text: String,
    color: Color = Forge.accent,
    bg: Color = Forge.panelHi,
    onClick: () -> Unit = {}
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(text, color = color, fontSize = 9.sp, fontFamily = Forge.mono)
    }
}

@Composable
fun RailButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) Forge.accentDim.copy(alpha = 0.28f) else Color.Transparent)
                .border(
                    1.dp,
                    if (selected) Forge.accent.copy(alpha = 0.45f) else Color.Transparent,
                    RoundedCornerShape(8.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = if (selected) Forge.accent else Forge.textDim, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text(label, color = if (selected) Forge.accent else Forge.textFaint, fontSize = 8.sp)
    }
}

@Composable
fun DividerLine() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Forge.stroke))
}

@Composable
fun StatChip(label: String, value: String, accent: Color = Forge.accent) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Forge.textFaint, fontSize = 8.sp, fontFamily = Forge.mono)
        Spacer(Modifier.width(4.dp))
        Text(value, color = accent, fontSize = 9.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
    }
}

@Composable
fun EmptyHint(text: String) {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Forge.textFaint, fontSize = 11.sp, fontFamily = Forge.mono)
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
        Text(label, color = Forge.textDim, fontSize = 10.sp)
        Text(value, color = valueColor, fontSize = 10.sp, fontFamily = Forge.mono)
    }
}