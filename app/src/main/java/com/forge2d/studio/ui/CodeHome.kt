package com.forge2d.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forge2d.studio.data.ProjectMeta
import com.forge2d.studio.data.ProjectStore

/**
 * Landing screen — a full-bleed code surface, not a project browser.
 * Opens the most recent project's script directly; the project list sits one
 * tap away behind the back arrow.
 */
@Composable
fun CodeHome(
    onRun: (ProjectMeta) -> Unit,
    onProjects: () -> Unit
) {
    val ctx = LocalContext.current
    var meta by remember { mutableStateOf<ProjectMeta?>(null) }
    var scripts by remember { mutableStateOf<List<String>>(emptyList()) }
    var current by remember { mutableStateOf("") }
    var doc by remember { mutableStateOf(TextFieldValue("")) }
    var dirty by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val p = ProjectStore.list(ctx).firstOrNull()
        meta = p
        if (p != null) {
            val m = ProjectStore.readScripts(ctx, p.id)
            scripts = m.keys.sorted()
            val first = if (m.containsKey("player.fgs")) "player.fgs" else scripts.firstOrNull() ?: ""
            current = first
            doc = TextFieldValue(m[first] ?: "")
        }
    }

    val project = meta ?: run {
        /* 没有任何工程时回到列表，让用户先建一个 */
        LaunchedEffect(Unit) { onProjects() }
        return
    }

    Column(Modifier.fillMaxSize().background(Forge.bg).systemBarsPadding()) {

        /* ---------------- top bar ---------------- */
        Row(
            Modifier.fillMaxWidth().height(58.dp).background(Forge.panel)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(44.dp).clip(Forge.r6).clickable { onProjects() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "projects", tint = Forge.textDim, modifier = Modifier.size(21.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    project.name,
                    color = Forge.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1
                )
                Text(
                    (if (current.isEmpty()) "NO SCRIPT" else current) + if (dirty) " · 未保存" else " · 已同步",
                    color = if (dirty) Forge.warn else Forge.textFaint,
                    fontSize = 10.sp, fontFamily = Forge.mono
                )
            }
            Box(
                Modifier.size(40.dp).clip(Forge.r6)
                    .background(Forge.panelAlt)
                    .clickable {
                        ProjectStore.writeScript(ctx, project.id, current, doc.text)
                        dirty = false
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Save, contentDescription = "save", tint = Forge.textDim, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(6.dp))
            Row(
                Modifier.clip(Forge.r6)
                    .background(Forge.accent)
                    .clickable {
                        ProjectStore.writeScript(ctx, project.id, current, doc.text)
                        dirty = false
                        onRun(project)
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "run", tint = Forge.onAccent, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(3.dp))
                Text("运行", color = Forge.onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
        }
        HorizontalDivider(color = Forge.stroke)

        /* ---------------- file chips ---------------- */
        Row(
            Modifier.fillMaxWidth().background(Forge.bg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            scripts.forEach { name ->
                val on = name == current
                Box(
                    Modifier.clip(RoundedCornerShape(100))
                        .background(if (on) Forge.accentSoft else Forge.panel)
                        .border(1.dp, if (on) Forge.accent.copy(alpha = 0.45f) else Forge.stroke, RoundedCornerShape(100))
                        .clickable {
                            if (name != current) {
                                ProjectStore.writeScript(ctx, project.id, current, doc.text)
                                current = name
                                doc = TextFieldValue(ProjectStore.readScripts(ctx, project.id)[name] ?: "")
                                dirty = false
                            }
                        }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        name.removeSuffix(".fgs"),
                        color = if (on) Forge.accent else Forge.textDim,
                        fontSize = 11.sp, fontFamily = Forge.mono,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
            Box(
                Modifier.size(28.dp).clip(RoundedCornerShape(100))
                    .background(Forge.panel)
                    .border(1.dp, Forge.stroke, RoundedCornerShape(100))
                    .clickable { showNew = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Add, contentDescription = "new script", tint = Forge.textDim, modifier = Modifier.size(15.dp))
            }
        }

        /* ---------------- code surface ---------------- */
        Box(Modifier.weight(1f).fillMaxWidth().background(Forge.panel)) {
            CodeEditor(
                value = doc,
                onValueChange = {
                    doc = it
                    dirty = true
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        /* ---------------- status strip ---------------- */
        Row(
            Modifier.fillMaxWidth().background(Forge.panelAlt).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "ForgeScript",
                color = Forge.accent, fontSize = 10.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "${doc.text.length} 字符 · 行 ${doc.text.count { it == '\n' } + 1}",
                color = Forge.textFaint, fontSize = 10.sp, fontFamily = Forge.mono
            )
            Spacer(Modifier.weight(1f))
            Text(
                "C11 补全引擎",
                color = Forge.textFaint, fontSize = 10.sp, fontFamily = Forge.mono
            )
        }
    }

    if (showNew) {
        var name by remember { mutableStateOf("enemy") }
        AlertDialog(
            onDismissRequest = { showNew = false },
            containerColor = Forge.panel,
            title = { Text("新建脚本", color = Forge.text, fontSize = 16.sp) },
            text = {
                Column {
                    Text("文件名（自动补 .fgs）", color = Forge.textFaint, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.fillMaxWidth().clip(Forge.r4).background(Forge.panelAlt)
                            .border(1.dp, Forge.stroke, Forge.r4).padding(10.dp)
                    ) {
                        BasicTextField(
                            value = name,
                            onValueChange = { name = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Forge.text, fontSize = 14.sp, fontFamily = FontFamily.Monospace),
                            cursorBrush = SolidColor(Forge.accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = if (name.endsWith(".fgs")) name else "$name.fgs"
                    ProjectStore.writeScript(ctx, project.id, n, "on start {\n  log(\"hello\")\n}\n")
                    scripts = ProjectStore.readScripts(ctx, project.id).keys.sorted()
                    current = n
                    doc = TextFieldValue(ProjectStore.readScripts(ctx, project.id)[n] ?: "")
                    dirty = false
                    showNew = false
                }) { Text("创建", color = Forge.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showNew = false }) { Text("取消", color = Forge.textDim, fontSize = 13.sp) }
            }
        )
    }
}