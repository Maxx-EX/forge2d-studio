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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forge2d.studio.data.ProjectMeta
import com.forge2d.studio.data.ProjectStore
import com.forge2d.studio.data.Templates
import com.forge2d.studio.engine.NativeEngine

/** 项目列表页：唯一入口。选模板 → 新建 → 直接进编辑器。 */
@Composable
fun HomeScreen(onOpen: (ProjectMeta) -> Unit) {
    val ctx = LocalContext.current
    var revision by remember { mutableStateOf(0) }
    var showNew by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ProjectMeta?>(null) }
    // 从编辑器返回时刷新列表（文件数/大小/更新时间都会变）
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) revision++
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val projects = remember(revision) { ProjectStore.list(ctx) }

    LazyColumn(
        Modifier.fillMaxSize().background(Forge.bg).systemBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { HomeHeader(projects.size) }

        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(width = 3.dp, height = 14.dp).background(Forge.accent, Forge.r2))
                Spacer(Modifier.width(8.dp))
                Text(
                    "项目", color = Forge.text, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp
                )
                Spacer(Modifier.weight(1f))
                AccentButton("+ 新建项目") { showNew = true }
            }
        }

        if (projects.isEmpty()) {
            item {
                PanelCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Column(Modifier.padding(20.dp)) {
                        Text("还没有项目", color = Forge.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "点「+ 新建项目」选一个模板。每个模板都是能直接按运行的完整工程：\n" +
                                "场景 + 脚本 + 资源引用全都齐了。",
                            color = Forge.textDim, fontSize = 12.sp, lineHeight = 19.sp
                        )
                    }
                }
            }
        }

        items(projects) { p ->
            val files = remember(p.id, revision) { ProjectStore.listFiles(ctx, p.id) }
            val size = files.sumOf { it.size }
            ProjectCard(
                p = p,
                fileCount = files.size,
                sizeKb = size / 1024,
                onOpen = { onOpen(p) },
                onDelete = { pendingDelete = p }
            )
        }

        item {
            Column(
                Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "FORGE2D ENGINE ${NativeEngine.nativeVersion()} · C11 · GLES3",
                    color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "CMake · NDK 27 · AGP 8.7 · Gradle 8.9 · Compose M3",
                    color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono
                )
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
            title = { Text("删除项目", color = Forge.text, fontSize = 16.sp) },
            text = {
                Text(
                    "「${p.name}」里的场景、脚本和所有文件都会被删除。",
                    color = Forge.textDim, fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ProjectStore.delete(ctx, p.id)
                    pendingDelete = null
                    revision++
                }) { Text("删除", color = Forge.danger, fontSize = 13.sp) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = Forge.textDim, fontSize = 13.sp)
                }
            }
        )
    }
}

@Composable
private fun HomeHeader(count: Int) {
    Box(Modifier.fillMaxWidth().background(Forge.bgDeep)) {
        Canvas(Modifier.matchParentSize()) {
            val step = 28.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawLine(Forge.stroke.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height), 1f)
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(Forge.stroke.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), 1f)
                y += step
            }
            drawRect(Brush.verticalGradient(listOf(Forge.accentSoft.copy(alpha = 0.8f), Color.Transparent)))
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 30.dp, bottom = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(46.dp).clip(Forge.r10)
                        .background(Brush.linearGradient(listOf(Forge.accent, Color(0xFF12A48D)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("F2", color = Forge.onAccent, fontSize = 18.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Forge2D Studio",
                        color = Forge.text, fontSize = 22.sp,
                        fontWeight = FontWeight.Black, letterSpacing = (-0.3).sp
                    )
                    Text("手写 C11 引擎 · 手机端 2D 工作台", color = Forge.textDim, fontSize = 11.sp)
                }
                Box(
                    Modifier.clip(RoundedCornerShape(100))
                        .background(Forge.panel)
                        .border(1.dp, Forge.stroke, RoundedCornerShape(100))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        "v${NativeEngine.nativeVersion()}",
                        color = Forge.accent, fontSize = 10.sp,
                        fontFamily = Forge.mono, fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "建项目 → 侧边栏翻文件 → 写脚本 → 摆动画 → 打包。\n引擎在手机上直接跑，改完一行就能按运行。",
                color = Forge.textDim, fontSize = 12.sp, lineHeight = 20.sp
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomePill("项目", count.toString(), Forge.accent)
                HomePill("引擎", "GEN 3", Forge.violet)
                HomePill("渲染", "GLES 3.0", Forge.amber)
                HomePill("ABI", "3", Forge.textDim)
            }
        }
    }
}

