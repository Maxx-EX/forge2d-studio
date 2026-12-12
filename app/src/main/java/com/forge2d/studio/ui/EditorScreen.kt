package com.forge2d.studio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.HorizontalDivider
import com.forge2d.studio.art.Assets
import com.forge2d.studio.engine.EngineHost
import com.forge2d.studio.engine.EngineView
import com.forge2d.studio.engine.NativeEngine
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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

    var pickTarget by remember { mutableStateOf("tileset") }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            try {
                val bmp = android.graphics.BitmapFactory.decodeStream(state.ctx.contentResolver.openInputStream(uri))
                    ?: throw IllegalStateException("无法解码图片")
                /* premultiplied ARGB is what the uploader expects */
                val safe = if (bmp.config == android.graphics.Bitmap.Config.ARGB_8888) bmp
                else bmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                EngineHost.onGl { NativeEngine.nativeSetPlaying(false) }
                if (pickTarget == "texture") {
                    val name = "user_" + System.currentTimeMillis().toString(36)
                    Assets.uploadBitmap(name, safe)
                    state.applyTexture(name)
                    state.appendLog("[texture] 已导入 $name (${safe.width}×${safe.height})")
                } else {
                    state.importTileset(safe, 32)
                }
            } catch (t: Throwable) {
                state.appendLog("[tileset] 导入失败: ${t.message}")
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Forge.bg).systemBarsPadding()) {
        TopBar(state, onExit, onScript = { scriptFile = state.scripts.keys.firstOrNull() ?: "main.fgs" })
        Row(Modifier.fillMaxWidth().weight(1f)) {
            Rail(state)
            Box(Modifier.weight(1f).fillMaxHeight()) { Viewport(state) }
            Box(Modifier.width(312.dp).fillMaxHeight().background(Forge.panel)) {
                if (state.tileMode) {
                    TilemapPanel(state, onImport = { pickTarget = "tileset"; picker.launch("image/*") })
                } else {
                    PanelHost(
                        state = state,
                        onOpenScript = { scriptFile = it },
                        onNewScript = { showNewScript = true },
                        onRename = { showRename = true },
                        onPickTileset = { pickTarget = "tileset"; picker.launch("image/*") },
                        onPickTexture = { pickTarget = "texture"; picker.launch("image/*") }
                    )
                }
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
        Modifier.fillMaxWidth().height(50.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(Forge.panel, Forge.panelTop, Forge.panel)
                )
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconAction(Icons.Default.ArrowBack, Forge.textDim, 18.dp) { state.saveToDisk(); onExit() }
        Spacer(Modifier.width(2.dp))
        Box(
            Modifier.size(30.dp).clip(Forge.r6).background(Forge.accentSoft)
                .border(1.dp, Forge.accent.copy(alpha = 0.35f), Forge.r6),
            contentAlignment = Alignment.Center
        ) {
            Text("F", color = Forge.accent, fontSize = 17.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                state.projectName,
                color = Forge.text, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                "GEN 3 · ${state.nodes.size} NODES · ${state.status}",
                color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono, letterSpacing = 0.3.sp
            )
        }
        Pill(
            text = if (state.tileMode) "TILE" else if (state.playing) "RUNNING" else "EDIT",
            color = if (state.tileMode) Forge.violet else if (state.playing) Forge.warn else Forge.accent,
            onClick = { if (!state.playing) state.enterTileMode() }
        )
        Spacer(Modifier.width(4.dp))
        IconAction(
            Icons.Default.GridOn,
            if (state.tileMode) Forge.violet else Forge.textDim,
            18.dp,
            if (state.tileMode) Forge.violet.copy(alpha = 0.14f) else Color.Transparent
        ) { if (state.tileMode) state.tileMode = false else state.enterTileMode() }
        IconAction(
            if (state.playing) Icons.Default.Stop else Icons.Default.PlayArrow,
            if (state.playing) Forge.danger else Forge.accent,
            24.dp,
            if (state.playing) Forge.danger.copy(alpha = 0.12f) else Forge.accentSoft
        ) { if (state.playing) state.stop() else state.play() }
        IconAction(Icons.Default.Save, Forge.textDim, 18.dp) { state.saveToDisk() }
        Box {
            IconAction(Icons.Default.MoreVert, Forge.textDim, 18.dp) { menu = true }
            DropdownMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                containerColor = Forge.panelAlt
            ) {
                DropdownMenuItem(text = { Text("添加精灵", fontSize = 12.sp) }, onClick = {
                    menu = false; state.addNode(1, "Sprite")
                })
                DropdownMenuItem(text = { Text("添加瓦片地图", fontSize = 12.sp) }, onClick = {
                    menu = false; state.addNode(3, "Tilemap"); state.refreshTileInfo()
                })
                DropdownMenuItem(text = { Text("添加粒子发射器", fontSize = 12.sp) }, onClick = {
                    menu = false; state.addNode(4, "Particles")
                })
                DropdownMenuItem(text = { Text("添加文字", fontSize = 12.sp) }, onClick = {
                    menu = false; state.addNode(2, "Label")
                })
                DropdownMenuItem(text = { Text("删除选中节点", fontSize = 12.sp) }, onClick = {
                    menu = false; state.deleteSelected()
                })
                HorizontalDivider(color = Forge.stroke)
                DropdownMenuItem(text = { Text("瓦片地图页", fontSize = 12.sp) }, onClick = {
                    menu = false; state.enterTileMode()
                })
                DropdownMenuItem(
                    text = { Text(if (state.gridOn) "关闭网格" else "打开网格", fontSize = 12.sp) },
                    onClick = { menu = false; state.toggleGrid() }
                )
                DropdownMenuItem(text = { Text("重置相机", fontSize = 12.sp) }, onClick = {
                    menu = false; state.setCamera(0f, 0f, 1f)
                })
                if (state.extraScenes.isNotEmpty()) {
                    HorizontalDivider(color = Forge.stroke)
                    state.extraScenes.keys.forEach { name ->
                        DropdownMenuItem(
                            text = { Text("场景 · $name", fontSize = 12.sp) },
                            onClick = { menu = false; state.switchScene(name) }
                        )
                    }
                }
                HorizontalDivider(color = Forge.stroke)
                DropdownMenuItem(text = { Text("保存 scene.json", fontSize = 12.sp) }, onClick = {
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
        Modifier.width(62.dp).fillMaxHeight()
            .background(Brush.verticalGradient(listOf(Forge.panel, Forge.bg)))
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        /* brand tick */
        tabs.forEach { (label, icon, idx) ->
            RailButton(icon = icon, label = label, selected = state.tab == idx) { state.tab = idx }
        }
        Spacer(Modifier.weight(1f))
        DividerLine(0.7f)
        ColSpacer(4)
        IconAction(
            Icons.Default.GridOn,
            if (state.gridOn) Forge.accent else Forge.textFaint,
            17.dp,
            if (state.gridOn) Forge.accentSoft else Color.Transparent
        ) { state.toggleGrid() }
        IconAction(Icons.Default.Refresh, Forge.textFaint, 17.dp) { state.refresh() }
        ColSpacer(6)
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
                .pointerInput(state.playing, state.tileMode, state.tileTool) {
                    detectTapGestures { off ->
                        when {
                            state.playing -> EngineHost.onGl { NativeEngine.nativeTouch(0, off.x, off.y) }
                            state.tileMode -> {
                                val w = state.screenToWorld(off.x, off.y)
                                if (w != null) {
                                    if (state.tileTool == EditorState.TILE_RECT) {
                                        val n = state.tileNode()
                                        val c = if (n != null) state.cellOf(w[0], w[1]) else null
                                        if (c != null) state.rectCommit(c[0], c[1], c[0], c[1])
                                    } else {
                                        state.paintAt(w[0], w[1], true)
                                        state.refreshTileInfo()
                                    }
                                }
                            }
                            else -> {
                                val id = state.pick(off.x, off.y)
                                state.select(id)
                            }
                        }
                    }
                }
                .pointerInput(state.playing, state.tileMode, state.tileTool) {
                    if (!state.playing && state.tileMode && state.tileTool == EditorState.TILE_BRUSH) {
                        detectDragGestures(
                            onDragStart = { off ->
                                val w = state.screenToWorld(off.x, off.y)
                                if (w != null) state.paintAt(w[0], w[1], true)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val w = state.screenToWorld(change.position.x, change.position.y)
                                if (w != null) state.paintAt(w[0], w[1], false)
                            },
                            onDragEnd = { state.refreshTileInfo() },
                            onDragCancel = { state.refreshTileInfo() }
                        )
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
            Modifier.align(Alignment.TopStart).padding(8.dp)
                .clip(Forge.r6)
                .background(Forge.shade.copy(alpha = 0.80f))
                .border(1.dp, Color(0x33FFFFFF), Forge.r6)
                .padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val s = state.stats
            StatChip("FPS", ((s[0] * 10).roundToInt() / 10f).toString())
            Hairline()
            StatChip("DRAW", s[2].toInt().toString(), Forge.violet)
            Hairline()
            StatChip("QUAD", s[3].toInt().toString(), Forge.warn)
            Hairline()
            StatChip("NODE", s[4].toInt().toString(), Forge.onShade)
        }

        /* zoom cluster */
        Column(
            Modifier.align(Alignment.TopEnd).padding(8.dp)
                .clip(Forge.r10)
                .background(Forge.shade.copy(alpha = 0.80f))
                .border(1.dp, Color(0x33FFFFFF), Forge.r10)
                .padding(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MiniButton("+") { state.setCamera(state.camX, state.camY, (state.zoom * 1.25f).coerceAtMost(6f)) }
            Box(Modifier.size(width = 20.dp, height = 1.dp).background(Color(0x33FFFFFF)))
            MiniButton("−") { state.setCamera(state.camX, state.camY, (state.zoom / 1.25f).coerceAtLeast(0.15f)) }
            Box(Modifier.size(width = 20.dp, height = 1.dp).background(Color(0x33FFFFFF)))
            MiniButton("◎") { state.setCamera(0f, 0f, 1f) }
        }

        if (state.playing) {
            var slow by remember { mutableStateOf(false) }
            Row(
                Modifier.align(Alignment.TopEnd).padding(end = 8.dp, top = 122.dp)
                    .clip(RoundedCornerShape(100))
                    .background(Forge.shade.copy(alpha = 0.82f))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(100))
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(1.0f to "1×", 0.35f to "0.35×").forEach { (v, label) ->
                    val on = (v == 1.0f) != slow
                    Box(
                        Modifier.clip(RoundedCornerShape(100))
                            .background(if (on) Forge.accentSoft else Color.Transparent)
                            .clickable {
                                slow = v != 1.0f
                                EngineHost.onGl { NativeEngine.nativeTimeScale(v) }
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            label,
                            color = if (on) Color(0xFF7BE8D4) else Color(0xFF9AA6B6),
                            fontSize = 11.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold
                        )
                    }
                }
                Box(Modifier.size(width = 1.dp, height = 12.dp).background(Forge.stroke))
                Box(
                    Modifier.clip(RoundedCornerShape(100))
                        .clickable { EngineHost.onGl { NativeEngine.nativeFade(0.4f) } }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text("FADE", color = Color(0xFFB9B2FF), fontSize = 11.sp, fontFamily = Forge.mono, fontWeight = FontWeight.Bold)
                }
            }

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
            Row(
                Modifier.align(Alignment.BottomStart).padding(8.dp)
                    .clip(RoundedCornerShape(100))
                    .background(Forge.shade.copy(alpha = 0.72f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "TAP 选择 · DRAG 移动 · ◎ 复位",
                    color = Color(0xFFC9D3E0),
                    fontSize = 9.sp,
                    fontFamily = Forge.mono,
                    letterSpacing = 0.3.sp
                )
            }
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
        Text(text, color = Color(0xFFDCE4EE), fontSize = 15.sp, fontFamily = Forge.mono)
    }
}

@Composable
private fun Joystick(modifier: Modifier, onChange: (Float, Float) -> Unit) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val radiusPx = with(density) { 42.dp.toPx() }
    Box(
        modifier
            .size(118.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(Forge.panelHi.copy(alpha = 0.55f), Forge.bgDeep.copy(alpha = 0.65f))
                )
            )
            .border(1.dp, Forge.strokeHi.copy(alpha = 0.9f), CircleShape)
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
            val r = size.minDimension / 2f
            drawCircle(Forge.accent.copy(alpha = 0.05f), radius = r * 0.78f)
            drawCircle(Forge.strokeHi.copy(alpha = 0.55f), radius = r * 0.78f, style = Stroke(width = 1f))
            for (i in 0 until 4) {
                val a = (Math.PI / 2 * i).toFloat()
                drawLine(
                    Forge.textFaint.copy(alpha = 0.35f),
                    Offset(r + cos(a - Math.PI.toFloat() / 2) * r * 0.62f, r + sin(a - Math.PI.toFloat() / 2) * r * 0.62f),
                    Offset(r + cos(a - Math.PI.toFloat() / 2) * r * 0.82f, r + sin(a - Math.PI.toFloat() / 2) * r * 0.82f),
                    strokeWidth = 1.5f
                )
            }
        }
        Box(
            Modifier
                .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                .size(46.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(listOf(Forge.accent.copy(alpha = 0.75f), Forge.accentDim))
                )
                .border(1.dp, Forge.accent.copy(alpha = 0.9f), CircleShape)
        )
    }
}

@Composable
private fun ActionButton(label: String, color: Color, onDown: (Boolean) -> Unit) {
    Box(
        Modifier
            .size(70.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(listOf(color.copy(alpha = 0.26f), color.copy(alpha = 0.10f)))
            )
            .border(1.5.dp, color.copy(alpha = 0.8f), CircleShape)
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
    onRename: () -> Unit,
    onPickTileset: () -> Unit,
    onPickTexture: () -> Unit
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
                3 -> AssetsPanel(state, onPickTileset, onPickTexture)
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
private fun AssetsPanel(
    state: EditorState,
    onPickTileset: () -> Unit,
    onPickTexture: () -> Unit
) {
    val actors = Assets.actorsBitmap
    val tiles = Assets.tilesBitmap

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val sel = state.selected
        SectionLabel("selection", trailing = {
            Text(
                if (sel == null) "未选中" else "#${sel.id} ${sel.name}",
                color = if (sel == null) Forge.textFaint else Forge.accent,
                fontSize = 9.sp, fontFamily = Forge.mono
            )
        })
        if (sel == null) {
            EmptyHint("先在层级或视口里选一个节点")
        }

        /* ---- actor sheet ---- */
        SectionLabel("actors · 256×64 · 16 帧")
        if (actors != null) {
            PanelCard(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Image(
                    bitmap = actors.asImageBitmap(),
                    contentDescription = "actors",
                    modifier = Modifier.fillMaxWidth().height(70.dp).padding(8.dp),
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.None
                )
            }
            /* clickable cells — same geometry as Assets.actorUv (4 x 4 grid) */
            val img = actors.asImageBitmap()
            Column(Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
                for (row in 0 until 4) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (col in 0 until 4) {
                            val cell = row * 4 + col
                            val frames = when (cell) {
                                Assets.A_HERO_WALK -> 3
                                Assets.A_SLIME -> 3
                                Assets.A_BAT -> 2
                                else -> 1
                            }
                            Box(
                                Modifier.weight(1f).aspectRatio(1f)
                                    .clip(Forge.r4)
                                    .background(Forge.panelAlt)
                                    .border(1.dp, Forge.stroke, Forge.r4)
                                    .clickable(enabled = sel != null) { state.applyActorCell(cell, frames) }
                            ) {
                                Canvas(Modifier.fillMaxSize().padding(2.dp)) {
                                    val cw = img.width / 4f
                                    val ch = img.height / 4f
                                    drawImage(
                                        image = img,
                                        srcOffset = androidx.compose.ui.unit.IntOffset((col * cw).toInt(), (row * ch).toInt()),
                                        srcSize = androidx.compose.ui.unit.IntSize(cw.toInt(), ch.toInt()),
                                        dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
                                        filterQuality = FilterQuality.None
                                    )
                                }
                                Text(
                                    "$cell",
                                    color = Forge.textFaint, fontSize = 8.sp, fontFamily = Forge.mono,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        } else {
            EmptyHint("引擎尚未就绪")
        }

        /* ---- tileset ---- */
        SectionLabel("tiles · 8×8 图集")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (tiles != null) {
                PanelCard(Modifier.size(64.dp)) {
                    Image(
                        bitmap = tiles.asImageBitmap(),
                        contentDescription = "tiles",
                        modifier = Modifier.fillMaxSize().padding(3.dp),
                        contentScale = ContentScale.Fit,
                        filterQuality = FilterQuality.None
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("内置 12 种地块", color = Forge.text, fontSize = 12.sp)
                Text(
                    "草 / 泥 / 石 / 砖 / 水 / 岩浆 / 单向 / 尖刺 / 梯 / 箱 / 火把 / 冰",
                    color = Forge.textFaint, fontSize = 9.sp, lineHeight = 13.sp
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssetAction("打开瓦片页") { state.enterTileMode() }
            AssetAction("导入 PNG 图集") { onPickTileset() }
        }

        /* ---- textures ---- */
        SectionLabel("textures")
        AssetAction("把相册图片设为当前节点贴图", wide = true) { onPickTexture() }

        SectionLabel("add node")
        val kinds = listOf(
            Triple("精灵节点", "带贴图的可见对象", 1),
            Triple("文字节点", "位图字体标签", 2),
            Triple("瓦片地图", "20×12 / 32px 地块", 3),
            Triple("粒子发射器", "GPU 友好的粒子", 4)
        )
        kinds.forEach { (name, desc, kind) ->
            Row(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 1.dp)
                    .clip(Forge.r4)
                    .clickable { state.addNode(kind, name) }
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("+", color = Forge.accent, fontSize = 15.sp, modifier = Modifier.width(20.dp))
                Column {
                    Text(name, color = Forge.text, fontSize = 12.sp)
                    Text(desc, color = Forge.textFaint, fontSize = 9.sp)
                }
            }
        }

        SectionLabel("engine")
        Column(Modifier.padding(horizontal = 10.dp)) {
            LabeledValue("version", NativeEngine.nativeVersion())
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

@Composable
private fun AssetAction(label: String, wide: Boolean = false, onClick: () -> Unit) {
    Box(
        (if (wide) Modifier.fillMaxWidth() else Modifier).padding(horizontal = if (wide) 8.dp else 0.dp)
            .clip(Forge.r4)
            .background(Forge.panel)
            .border(1.dp, Forge.stroke, Forge.r4)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(label, color = Forge.accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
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