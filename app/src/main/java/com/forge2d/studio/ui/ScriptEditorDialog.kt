package com.forge2d.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun ScriptEditorDialog(
    fileName: String,
    initial: String,
    allScripts: List<String>,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var value by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(initial)) }
    var aiOpen by remember { mutableStateOf(false) }
    val text = value.text
    var name by remember { mutableStateOf(fileName) }
    var showApi by remember { mutableStateOf(true) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Forge.bg)) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().height(46.dp).background(Forge.panel),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("关闭", color = Forge.textDim, fontSize = 12.sp) }
                    Column(Modifier.weight(1f)) {
                        Text(name, color = Forge.text, fontSize = 13.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold)
                        Text(
                            "${text.lines().size} 行 · ${text.length} 字符 · ForgeScript",
                            color = Forge.textFaint, fontSize = 8.sp, fontFamily = Forge.mono
                        )
                    }
                    Text(
                        "AI",
                        color = Forge.violet,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { aiOpen = true }
                            .padding(horizontal = 8.dp)
                    )
                    Text(
                        if (showApi) "隐藏 API" else "API 速查",
                        color = Forge.accent,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clickable { showApi = !showApi }
                            .padding(horizontal = 8.dp)
                    )
                    TextButton(onClick = { onSave(name, text) }) {
                        Text("保存并编译", color = Forge.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                HorizontalDivider(color = Forge.stroke)
                Row(Modifier.fillMaxSize()) {
                    CodeEditor(
                        value = value,
                        onValueChange = { value = it },
                        modifier = Modifier.weight(1f).fillMaxHeight().background(Forge.bg)
                    )
                    if (showApi) {
                        Box(Modifier.width(280.dp).fillMaxHeight().background(Forge.panel)) {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp)) {
                                Text(
                                    "FORGESCRIPT API",
                                    color = Forge.accent, fontSize = 9.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(6.dp))
                                ApiSection(
                                    "事件",
                                    listOf(
                                        "on start { }" to "节点创建时执行一次",
                                        "on update(dt) { }" to "每帧执行, dt 为秒",
                                        "on collide(other) { }" to "碰撞/触发, other 是对端节点名",
                                        "on touch(tx, ty) { }" to "点击命中此节点"
                                    )
                                )
                                ApiSection(
                                    "内建变量",
                                    listOf(
                                        "x, y" to "节点世界坐标 (可写)",
                                        "vx, vy" to "刚体速度",
                                        "grounded" to "是否着地 0/1",
                                        "ix, iy" to "虚拟摇杆轴 -1..1",
                                        "dt, time" to "帧间隔 / 运行时间",
                                        "cam_x, cam_y" to "相机位置"
                                    )
                                )
                                ApiSection(
                                    "动作",
                                    listOf(
                                        "push(vx, vy)" to "设置刚体速度",
                                        "impulse(dx, dy)" to "速度叠加",
                                        "move(dx, dy)" to "直接位移",
                                        "setpos(x, y)" to "传送到坐标",
                                        "scale(s)" to "缩放",
                                        "rotate(deg)" to "旋转角度",
                                        "tint(r,g,b,a)" to "0..1 颜色",
                                        "visible(0/1)" to "显隐",
                                        "text(\"内容\")" to "改写标签文字",
                                        "emit(n)" to "粒子爆发"
                                    )
                                )
                                ApiSection(
                                    "世界",
                                    listOf(
                                        "spawn(\"模板\", x, y)" to "从节点模板复制一个实例",
                                        "destroy()" to "销毁自身",
                                        "find_x(name)" to "读其它节点坐标",
                                        "find_y(name)" to "读其它节点坐标",
                                        "dist_to(name)" to "与目标距离",
                                        "tag_count(tag)" to "同标签节点数",
                                        "action(\"jump\")" to "按键是否按住",
                                        "play(\"coin\")" to "播放音效",
                                        "restart()" to "重开场景",
                                        "goto_scene(\"Main\")" to "切换已注册场景"
                                    )
                                )
                                ApiSection(
                                    "数学",
                                    listOf(
                                        "rand(a,b)" to "随机数",
                                        "abs / sin / cos" to "基础数学",
                                        "floor / ceil / round" to "取整",
                                        "sqrt / min / max" to "数值",
                                        "clamp(v,a,b)" to "钳制",
                                        "sign(v)" to "符号"
                                    )
                                )
                                Text(
                                    "可用脚本: " + allScripts.joinToString(", "),
                                    color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono
                                )
                            }
                        }
                    }
                }
            }

            if (aiOpen) {
                AiSheet(
                    title = name,
                    initialPrompt = "",
                    codeContext = value.text,
                    onDismiss = { aiOpen = false },
                    onInsert = { code ->
                        value = androidx.compose.ui.text.input.TextFieldValue(code)
                        aiOpen = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ApiSection(title: String, rows: List<Pair<String, String>>) {
    Text(title, color = Forge.warn, fontSize = 9.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold)
    rows.forEach { (sig, desc) ->
        Text(sig, color = Forge.text, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        if (desc.isNotEmpty()) {
            Text(desc, color = Forge.textFaint, fontSize = 8.sp)
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ApiSectionSimple(title: String, sigs: List<String>) {
    Text(title, color = Forge.warn, fontSize = 9.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold)
    sigs.forEach { Text(it, color = Forge.text, fontSize = 9.sp, fontFamily = FontFamily.Monospace) }
    Spacer(Modifier.height(8.dp))
}