@Composable
private fun HomePill(label: String, value: String, tint: Color) {
    Row(
        Modifier.clip(Forge.r4)
            .background(Forge.panel)
            .border(1.dp, Forge.stroke, Forge.r4)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono)
        Spacer(Modifier.width(5.dp))
        Text(value, color = tint, fontSize = 10.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProjectCard(
    p: ProjectMeta,
    fileCount: Int,
    sizeKb: Long,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .clip(Forge.r10)
            .background(Forge.panel)
            .border(1.dp, Forge.stroke, Forge.r10)
            .clickable { onOpen() }
    ) {
        Box(
            Modifier.width(4.dp).height(76.dp)
                .background(Brush.verticalGradient(listOf(Forge.accent, Forge.accentDim)))
        )
        Row(
            Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(44.dp).clip(Forge.r6)
                    .background(Forge.accentSoft)
                    .border(1.dp, Forge.accent.copy(alpha = 0.25f), Forge.r6),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    templateGlyph(p.template),
                    color = Forge.accentDim, fontSize = 18.sp, fontFamily = FontFamily.Monospace
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    p.name, color = Forge.text, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "${p.template.uppercase()} · $fileCount 文件 · ${sizeKb} KB",
                    color = Forge.textFaint, fontSize = 10.sp, fontFamily = Forge.mono
                )
                Text(
                    "更新于 ${ProjectStore.stamp(p.updatedAt)}",
                    color = Forge.textFaint, fontSize = 10.sp, fontFamily = Forge.mono
                )
            }
            Text(
                "打开 ›", color = Forge.accent, fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Text(
                "✕", color = Forge.textFaint, fontSize = 14.sp,
                modifier = Modifier.clickable { onDelete() }.padding(8.dp)
            )
        }
    }
}

private fun templateGlyph(t: String): String = when (t) {
    "demo" -> "★"
    "platformer" -> "▤"
    "rpg" -> "◈"
    "shmup" -> "▲"
    else -> "◻"
}

@Composable
private fun NewProjectDialog(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var tpl by remember { mutableStateOf(Templates.all.first().id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Forge.panel,
        title = {
            Text("新建项目", color = Forge.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                Text("项目名", color = Forge.textDim, fontSize = 11.sp, fontFamily = Forge.mono)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.fillMaxWidth().clip(Forge.r4)
                        .background(Forge.bg)
                        .border(1.dp, Forge.stroke, Forge.r4)
                        .padding(11.dp)
                ) {
                    if (name.isEmpty()) {
                        Text(
                            "MyGame", color = Forge.textFaint,
                            fontSize = 14.sp, fontFamily = Forge.mono
                        )
                    }
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = Forge.text, fontSize = 14.sp, fontFamily = Forge.mono
                        ),
                        cursorBrush = SolidColor(Forge.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text("模板", color = Forge.textDim, fontSize = 11.sp, fontFamily = Forge.mono)
                Spacer(Modifier.height(7.dp))
                Templates.all.forEach { t ->
                    val on = t.id == tpl
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(Forge.r6)
                            .background(if (on) Forge.accentSoft else Forge.bg)
                            .border(
                                1.dp,
                                if (on) Forge.accent.copy(alpha = 0.45f) else Forge.stroke,
                                Forge.r6
                            )
                            .clickable { tpl = t.id }
                            .padding(11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (on) "◉" else "○",
                            color = if (on) Forge.accent else Forge.textFaint, fontSize = 13.sp
                        )
                        Spacer(Modifier.width(9.dp))
                        Column {
                            Text(
                                t.name,
                                color = if (on) Forge.text else Forge.textDim,
                                fontSize = 13.sp,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
                            )
                            Text(t.blurb, color = Forge.textFaint, fontSize = 10.sp, lineHeight = 14.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name.ifBlank { "MyGame" }, tpl) }) {
                Text("创建并进入", color = Forge.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = Forge.textDim, fontSize = 14.sp)
            }
        }
    )
}