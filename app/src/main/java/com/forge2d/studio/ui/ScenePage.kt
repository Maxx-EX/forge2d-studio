package com.forge2d.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.forge2d.studio.engine.EngineHost
import com.forge2d.studio.engine.EngineView
import com.forge2d.studio.engine.NativeEngine

/** 引擎渲染视图。常驻在编辑器里，任何页面切换都不重建 GL 上下文。 */
@Composable
fun SceneSurface(state: EditorState, page: StudioPage) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize().background(Forge.bgDeep)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c -> EngineView(c) }
        )
        // 指针层：编辑选中 / 瓦片绘制 / 运行时触控，全都走同一个入口
        if (page == StudioPage.SCENE || page == StudioPage.TILES) {
            Box(
                Modifier.fillMaxSize().pointerInput(state.playing, state.tileMode, state.zoom) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val p0 = down.position
                        var moved = false
                        when {
                            state.playing -> EngineHost.onGl {
                                NativeEngine.nativeTouch(0, p0.x / size.width, p0.y / size.height)
                            }
                            state.tileMode -> {
                                state.screenToWorld(p0.x, p0.y)?.let { state.paintAt(it[0], it[1], true) }
                            }
                            else -> {
                                val id = state.pick(p0.x, p0.y)
                                if (id >= 0) state.select(id)
                            }
                        }
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull() ?: break
                            if (!ch.pressed) break
                            if ((ch.position - p0).getDistance() > 10f) moved = true
                            if (moved) {
                                when {
                                    state.playing -> EngineHost.onGl {
                                        NativeEngine.nativeTouch(
                                            1, ch.position.x / size.width, ch.position.y / size.height
                                        )
                                    }
                                    state.tileMode -> state.screenToWorld(ch.position.x, ch.position.y)
                                        ?.let { state.paintAt(it[0], it[1], false) }
                                    else -> {
                                        val dx = (ch.position.x - ch.previousPosition.x) / state.zoom
                                        val dy = (ch.position.y - ch.previousPosition.y) / state.zoom
                                        if (state.selectedId >= 0) state.nudgeSelected(dx, dy)
                                    }
                                }
                                ch.consume()
                            }
                        }
                        if (state.playing) {
                            EngineHost.onGl { NativeEngine.nativeTouch(2, 0.5f, 0.5f) }
                        }
                    }
                }
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* scene page overlays                                                 */
/* ------------------------------------------------------------------ */
@Composable
fun SceneOverlay(
    state: EditorState,
    onTiles: () -> Unit,
    onCode: () -> Unit,
    onAnim: () -> Unit
) {
    var listOpen by remember { mutableStateOf(false) }
    val s = state.stats

    Box(Modifier.fillMaxSize()) {

        /* HUD -------------------------------------------------------- */
        Row(
            Modifier.align(Alignment.TopStart).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            HudChip("${s[0].toInt()} FPS", if (s[0] > 50f) Forge.accent else Forge.warn)
            HudChip("${s[1].toInt()} N", Forge.textDim)
            HudChip("${s[2].toInt()} DRW", Forge.textDim)
            HudChip("×" + String.format("%.1f", state.zoom), Forge.textFaint)
            if (state.tileMode) HudChip("TILE", Forge.amber)
            if (state.playing) HudChip("LIVE", Forge.danger)
        }

        /* tool rail -------------------------------------------------- */
        Column(
            Modifier.align(Alignment.TopEnd).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ToolBtn("+S", Forge.accent) { state.addNode(1, "sprite") }
            ToolBtn("+L", Forge.violet) { state.addNode(2, "label") }
            ToolBtn("▦", Forge.amber) { onTiles() }
            ToolBtn("◔", Forge.accent) { onAnim() }
            ToolBtn("#", Forge.textDim) { state.toggleGrid() }
            ToolBtn("⌖", Forge.textDim) { state.setCamera(640f, 288f, 1f) }
            ToolBtn("▤", Forge.textDim) { listOpen = !listOpen }
        }

        /* node list -------------------------------------------------- */
        if (listOpen) {
            PanelCard(
                Modifier.align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 58.dp)
                    .width(196.dp)
                    .height(230.dp)
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "节点 ${state.nodes.size}", color = Forge.text,
                            fontSize = 11.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "×", color = Forge.textFaint, fontSize = 12.sp,
                            modifier = Modifier.clickable { listOpen = false }.padding(4.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        state.nodes.forEach { n ->
                            val on = n.id == state.selectedId
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(Forge.r2)
                                    .background(if (on) Forge.accentSoft else androidx.compose.ui.graphics.Color.Transparent)
                                    .clickable { state.select(n.id) }
                                    .padding(horizontal = 5.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    n.kindName, color = if (on) Forge.accent else Forge.textFaint,
                                    fontSize = 8.sp, modifier = Modifier.width(30.dp)
                                )
                                Text(
                                    n.name, color = if (on) Forge.text else Forge.textDim,
                                    fontSize = 10.sp, maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        /* selected strip --------------------------------------------- */
        val sel = state.selected
        if (sel != null && !state.playing) {
            Row(
                Modifier.align(Alignment.BottomStart).padding(8.dp)
                    .clip(Forge.r6)
                    .background(Forge.panel.copy(alpha = 0.95f))
                    .border(1.dp, Forge.stroke, Forge.r6)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.width(84.dp)) {
                    Text(
                        sel.name, color = Forge.text, fontSize = 10.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1
                    )
                    Text(
                        "${sel.kindName} · #${sel.id}",
                        color = Forge.textFaint, fontSize = 8.sp
                    )
                }
                MiniStep("X", sel.x) { state.setF("x", sel.x + it) }
                MiniStep("Y", sel.y) { state.setF("y", sel.y + it) }
                MiniStep("W", sel.w) { state.setF("w", sel.w + it) }
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier.clip(Forge.r2).background(Forge.danger.copy(alpha = 0.12f))
                        .clickable { state.deleteSelected() }
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                ) { Text("删", color = Forge.danger, fontSize = 10.sp) }
            }
        }

        /* joystick --------------------------------------------------- */
        if (state.playing) {
            Joystick(Modifier.align(Alignment.BottomStart).padding(18.dp))
            Row(
                Modifier.align(Alignment.BottomEnd).padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoundAction("A", Forge.accent) { pressAction("a") }
                RoundAction("B", Forge.violet) { pressAction("b") }
            }
        } else {
            Row(
                Modifier.align(Alignment.BottomEnd).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BarChip("脚本", Forge.accent) { onCode() }
                BarChip("瓦片页", Forge.amber) { onTiles() }
            }
        }
    }
}

private fun pressAction(name: String) {
    EngineHost.onGl { NativeEngine.nativeAction(name, true) }
    EngineHost.onGl { NativeEngine.nativeAction(name, false) }
}

@Composable
fun HudChip(text: String, color: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier.clip(Forge.r2)
            .background(Forge.panel.copy(alpha = 0.86f))
            .border(1.dp, Forge.stroke, Forge.r2)
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Text(text, color = color, fontSize = 8.sp, fontFamily = Forge.mono)
    }
}

@Composable
private fun ToolBtn(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(Forge.r6)
            .background(Forge.panel.copy(alpha = 0.94f))
            .border(1.dp, Forge.stroke, Forge.r6)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = color, fontSize = 11.sp, fontFamily = Forge.mono)
    }
}

