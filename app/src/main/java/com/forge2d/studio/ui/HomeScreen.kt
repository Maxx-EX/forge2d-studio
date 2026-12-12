package com.forge2d.studio.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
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
            Box(
                Modifier.fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Forge.accent.copy(alpha = 0.16f), Forge.bg)
                        )
                    )
                    .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 18.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(7.dp))
                                .background(Forge.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("F", color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "FORGE2D",
                                color = Forge.text, fontSize = 22.sp,
                                fontWeight = FontWeight.Black, letterSpacing = 3.sp
                            )
                            Text(
                                "MOBILE 2D ENGINE · GEN 3 · OBSIDIAN",
                                color = Forge.accent, fontSize = 8.sp,
                                fontFamily = Forge.mono, letterSpacing = 1.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "C11 内核 + Kotlin 编辑器。脚本、瓦片地图、粒子、AAudio 混音全部内置，\n" +
                            "写完直接在这台手机上跑。",
                        color = Forge.textDim, fontSize = 11.sp, lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatChip("工程", projects.size.toString())
                        StatChip("引擎", NativeEngine.nativeVersion().take(12))
                        StatChip("渲染", "GLES 3.0")
                        StatChip("NDK", "27")
                    }
                }
            }

            HorizontalDivider(color = Forge.stroke)

            /* ---------------- toolbar ---------------- */
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "我的工程",
                    color = Forge.text, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                )
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(4.dp))
                        .background(Forge.accent)
                        .clickable { showNew = true }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        "+ 新建工程",
                        color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold
                    )
                }
            }

            /* ---------------- list ---------------- */
            if (projects.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("⌗", color = Forge.stroke, fontSize = 46.sp, fontFamily = Forge.mono)
                    Spacer(Modifier.height(10.dp))
                    Text("还没有工程", color = Forge.textDim, fontSize = 13.sp)
                    Text(
                        "点右上角新建，选一个模板就能直接运行",
                        color = Forge.textFaint, fontSize = 10.sp
                    )
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(projects) { p ->
                        ProjectCard(
                            p = p,
                            onOpen = { onOpen(p) },
                            onDelete = { pendingDelete = p }
                        )
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }

        if (showNew) {
            NewProjectDialog(
                onDismiss = { showNew = false },
                onCreate = { name, tpl ->
                    val (scene, scripts) = Templates.build(tpl)
                    val meta = ProjectStore.create(ctx, name, tpl, scene, scripts)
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
private fun StatChip(label: String, value: String) {
    Row(
        Modifier.clip(RoundedCornerShape(4.dp))
            .background(Forge.panelHi)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Forge.textFaint, fontSize = 8.sp, fontFamily = Forge.mono)
        Spacer(Modifier.width(5.dp))
        Text(value, color = Forge.text, fontSize = 9.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProjectCard(p: ProjectMeta, onOpen: () -> Unit, onDelete: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Forge.panel)
            .clickable { onOpen() }
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(5.dp))
                    .background(Forge.panelHi),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    templateGlyph(p.template),
                    color = Forge.accent, fontSize = 16.sp, fontFamily = Forge.mono
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, color = Forge.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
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
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                        .background(Forge.panelHi).padding(10.dp)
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
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (on) Forge.accent.copy(alpha = 0.14f) else Forge.panelHi)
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