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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forge2d.studio.data.ProjectStore
import com.forge2d.studio.engine.EngineHost
import com.forge2d.studio.engine.NativeEngine

private val TEXT_EXT = setOf("txt", "md", "fgs", "c", "h", "json", "csv", "ini", "log", "")

@Composable
fun CodePage(
    state: EditorState,
    path: String,
    files: List<String>,
    onPick: (String) -> Unit,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val ctx = LocalContext.current
    var value by remember(path) {
        mutableStateOf(TextFieldValue(ProjectStore.readFile(ctx, state.projectId, path) ?: ""))
    }
    var dirty by remember(path) { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var lastResult by remember(path) { mutableStateOf("") }
    val ext = path.substringAfterLast('.', "").lowercase()
    val editable = ext in TEXT_EXT

    fun save() {
        ProjectStore.writeFile(ctx, state.projectId, path, value.text)
        when {
            path == "scene.json" || path.startsWith("scenes/") -> {
                EngineHost.onGl { NativeEngine.nativeLoadScene(value.text) }
                state.refresh()
                lastResult = "场景已重新载入"
            }
            ext == "fgs" -> {
                state.reloadScripts()
                lastResult = "脚本已编译"
            }
            else -> lastResult = "已保存"
        }
        state.appendLog("[save] $path (${value.text.length} chars)")
        dirty = false
        onSaved()
    }

    Column(Modifier.fillMaxSize().background(Forge.bg)) {
        /* 文件切换条 */
        Row(
            Modifier.fillMaxWidth().background(Forge.bgDeep)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            files.forEach { f ->
                val on = f == path
                Box(
                    Modifier.clip(Forge.r4)
                        .background(if (on) Forge.panel else Color.Transparent)
                        .border(1.dp, if (on) Forge.accent.copy(alpha = 0.4f) else Forge.stroke, Forge.r4)
                        .clickable { if (dirty) save(); onPick(f) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(extGlyph(f), color = extTint(f), fontSize = 8.sp)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            f.substringAfterLast('/'),
                            color = if (on) Forge.text else Forge.textDim,
                            fontSize = 9.sp, fontFamily = Forge.mono
                        )
                    }
                }
            }
            if (files.isEmpty()) {
                Text("没有文件", color = Forge.textFaint, fontSize = 9.sp)
            }
        }
        Hairline()

        /* 当前文件行 */
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "/" + path, color = Forge.textDim, fontSize = 9.sp,
                fontFamily = Forge.mono, maxLines = 1, modifier = Modifier.weight(1f)
            )
            if (dirty) {
                Text("● 未保存", color = Forge.amber, fontSize = 9.sp)
                Spacer(Modifier.width(6.dp))
            }
            BarChip("AI", Forge.violet) { showAi = true }
            Spacer(Modifier.width(4.dp))
            BarChip("保存", if (dirty) Forge.accent else Forge.textFaint) { save() }
        }

        /* 编辑器 */
        Box(Modifier.weight(1f).fillMaxWidth().background(Forge.panel)) {
            if (editable) {
                Column(Modifier.fillMaxSize()) {
                    CodeEditor(
                        value = value,
                        onValueChange = {
                            value = it
                            dirty = true
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)
                ) {
                    Text(
                        "二进制 / 不可编辑文件", color = Forge.text,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "这个文件不能在文本编辑器里改（${ext.ifEmpty { "无后缀" }}）。" +
                            "它会在运行时由引擎按资源名加载，路径保持不动就行。",
                        color = Forge.textDim, fontSize = 11.sp, lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    BasicTextField(
                        value = "size: " + value.text.length + " chars",
                        onValueChange = {},
                        readOnly = true,
                        textStyle = TextStyle(color = Forge.textFaint, fontSize = 10.sp, fontFamily = Forge.mono)
                    )
                }
            }
        }

        /* 底部信息 */
        Row(
            Modifier.fillMaxWidth().background(Forge.bgDeep).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "L${value.text.take(value.selection.start.coerceAtMost(value.text.length)).count { it == '\n' } + 1}" +
                    " · ${value.text.length} 字符 · ${ext.ifEmpty { "txt" }}",
                color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono
            )
            Spacer(Modifier.weight(1f))
            if (lastResult.isNotEmpty()) {
                Text(lastResult, color = Forge.accent, fontSize = 9.sp, fontFamily = Forge.mono)
            }
        }
    }

    if (showAi) {
        AiSheet(
            title = path,
            initialPrompt = when (ext) {
                "fgs" -> "帮我补全这个 ForgeScript，加上跳跃和土狼时间"
                "json" -> "检查这个场景 JSON 有没有问题"
                else -> "解释这段代码在做什么"
            },
            codeContext = value.text,
            onDismiss = { showAi = false },
            onInsert = { out: String ->
                value = TextFieldValue(out)
                dirty = true
                showAi = false
            }
        )
    }

    LaunchedEffect(path) { lastResult = "" }
}