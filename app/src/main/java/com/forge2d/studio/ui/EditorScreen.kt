package com.forge2d.studio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.HorizontalDivider
import com.forge2d.studio.engine.EngineHost
import com.forge2d.studio.engine.EngineView
import com.forge2d.studio.engine.NativeEngine
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun EditorScreen(state: EditorState, onExit: () -> Unit) {
    var scriptFile by remember { mutableStateOf<String?>(null) }
    var showNewScript by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            state.refreshStats()
            state.drainLogs()
        }
    }

    Column(Modifier.fillMaxSize().background(Forge.bg).systemBarsPadding()) {
        TopBar(state, onExit, onScript = { scriptFile = state.scripts.keys.firstOrNull() ?: "main.fgs" })
        Row(Modifier.fillMaxWidth().weight(1f)) {
            Rail(state)
            Box(Modifier.weight(1f).fillMaxHeight()) { Viewport(state) }
            Box(Modifier.width(312.dp).fillMaxHeight().background(Forge.panel)) {
                PanelHost(
                    state = state,
                    onOpenScript = { scriptFile = it },
                    onNewScript = { showNewScript = true },
                    onRename = { showRename = true }
                )
            }
        }
    }

    val editing = scriptFile
    if (editing != null) {
        ScriptEditorDialog(
            fileName = editing,
            initial = state.scripts[editing] ?: "",
            allScripts = state.scripts.keys.toList(),
            onDismiss = { scriptFile = null },
            onSave = { name, src -> state.saveScript(name, src) }
        )
    }

    if (showNewScript) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewScript = false },
            title = { Text("新建脚本", color = Forge.text) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("文件名 (如 boss.fgs)") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) state.newScript(name.trim())
                    showNewScript = false
                }) { Text("创建", color = Forge.accent) }
            },
            dismissButton = { TextButton(onClick = { showNewScript = false }) { Text("取消", color = Forge.textDim) } },
            containerColor = Forge.panelAlt
        )
    }

    if (showRename) {
        var name by remember { mutableStateOf(state.selected?.name ?: "") }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("节点重命名", color = Forge.text) },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    state.setS("name", name)
                    showRename = false
                }) { Text("确定", color = Forge.accent) }
            },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("取消", color = Forge.textDim) } },
            containerColor = Forge.panelAlt
        )
    }
}

/* ------------------------------------------------------------------ */
/* top bar                                                             */
/* ------------------------------------------------------------------ */
@Composable
private fun TopBar(state: EditorState, onExit: () -> Unit, onScript: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(46.dp).background(Forge.panel),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { state.saveToDisk(); onExit() }) {
            Icon(Icons.Default.ArrowBack, contentDescription = "back", tint = Forge.textDim, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(state.projectName, color = Forge.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "FORGE2D 3.0 · ${state.nodes.size} NODES · ${state.status}",
                color = Forge.textFaint,
                fontSize = 8.sp,
                fontFamily = Forge.mono
            )
        }
        Pill(
            text = if (state.playing) "RUNNING" else "EDIT",
            color = if (state.playing) Forge.warn else Forge.accent
        )
        Spacer(Modifier.width(6.dp))
        IconButton(onClick = { if (state.playing) state.stop() else state.play() }) {
            Icon(
                if (state.playing) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = "play",
                tint = if (state.playing) Forge.danger else Forge.accent,
                modifier = Modifier.size(22.dp)
            )
        }
        IconButton(onClick = { state.saveToDisk() }) {
            Icon(Icons.Default.Save, contentDescription = "save", tint = Forge.textDim, modifier = Modifier.size(18.dp))
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "menu", tint = Forge.textDim, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("添加精灵", fontSize = 12.sp) }, onClick = {
                    menu = false
                    state.addNode(1, "Sprite")
                })
                DropdownMenuItem(text = { Text("添加瓦片地图", fontSize = 12.sp) }, onClick = {
                    menu = false
                    state.addNode(3, "Tilemap")
                })
                DropdownMenuItem(text = { Text("添加粒子发射器", fontSize = 12.sp) }, onClick = {
                    menu = false
                    state.addNode(4, "Particles")
                })
                DropdownMenuItem(text = { Text("添加文字", fontSize = 12.sp) }, onClick = {
                    menu = false
                    state.addNode(2, "Label")
                })
                DropdownMenuItem(text = { Text("删除选中节点", fontSize = 12.sp) }, onClick = {
                    menu = false
                    state.deleteSelected()
                })
                DropdownMenuItem(text = { Text(if (state.gridOn) "关闭网格" else "打开网格", fontSize = 12.sp) }, onClick = {
                    menu = false
                    state.toggleGrid()
                })
                DropdownMenuItem(text = { Text("重置相机", fontSize = 12.sp) }, onClick = {
                    menu = false
                    state.setCamera(0f, 0f, 1f)
                })
                DropdownMenuItem(text = { Text("导出场景 JSON", fontSize = 12.sp) }, onClick = {
                    menu = false
                    state.saveToDisk()
                    state.appendLog("scene.json saved (${state.sceneJson.length} bytes)")
                })
            }
        }
    }
    HorizontalDivider(color = Forge.stroke, thickness = 1.dp)
}

