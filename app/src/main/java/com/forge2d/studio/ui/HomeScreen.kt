package com.forge2d.studio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forge2d.studio.data.ProjectMeta
import com.forge2d.studio.data.ProjectStore
import com.forge2d.studio.data.Templates
import com.forge2d.studio.engine.NativeEngine

@Composable
fun HomeScreen(onOpen: (ProjectMeta) -> Unit) {
    val ctx = LocalContext.current
    var revision by remember { mutableStateOf(0) }
    var showNew by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ProjectMeta?>(null) }

    val projects = remember(revision) { ProjectStore.list(ctx) }

    Box(Modifier.fillMaxSize().background(Forge.bg)) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {

            /* ---------------- header ---------------- */
            Box(Modifier.fillMaxWidth().background(Forge.bgDeep)) {
                /* blueprint grid — matchParentSize so the canvas never drives
                   the measured height of this header block */
                Canvas(Modifier.matchParentSize()) {
                    val step = 26.dp.toPx()
                    var x = 0f
                    while (x < size.width) {
                        drawLine(Forge.stroke.copy(alpha = 0.30f), Offset(x, 0f), Offset(x, size.height), 1f)
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(Forge.stroke.copy(alpha = 0.30f), Offset(0f, y), Offset(size.width, y), 1f)
                        y += step
                    }
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Forge.accent.copy(alpha = 0.16f), Forge.bgDeep.copy(alpha = 0.98f))
                        )
                    )
                }
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).clip(Forge.r10)
                                .background(
                                    Brush.linearGradient(listOf(Forge.accent, Color(0xFF1FA98F)))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("F", color = Color(0xFF03110D), fontSize = 23.sp, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "FORGE2D",
                                color = Forge.text, fontSize = 25.sp,
                                fontWeight = FontWeight.Black, letterSpacing = 3.5.sp
                            )
                            Text(
                                "MOBILE 2D ENGINE · GEN 3 · OBSIDIAN",
                                color = Forge.accent, fontSize = 8.sp,
                                fontFamily = Forge.mono, letterSpacing = 1.2.sp
                            )
                        }
                        Box(
                            Modifier.clip(RoundedCornerShape(100))
                                .background(Forge.accentSoft)
                                .border(1.dp, Forge.accent.copy(alpha = 0.35f), RoundedCornerShape(100))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                "v" + NativeEngine.nativeVersion(),
                                color = Forge.accent, fontSize = 8.sp,
                                fontFamily = Forge.mono, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "C11 内核 + Kotlin 编辑器。脚本、瓦片地图、粒子、AAudio 混音全部内置，\n写完直接在这台手机上跑。",
                        color = Forge.textDim, fontSize = 11.sp, lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        HomeStat("工程", projects.size.toString(), Forge.accent)
                        HomeStat("渲染", "GLES 3.0", Forge.violet)
                        HomeStat("ABI", "3", Forge.amber)
                        HomeStat("NDK", "27", Forge.textDim)
                    }
                }
            }
            Box(
                Modifier.fillMaxWidth().height(1.dp)
                    .background(Brush.horizontalGradient(listOf(Forge.accent.copy(alpha = 0.6f), Forge.stroke, Forge.stroke)))
            )

            /* ---------------- toolbar ---------------- */
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(width = 2.dp, height = 12.dp).background(Forge.accent, Forge.r2))
                Spacer(Modifier.width(7.dp))
                Text(
                    "我的工程",
                    color = Forge.text, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                )
                Spacer(Modifier.weight(1f))
                AccentButton("+ 新建工程") { showNew = true }
            }

            /* ---------------- list ---------------- */
            if (projects.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("⌗", color = Forge.strokeHi, fontSize = 46.sp, fontFamily = Forge.mono)
                    Spacer(Modifier.height(10.dp))
                    Text("还没有工程", color = Forge.textDim, fontSize = 13.sp)
                    Spacer(Modifier.height(3.dp))
                    Text("点右上角新建，选「示例游戏」直接开跑", color = Forge.textFaint, fontSize = 10.sp)
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    items(projects) { p ->
                        ProjectCard(
                            p = p,
                            onOpen = { onOpen(p) },
                            onDelete = { pendingDelete = p }
                        )
                    }
                    item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            HorizontalDivider(color = Forge.stroke, modifier = Modifier.fillMaxWidth(0.6f))
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "C11 · CMake · NDK 27 · AGP 8.7 · Compose M3",
                                color = Forge.textFaint, fontSize = 8.sp, fontFamily = Forge.mono
                            )
                        }
                    }
                }
            }
        }

        if (showNew) {
            NewProjectDialog(
                onDismiss = { showNew = false },
                onCreate = { name, tpl ->
                    val game = Templates.build(tpl)
                    val meta = ProjectStore.create(ctx, name, tpl, game.main, game.scripts, game.extraScenes)
                    showNew = false
                    revision++
                    onOpen(meta)
                }
            )
        }

        pendingDelete?.let { p ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                containerColor = Forge.panel,
                title = { Text("删除工程", color = Forge.text, fontSize = 14.sp) },
                text = {
                    Text(
                        "「${p.name}」的场景和脚本会被永久删除。",
                        color = Forge.textDim, fontSize = 12.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        ProjectStore.delete(ctx, p.id)
                        pendingDelete = null
                        revision++
                    }) { Text("删除", color = Forge.danger, fontSize = 12.sp) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) {
                        Text("取消", color = Forge.textDim, fontSize = 12.sp)
                    }
                }
            )
        }
    }
}

