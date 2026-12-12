package com.forge2d.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.forge2d.studio.data.AiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AiSheet(
    title: String,
    initialPrompt: String,
    codeContext: String,
    onDismiss: () -> Unit,
    onInsert: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current

    var prompt by remember { mutableStateOf(initialPrompt) }
    var output by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(AiClient.settings(ctx)) }

    fun run() {
        if (busy) return
        busy = true
        error = ""
        output = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                try {
                    Result.success(AiClient.chat(ctx, prompt + if (codeContext.isBlank()) "" else "\n\n当前代码：\n" + codeContext))
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
            busy = false
            r.onSuccess { output = it }
            r.onFailure { error = it.message ?: it.javaClass.simpleName }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Forge.bg)) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().height(46.dp).background(Forge.panel),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("关闭", color = Forge.textDim, fontSize = 12.sp) }
                    Column(Modifier.weight(1f)) {
                        Text("AI · $title", color = Forge.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(
                            settings.model + " · " + if (settings.key.isBlank()) "未配置 KEY" else "已配置",
                            color = if (settings.key.isBlank()) Forge.warn else Forge.textFaint,
                            fontSize = 8.sp, fontFamily = Forge.mono
                        )
                    }
                    Text(
                        "设置",
                        color = Forge.accent, fontSize = 11.sp,
                        modifier = Modifier.clickable { showSettings = true }.padding(8.dp)
                    )
                    TextButton(onClick = { run() }, enabled = !busy) {
                        Text(if (busy) "生成中…" else "生成", color = Forge.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                HorizontalDivider(color = Forge.stroke)

                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuickChip("敌人 AI") {
                        prompt = AiClient.promptNewScript("会左右巡逻、发现玩家就冲过来的敌人", "平台跳跃")
                    }
                    QuickChip("道具拾取") {
                        prompt = AiClient.promptNewScript("碰到金币加分播放音效并销毁，碰到尖刺扣血回到起点", "平台跳跃")
                    }
                    QuickChip("弹幕模式") {
                        prompt = AiClient.promptNewScript("自动向玩家方向发射子弹，每 0.6 秒一发", "弹幕射击")
                    }
                    QuickChip("解释代码") { prompt = AiClient.promptExplain(codeContext, "") }
                    QuickChip("优化代码") { prompt = AiClient.promptOptimize(codeContext) }
                }

                Box(
                    Modifier.fillMaxWidth().height(110.dp)
                        .background(Forge.panel).padding(10.dp)
                ) {
                    BasicTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        textStyle = TextStyle(color = Forge.text, fontSize = 12.sp, fontFamily = Forge.mono),
                        cursorBrush = SolidColor(Forge.accent),
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("输出", color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono)
                    Spacer(Modifier.weight(1f))
                    if (output.isNotBlank()) {
                        Text(
                            "复制", color = Forge.textDim, fontSize = 10.sp,
                            modifier = Modifier.clickable { clip.setText(AnnotatedString(output)) }.padding(6.dp)
                        )
                        Text(
                            "插入编辑器", color = Forge.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onInsert(output) }.padding(6.dp)
                        )
                    }
                }

                Box(
                    Modifier.weight(1f).fillMaxWidth()
                        .background(Forge.bg).padding(10.dp)
                ) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        when {
                            busy -> Text("▌ 正在请求模型…", color = Forge.accent, fontSize = 11.sp, fontFamily = Forge.mono)
                            error.isNotBlank() -> Text("✕ $error", color = Forge.danger, fontSize = 11.sp, fontFamily = Forge.mono)
                            output.isBlank() -> Text(
                                "选一个快捷提示，或自己描述要做的事。\n结果可以直接插进脚本编辑器。",
                                color = Forge.textFaint, fontSize = 10.sp, lineHeight = 16.sp
                            )
                            else -> Text(output, color = Forge.text, fontSize = 11.sp, fontFamily = Forge.mono, lineHeight = 16.sp)
                        }
                    }
                }
            }

            if (showSettings) {
                AiSettingsDialog(
                    current = settings,
                    onDismiss = { showSettings = false },
                    onSave = {
                        AiClient.save(ctx, it)
                        settings = it
                        showSettings = false
                    }
                )
            }
        }
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(3.dp)).background(Forge.panelHi)
            .clickable { onClick() }.padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(label, color = Forge.textDim, fontSize = 10.sp)
    }
}

@Composable
fun AiSettingsDialog(
    current: AiClient.Settings,
    onDismiss: () -> Unit,
    onSave: (AiClient.Settings) -> Unit
) {
    var base by remember { mutableStateOf(current.base) }
    var key by remember { mutableStateOf(current.key) }
    var model by remember { mutableStateOf(current.model) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(520.dp).clip(RoundedCornerShape(8.dp)).background(Forge.panel)
                .padding(16.dp)
        ) {
            Text("AI 设置", color = Forge.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "兼容 OpenAI /chat/completions 的任意端点。Key 只存在本机。",
                color = Forge.textFaint, fontSize = 9.sp
            )
            Spacer(Modifier.height(12.dp))
            FieldLabel("BASE URL")
            Input(base) { base = it }
            Spacer(Modifier.height(8.dp))
            FieldLabel("MODEL")
            Input(model) { model = it }
            Spacer(Modifier.height(8.dp))
            FieldLabel("API KEY")
            Input(key) { key = it }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("取消", color = Forge.textDim, fontSize = 12.sp) }
                TextButton(onClick = { onSave(AiClient.Settings(base.trim(), key.trim(), model.trim())) }) {
                    Text("保存", color = Forge.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun FieldLabel(t: String) {
    Text(t, color = Forge.textFaint, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
}

@Composable
private fun Input(value: String, onChange: (String) -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Forge.bg).padding(9.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Forge.text, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
            cursorBrush = SolidColor(Forge.accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