/* ------------------------------------------------------------------ */
/* left rail                                                           */
/* ------------------------------------------------------------------ */
@Composable
private fun Rail(state: EditorState) {
    val tabs = listOf(
        Triple("层级", Icons.Default.Layers, 1),
        Triple("属性", Icons.Default.Tune, 2),
        Triple("资源", Icons.Default.Image, 3),
        Triple("控制台", Icons.Default.Terminal, 4),
        Triple("脚本", Icons.Default.Code, 5)
    )
    Column(
        Modifier.width(56.dp).fillMaxHeight().background(Forge.panel).padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        tabs.forEach { (label, icon, idx) ->
            RailButton(icon = icon, label = label, selected = state.tab == idx) { state.tab = idx }
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = { state.toggleGrid() }) {
            Icon(
                Icons.Default.GridOn,
                contentDescription = "grid",
                tint = if (state.gridOn) Forge.accent else Forge.textFaint,
                modifier = Modifier.size(16.dp)
            )
        }
        IconButton(onClick = { state.refresh() }) {
            Icon(Icons.Default.Refresh, contentDescription = "refresh", tint = Forge.textFaint, modifier = Modifier.size(16.dp))
        }
    }
}

/* ------------------------------------------------------------------ */
/* viewport                                                            */
/* ------------------------------------------------------------------ */
@Composable
private fun Viewport(state: EditorState) {
    Box(Modifier.fillMaxSize().background(Forge.bg)) {
        AndroidView(
            factory = { ctx -> EngineView(ctx) },
            modifier = Modifier.fillMaxSize()
        )

        val acc = remember { FloatArray(2) }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(state.playing) {
                    detectTapGestures { off ->
                        if (state.playing) {
                            EngineHost.onGl { NativeEngine.nativeTouch(0, off.x, off.y) }
                        } else {
                            val id = state.pick(off.x, off.y)
                            state.select(id)
                        }
                    }
                }
                .pointerInput(state.playing, state.zoom) {
                    if (!state.playing) {
                        detectDragGestures(
                            onDragStart = { off ->
                                val id = state.pick(off.x, off.y)
                                if (id >= 0) state.select(id)
                                acc[0] = 0f
                                acc[1] = 0f
                            },
                            onDrag = { change, drag ->
                                change.consume()
                                acc[0] += drag.x
                                acc[1] += drag.y
                            },
                            onDragEnd = {
                                if (state.selected != null) {
                                    state.nudgeSelected(acc[0] / state.zoom, acc[1] / state.zoom)
                                }
                                acc[0] = 0f
                                acc[1] = 0f
                            },
                            onDragCancel = { acc[0] = 0f; acc[1] = 0f }
                        )
                    }
                }
        )

        /* stats hud */
        Row(
            Modifier.align(Alignment.TopStart).padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Forge.panel.copy(alpha = 0.82f))
                .border(1.dp, Forge.stroke, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val s = state.stats
            StatChip("FPS", ((s[0] * 10).roundToInt() / 10f).toString())
            StatChip("DRAW", s[2].toInt().toString(), Forge.violet)
            StatChip("QUAD", s[3].toInt().toString(), Forge.warn)
            StatChip("NODE", s[4].toInt().toString(), Forge.textDim)
        }

        /* zoom cluster */
        Column(
            Modifier.align(Alignment.TopEnd).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MiniButton("+") { state.setCamera(state.camX, state.camY, (state.zoom * 1.25f).coerceAtMost(6f)) }
            MiniButton("−") { state.setCamera(state.camX, state.camY, (state.zoom / 1.25f).coerceAtLeast(0.15f)) }
            MiniButton("◎") { state.setCamera(0f, 0f, 1f) }
        }

        if (state.playing) {
            Joystick(
                Modifier.align(Alignment.BottomStart).padding(14.dp)
            ) { x, y -> EngineHost.onGl { NativeEngine.nativeSetAxis(0, x); NativeEngine.nativeSetAxis(1, y) } }

            Row(
                Modifier.align(Alignment.BottomEnd).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ActionButton("JUMP", Forge.accent) { down ->
                    EngineHost.onGl { NativeEngine.nativeAction("jump", down) }
                }
                ActionButton("FIRE", Forge.warn) { down ->
                    EngineHost.onGl { NativeEngine.nativeAction("fire", down) }
                }
            }
        } else {
            Text(
                "点击选择 · 拖动移动 · 双指? 用 ◎ 复位",
                color = Forge.textFaint,
                fontSize = 8.sp,
                fontFamily = Forge.mono,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
            )
        }
    }
}