@Composable
private fun MiniStep(label: String, value: Float, onStep: (Float) -> Unit) {
    Column(Modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Forge.textFaint, fontSize = 8.sp, fontFamily = Forge.mono)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹", color = Forge.textDim, fontSize = 12.sp,
                modifier = Modifier.clickable { onStep(-4f) }.padding(horizontal = 3.dp)
            )
            Text(
                value.toInt().toString(), color = Forge.text,
                fontSize = 10.sp, fontFamily = Forge.mono, modifier = Modifier.width(26.dp)
            )
            Text(
                "›", color = Forge.textDim, fontSize = 12.sp,
                modifier = Modifier.clickable { onStep(4f) }.padding(horizontal = 3.dp)
            )
        }
    }
}

@Composable
private fun Joystick(modifier: Modifier) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    val r = 46f
    Box(
        modifier.size((r * 2 + 14).dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val d = awaitFirstDown()
                    val c = Offset(size.width / 2f, size.height / 2f)
                    fun push(p: Offset) {
                        var v = p - c
                        val len = v.getDistance()
                        if (len > r) v = v / len * r
                        knob = v
                        EngineHost.onGl {
                            NativeEngine.nativeSetAxis(0, v.x / r)
                            NativeEngine.nativeSetAxis(1, -v.y / r)
                        }
                    }
                    push(d.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull() ?: break
                        if (!ch.pressed) break
                        push(ch.position)
                        ch.consume()
                    }
                    knob = Offset.Zero
                    EngineHost.onGl {
                        NativeEngine.nativeSetAxis(0, 0f)
                        NativeEngine.nativeSetAxis(1, 0f)
                    }
                }
            }
    ) {
        Box(
            Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.RoundedCornerShape(100))
                .background(Forge.panel.copy(alpha = 0.55f))
                .border(1.dp, Forge.strokeHi, androidx.compose.foundation.shape.RoundedCornerShape(100))
        )
        Box(
            Modifier.align(Alignment.Center)
                .size(56.dp)
                .offset { androidx.compose.ui.unit.IntOffset(knob.x.toInt(), knob.y.toInt()) }
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(100))
                .background(Forge.accent.copy(alpha = 0.82f))
        )
        Text(
            "MOVE", color = Forge.textFaint, fontSize = 7.sp,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}



@Composable
private fun RoundAction(label: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(100))
            .background(color.copy(alpha = 0.85f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Forge.onAccent, fontSize = 16.sp, fontWeight = FontWeight.Black)
    }
}

/* ------------------------------------------------------------------ */
/* tilemap page                                                        */
/* ------------------------------------------------------------------ */
@Composable
fun TilesPage(state: EditorState, onBack: () -> Unit) {
    // 面板里点「退出」时把页面一起收回去
    androidx.compose.runtime.LaunchedEffect(state.tileMode) {
        if (!state.tileMode) onBack()
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .background(Forge.panel)
                .border(
                    1.dp, Forge.stroke,
                    androidx.compose.foundation.shape.RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
                )
                .padding(bottom = 2.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "瓦片地图", color = Forge.text,
                    fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "  ${state.mapCols}×${state.mapRows}",
                    color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono
                )
                Spacer(Modifier.weight(1f))
                BarChip("撤销", Forge.textDim) { state.undo() }
                Spacer(Modifier.width(5.dp))
                BarChip("返回", Forge.accent) { state.tileMode = false; onBack() }
            }
            Hairline()
            Box(Modifier.height(190.dp)) { TilemapPanel(state) {} }
        }
    }
}