@Composable
private fun HomeStat(label: String, value: String, accent: Color) {
    Row(
        Modifier.clip(Forge.r4)
            .background(Forge.panelHi.copy(alpha = 0.75f))
            .border(1.dp, Forge.stroke, Forge.r4)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Forge.textFaint, fontSize = 8.sp, fontFamily = Forge.mono)
        Spacer(Modifier.width(5.dp))
        Text(value, color = accent, fontSize = 9.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProjectCard(p: ProjectMeta, onOpen: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(Forge.r10)
            .background(Forge.panel)
            .border(1.dp, Forge.stroke, Forge.r10)
            .clickable { onOpen() }
    ) {
        /* accent spine */
        Box(
            Modifier.width(3.dp).height(66.dp)
                .background(Brush.verticalGradient(listOf(Forge.accent, Forge.accentDim)))
        )
        Row(
            Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(42.dp).clip(Forge.r6)
                    .background(Forge.panelAlt)
                    .border(1.dp, Forge.strokeHi.copy(alpha = 0.8f), Forge.r6),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    templateGlyph(p.template),
                    color = Forge.accent, fontSize = 18.sp, fontFamily = Forge.mono
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, color = Forge.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                Text(
                    "${p.template.uppercase()} · ${p.nodeCount} 节点 · ${ProjectStore.stamp(p.updatedAt)}",
                    color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono
                )
            }
            Text(
                "打开 ›",
                color = Forge.accent, fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Text(
                "✕",
                color = Forge.textFaint, fontSize = 12.sp,
                modifier = Modifier.clickable { onDelete() }.padding(6.dp)
            )
        }
    }
}

private fun templateGlyph(t: String): String = when (t) {
    "demo" -> "▶"
    "platformer" -> "▤"
    "rpg" -> "◈"
    "shmup" -> "▲"
    else -> "＋"
}

@Composable
private fun NewProjectDialog(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var name by remember { mutableStateOf("Untitled") }
    var tpl by remember { mutableStateOf(Templates.all.first().id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Forge.panel,
        title = { Text("新建工程", color = Forge.text, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("工程名", color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono)
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.fillMaxWidth().clip(Forge.r4)
                        .background(Forge.panelHi)
                        .border(1.dp, Forge.stroke, Forge.r4)
                        .padding(10.dp)
                ) {
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = Forge.text, fontSize = 12.sp, fontFamily = Forge.mono
                        ),
                        cursorBrush = SolidColor(Forge.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text("起始模板", color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono)
                Spacer(Modifier.height(6.dp))
                Templates.all.forEach { t ->
                    val on = t.id == tpl
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(Forge.r4)
                            .background(if (on) Forge.accentSoft else Forge.panelHi)
                            .border(
                                1.dp,
                                if (on) Forge.accent.copy(alpha = 0.55f) else Color.Transparent,
                                Forge.r4
                            )
                            .clickable { tpl = t.id }
                            .padding(9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (on) "◉" else "○",
                            color = if (on) Forge.accent else Forge.textFaint, fontSize = 11.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                "${t.name}  ·  ${t.tag}",
                                color = if (on) Forge.text else Forge.textDim, fontSize = 11.sp
                            )
                            Text(t.blurb, color = Forge.textFaint, fontSize = 8.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name.ifBlank { "Untitled" }, tpl) }) {
                Text("创建", color = Forge.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Forge.textDim, fontSize = 12.sp) }
        }
    )
}