@Composable
private fun MiniButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(28.dp).clip(RoundedCornerShape(6.dp))
            .background(Forge.panel.copy(alpha = 0.85f))
            .border(1.dp, Forge.stroke, RoundedCornerShape(6.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Forge.textDim, fontSize = 13.sp, fontFamily = Forge.mono)
    }
}

@Composable
private fun Joystick(modifier: Modifier, onChange: (Float, Float) -> Unit) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val radiusPx = with(density) { 42.dp.toPx() }
    Box(
        modifier
            .size(112.dp)
            .clip(CircleShape)
            .background(Forge.panel.copy(alpha = 0.55f))
            .border(1.dp, Forge.strokeHi, CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { knob = Offset.Zero },
                    onDrag = { change, drag ->
                        change.consume()
                        knob += drag
                        val len = knob.getDistance()
                        if (len > radiusPx) knob = knob * (radiusPx / len)
                        onChange(knob.x / radiusPx, knob.y / radiusPx)
                    },
                    onDragEnd = { knob = Offset.Zero; onChange(0f, 0f) },
                    onDragCancel = { knob = Offset.Zero; onChange(0f, 0f) }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color(0x22FFFFFF), radius = size.minDimension / 2f * 0.75f)
        }
        Box(
            Modifier
                .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                .size(44.dp)
                .clip(CircleShape)
                .background(Forge.accent.copy(alpha = 0.65f))
        )
    }
}

@Composable
private fun ActionButton(label: String, color: Color, onDown: (Boolean) -> Unit) {
    Box(
        Modifier
            .size(66.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.18f))
            .border(2.dp, color.copy(alpha = 0.7f), CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    onDown(true)
                    tryAwaitRelease()
                    onDown(false)
                })
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontSize = 10.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold)
    }
}

/* ------------------------------------------------------------------ */
/* panel host                                                          */
/* ------------------------------------------------------------------ */
@Composable
private fun PanelHost(
    state: EditorState,
    onOpenScript: (String) -> Unit,
    onNewScript: () -> Unit,
    onRename: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().height(38.dp).background(Forge.panelAlt),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val titles = listOf("层级", "属性", "资源", "控制台", "脚本")
            titles.forEachIndexed { i, t ->
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .background(if (state.tab == i + 1) Forge.panel else Color.Transparent)
                        .clickable { state.tab = i + 1 },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        t,
                        color = if (state.tab == i + 1) Forge.accent else Forge.textFaint,
                        fontSize = 10.sp,
                        fontWeight = if (state.tab == i + 1) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
        HorizontalDivider(color = Forge.stroke, thickness = 1.dp)
        Box(Modifier.fillMaxSize()) {
            when (state.tab) {
                2 -> InspectorPanel(state, onRename)
                3 -> AssetsPanel(state)
                4 -> ConsolePanel(state)
                5 -> ScriptsPanel(state, onOpenScript, onNewScript)
                else -> HierarchyPanel(state)
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* hierarchy                                                           */
/* ------------------------------------------------------------------ */
@Composable
private fun HierarchyPanel(state: EditorState) {
    Column(Modifier.fillMaxSize()) {
        SectionLabel("scene graph · ${state.nodes.size}", trailing = {
            Icon(
                Icons.Default.Add,
                contentDescription = "add",
                tint = Forge.accent,
                modifier = Modifier.size(14.dp).clickable { state.addNode(1, "Sprite") }
            )
        })
        if (state.nodes.isEmpty()) {
            EmptyHint("场景为空 — 从资源页或右上角菜单添加节点")
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(state.nodes) { n ->
                val sel = n.id == state.selectedId
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (sel) Forge.accentDim.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable { state.select(n.id) }
                        .padding(start = (8 + n.depth * 12).dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        n.kindName,
                        color = if (n.kind == 3) Forge.violet else Forge.accentDim,
                        fontSize = 8.sp,
                        fontFamily = Forge.mono,
                        modifier = Modifier.width(30.dp)
                    )
                    Text(
                        n.name,
                        color = if (sel) Forge.accent else Forge.text,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (n.script.isNotEmpty()) {
                        Text("λ", color = Forge.warn, fontSize = 10.sp, modifier = Modifier.padding(end = 4.dp))
                    }
                    Text(
                        if (n.visible) "◉" else "◌",
                        color = if (n.visible) Forge.textDim else Forge.textFaint,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { state.toggleVisible(n) }.padding(horizontal = 2.dp)
                    )
                }
                HorizontalDivider(color = Forge.stroke.copy(alpha = 0.4f), thickness = 1.dp)
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* inspector                                                           */
/* ------------------------------------------------------------------ */
@Composable
private fun InspectorPanel(state: EditorState, onRename: () -> Unit) {
    val n = state.selected
    if (n == null) {
        EmptyHint("未选中节点\n在视口里点一下任何精灵")
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(n.name, color = Forge.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    "#${n.id} · ${n.kindName} · tag=${if (n.tag.isEmpty()) "-" else n.tag}",
                    color = Forge.textFaint, fontSize = 8.sp, fontFamily = Forge.mono
                )
            }
            Text("重命名", color = Forge.accent, fontSize = 10.sp, modifier = Modifier.clickable { onRename() })
        }
        HorizontalDivider(color = Forge.stroke)

        SectionLabel("transform")
        StepperRow("X", n.x, 1f) { state.setF("x", it) }
        StepperRow("Y", n.y, 1f) { state.setF("y", it) }
        StepperRow("W", n.w, 1f) { state.setF("w", it) }
        StepperRow("H", n.h, 1f) { state.setF("h", it) }
        StepperRow("ROT", n.rot * 57.2958f, 5f) { state.setF("rot", it) }
        StepperRow("Z", n.z.toFloat(), 1f) { state.setF("z", it) }

        SectionLabel("sprite")
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("actors", "tiles", "").forEach { tex ->
                Pill(
                    text = if (tex.isEmpty()) "无" else tex,
                    color = if (n.tex == tex) Forge.accent else Forge.textDim,
                    bg = if (n.tex == tex) Forge.accentDim.copy(alpha = 0.3f) else Forge.panelHi
                ) { state.setS("tex", tex) }
            }
        }
        Spacer(Modifier.height(4.dp))
        StepperRow("FRAMES", n.frames.toFloat(), 1f) { state.setF("frames", it.coerceAtLeast(1f)) }
        StepperRow("FPS", 8f, 2f) { state.setF("fps", it) }
        StepperRow("ALPHA", 1f, 0.1f) { state.setF("alpha", it.coerceIn(0f, 1f)) }

        SectionLabel("physics")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("刚体", color = Forge.textDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = n.bodyOn,
                onCheckedChange = { state.setF("bodyOn", if (it) 1f else 0f) }
            )
        }
        if (n.bodyOn) {
            Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val types = listOf("静态" to 1, "动态" to 2, "触发" to 3)
                types.forEach { (label, v) ->
                    Pill(
                        text = label,
                        color = if (n.bodyType == v) Forge.accent else Forge.textDim,
                        bg = if (n.bodyType == v) Forge.accentDim.copy(alpha = 0.3f) else Forge.panelHi
                    ) { state.setF("bodyType", v.toFloat()) }
                }
            }
            Spacer(Modifier.height(4.dp))
            StepperRow("GRAV", 1f, 0.1f) { state.setF("bodyGrav", it) }
            StepperRow("FRIC", 0.2f, 0.05f) { state.setF("bodyFric", it.coerceIn(0f, 1f)) }
            StepperRow("REST", 0f, 0.05f) { state.setF("bodyRest", it.coerceIn(0f, 1f)) }
        }

        SectionLabel("script")
        if (state.scripts.isEmpty()) {
            Text("尚无脚本", color = Forge.textFaint, fontSize = 10.sp, modifier = Modifier.padding(10.dp))
        } else {
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.scripts.keys.forEach { file ->
                    val on = n.script == file
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                            .background(if (on) Forge.accentDim.copy(alpha = 0.25f) else Forge.panelHi)
                            .clickable { state.setS("script", if (on) "" else file) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("λ", color = if (on) Forge.accent else Forge.textFaint, fontSize = 11.sp)
                        Spacer(Modifier.width(6.dp))
                        Text(file, color = if (on) Forge.accent else Forge.textDim, fontSize = 10.sp, fontFamily = Forge.mono)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(10.dp)) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                    .background(Forge.danger.copy(alpha = 0.15f))
                    .border(1.dp, Forge.danger.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .clickable { state.deleteSelected() }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("删除节点", color = Forge.danger, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun StepperRow(label: String, value: Float, step: Float, onChange: (Float) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Forge.textDim, fontSize = 9.sp, fontFamily = Forge.mono, modifier = Modifier.width(48.dp))
        Text(
            ((value * 100).roundToInt() / 100f).toString(),
            color = Forge.text,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f)
        )
        StepBtn("−") { onChange((value - step)) }
        Spacer(Modifier.width(4.dp))
        StepBtn("+") { onChange((value + step)) }
    }
}

@Composable
private fun StepBtn(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(22.dp).clip(RoundedCornerShape(4.dp))
            .background(Forge.panelHi)
            .border(1.dp, Forge.stroke, RoundedCornerShape(4.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Forge.textDim, fontSize = 11.sp)
    }
}

/* ------------------------------------------------------------------ */
/* assets                                                              */
/* ------------------------------------------------------------------ */
@Composable
private fun AssetsPanel(state: EditorState) {
    val kinds = listOf(
        Triple("精灵节点", "带贴图的可见对象", 1),
        Triple("文字节点", "位图字体标签", 2),
        Triple("瓦片地图", "20x12 / 32px 地块", 3),
        Triple("粒子发射器", "GPU 友好的粒子", 4)
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SectionLabel("textures")
        listOf(
            "actors" to "256×64 · 角色 / 敌人 / 道具",
            "tiles" to "256×256 · 地形瓦片集",
            "font" to "352×180 · 16×6 位图字体"
        ).forEach { (name, desc) ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(26.dp).clip(RoundedCornerShape(4.dp))
                        .background(Forge.panelHi)
                        .border(1.dp, Forge.stroke, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center
                ) { Text(name.take(1).uppercase(), color = Forge.accent, fontSize = 12.sp) }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(name, color = Forge.text, fontSize = 11.sp, fontFamily = Forge.mono)
                    Text(desc, color = Forge.textFaint, fontSize = 8.sp)
                }
            }
        }
        SectionLabel("add node")
        kinds.forEach { (name, desc, kind) ->
            Row(
                Modifier.fillMaxWidth()
                    .clickable { state.addNode(kind, name) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("+", color = Forge.accent, fontSize = 14.sp, modifier = Modifier.width(18.dp))
                Column {
                    Text(name, color = Forge.text, fontSize = 11.sp)
                    Text(desc, color = Forge.textFaint, fontSize = 8.sp)
                }
            }
        }
        SectionLabel("engine")
        Column(Modifier.padding(horizontal = 10.dp)) {
            LabeledValue("version", "3.0.0 obsidian")
            LabeledValue("renderer", "GLES3 batcher")
            LabeledValue("physics", "AABB / circle / tilemap")
            LabeledValue("script", "ForgeScript tree-walk")
            LabeledValue("audio", "AAudio 16 voices")
            Spacer(Modifier.height(6.dp))
            LabeledValue("draw calls", state.stats[2].toInt().toString())
            LabeledValue("quads", state.stats[3].toInt().toString())
            LabeledValue("bodies", state.stats[5].toInt().toString())
            LabeledValue("particles", state.stats[6].toInt().toString())
        }
        Spacer(Modifier.height(20.dp))
    }
}

/* ------------------------------------------------------------------ */
/* console                                                             */
/* ------------------------------------------------------------------ */
@Composable
private fun ConsolePanel(state: EditorState) {
    Column(Modifier.fillMaxSize()) {
        SectionLabel("console", trailing = {
            Text(
                "清空",
                color = Forge.accent,
                fontSize = 9.sp,
                modifier = Modifier.clickable {
                    state.logs = ""
                    EngineHost.onGl { NativeEngine.nativeClearLog() }
                }
            )
        })
        Box(
            Modifier.fillMaxSize().background(Forge.bg)
                .verticalScroll(rememberScrollState())
                .padding(8.dp)
        ) {
            Text(
                state.logs.ifBlank { "> engine idle" },
                color = Forge.textDim,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 12.sp
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* scripts                                                             */
/* ------------------------------------------------------------------ */
@Composable
private fun ScriptsPanel(state: EditorState, onOpen: (String) -> Unit, onNew: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        SectionLabel("forgescript", trailing = {
            Text("新建", color = Forge.accent, fontSize = 9.sp, modifier = Modifier.clickable { onNew() })
        })
        if (state.scripts.isEmpty()) EmptyHint("点击右上角新建脚本")
        LazyColumn(Modifier.fillMaxSize()) {
            items(state.scripts.keys.toList()) { name ->
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { onOpen(name) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("λ", color = Forge.warn, fontSize = 12.sp, modifier = Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, color = Forge.text, fontSize = 11.sp, fontFamily = Forge.mono)
                        Text(
                            "${state.scripts[name]?.lines()?.size ?: 0} 行 · 点击编辑",
                            color = Forge.textFaint, fontSize = 8.sp
                        )
                    }
                    Text("›", color = Forge.textFaint, fontSize = 14.sp)
                }
                HorizontalDivider(color = Forge.stroke.copy(alpha = 0.4f), thickness = 1.dp)
            }
        }
    }
}