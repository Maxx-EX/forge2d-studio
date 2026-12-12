package com.forge2d.studio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forge2d.studio.art.Assets
import com.forge2d.studio.engine.EngineHost
import com.forge2d.studio.engine.NativeEngine

/**
 * 人物动画页：左边参数，右边是引擎的实时画面（不遮住视口，改完立刻能看到跑）。
 */
@Composable
fun AnimPage(state: EditorState, onBack: () -> Unit) {
    var frames by remember { mutableStateOf(4) }
    var fps by remember { mutableStateOf(10f) }
    var loop by remember { mutableStateOf(true) }
    var pingpong by remember { mutableStateOf(false) }
    var cell by remember { mutableStateOf(-1) }
    var playing by remember { mutableStateOf(true) }

    val actors = Assets.actorsBitmap
    val target = state.selected
    val sprites = state.nodes.filter { it.kind == 1 || it.kind == 4 || it.kind == 0 }

    Row(Modifier.fillMaxSize()) {

        /* ---------------- 控制面板 ---------------- */
        Column(
            Modifier.width(330.dp).fillMaxHeight()
                .background(Forge.bg)
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("动画", color = Forge.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                BarChip("返回", Forge.textDim) { onBack() }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "选节点 → 挑图集格子 → 设帧数与速度 → 应用",
                color = Forge.textFaint, fontSize = 9.sp
            )

            Spacer(Modifier.height(12.dp))
            SectionLabel("目标节点", trailing = {
                Text(
                    target?.name ?: "未选择", color = if (target != null) Forge.accent else Forge.warn,
                    fontSize = 9.sp, maxLines = 1
                )
            })
            PanelCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(6.dp)) {
                    if (sprites.isEmpty()) {
                        Text(
                            "场景里还没有可动的节点，先回场景页 +S 加一个。",
                            color = Forge.textFaint, fontSize = 10.sp
                        )
                    }
                    sprites.take(24).forEach { n ->
                        val on = n.id == state.selectedId
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(Forge.r2)
                                .background(if (on) Forge.accentSoft else Color.Transparent)
                                .clickable {
                                    state.select(n.id)
                                    state.setCamera(n.x, n.y, 2.5f)
                                }
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                n.kindName, color = if (on) Forge.accent else Forge.textFaint,
                                fontSize = 8.sp, modifier = Modifier.width(30.dp)
                            )
                            Text(
                                n.name, color = if (on) Forge.text else Forge.textDim,
                                fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${n.frames}f", color = Forge.textFaint,
                                fontSize = 8.sp, fontFamily = Forge.mono
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            SectionLabel("图集格子", trailing = {
                Text("内置 actors 4×4", color = Forge.textFaint, fontSize = 9.sp)
            })
            PanelCard(Modifier.fillMaxWidth()) {
                var boxSize by remember { mutableStateOf(IntSize.Zero) }
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f).padding(6.dp)
                        .onSizeChanged { boxSize = it }
                ) {
                    if (actors != null) {
                        val img = remember(actors) { actors.asImageBitmap() }
                        Canvas(
                            Modifier.fillMaxSize().clip(Forge.r4).background(Forge.panelAlt)
                                .clickable { }
                        ) {
                            val cw = size.width / 4f
                            val ch = size.height / 4f
                            for (r in 0 until 4) for (c in 0 until 4) {
                                val idx = r * 4 + c
                                val srcW = img.width / 4
                                val srcH = img.height / 4
                                drawImage(
                                    image = img,
                                    srcOffset = IntOffset(c * srcW, r * srcH),
                                    srcSize = IntSize(srcW, srcH),
                                    dstOffset = IntOffset((c * cw).toInt(), (r * ch).toInt()),
                                    dstSize = IntSize(cw.toInt(), ch.toInt()),
                                    filterQuality = androidx.compose.ui.graphics.FilterQuality.None
                                )
                                if (idx == cell) {
                                    drawRect(
                                        Forge.accent, Offset(c * cw, r * ch), Size(cw, ch),
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(3f)
                                    )
                                }
                            }
                        }
                        // 点击层：按单元格尺寸换算行列
                        Box(
                            Modifier.fillMaxSize().pointerInput(boxSize) {
                                detectTapGestures { off ->
                                    if (boxSize.width == 0 || boxSize.height == 0) return@detectTapGestures
                                    val c = (off.x / (boxSize.width / 4f)).toInt().coerceIn(0, 3)
                                    val r = (off.y / (boxSize.height / 4f)).toInt().coerceIn(0, 3)
                                    cell = r * 4 + c
                                    val id = state.selectedId
                                    if (id >= 0) {
                                        state.applyActorCell(cell, frames)
                                        state.applyAnim(frames, fps, loop, pingpong)
                                        state.select(id)
                                    }
                                }
                            }
                        )
                    } else {
                        Text("图集未就绪", color = Forge.textFaint, fontSize = 10.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            SectionLabel("参数")
            PanelCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    SliderRow("帧数", frames.toFloat(), 1f, 8f, "${frames}f") {
                        frames = it.toInt()
                        if (cell >= 0) {
                            state.applyActorCell(cell, frames)
                            state.applyAnim(frames, fps, loop, pingpong)
                        }
                    }
                    SliderRow("速度", fps, 2f, 30f, "${fps.toInt()} fps") {
                        fps = it
                        state.applyAnim(frames, fps, loop, pingpong)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ToggleChip("循环", loop) {
                            loop = it
                            state.applyAnim(frames, fps, loop, pingpong)
                        }
                        Spacer(Modifier.width(6.dp))
                        ToggleChip("乒乓", pingpong) {
                            pingpong = it
                            state.applyAnim(frames, fps, loop, pingpong)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccentButton("应用到节点") {
                    if (cell >= 0) state.applyActorCell(cell, frames)
                    state.applyAnim(frames, fps, loop, pingpong)
                    state.appendLog("[anim] ${target?.name} ${frames}f @${fps.toInt()}fps")
                }
                Box(
                    Modifier.clip(Forge.r6).background(Forge.panel)
                        .border(1.dp, Forge.stroke, Forge.r6)
                        .clickable {
                            playing = !playing
                            val id = state.selectedId
                            if (id >= 0) EngineHost.onGl { NativeEngine.nativePlayAnim(id, playing) }
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Text(
                        if (playing) "暂停" else "播放",
                        color = Forge.textDim, fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        /* ---------------- 实时预览（透出引擎画面） ---------------- */
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Row(
                Modifier.align(Alignment.TopStart).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                HudChip("实时预览", Forge.accent)
                HudChip("${target?.name ?: "—"}", Forge.textDim)
                HudChip("${frames}f · ${fps.toInt()}fps", Forge.textFaint)
            }
            if (target == null) {
                Box(
                    Modifier.align(Alignment.Center)
                        .clip(Forge.r6).background(Forge.panel.copy(alpha = 0.9f))
                        .padding(14.dp)
                ) {
                    Text("左边选一个节点，画面上会直接播动画", color = Forge.textDim, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun SliderRow(label: String, v: Float, min: Float, max: Float, read: String, onSet: (Float) -> Unit) {
    Column(Modifier.padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Forge.textDim, fontSize = 10.sp)
            Spacer(Modifier.weight(1f))
            Text(read, color = Forge.accent, fontSize = 10.sp, fontFamily = Forge.mono)
        }
        Spacer(Modifier.height(3.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val steps = 8
            for (i in 0..steps) {
                val t = min + (max - min) * i / steps
                val on = kotlin.math.abs(t - v) < (max - min) / (steps * 1.8f)
                Box(
                    Modifier.weight(1f).height(16.dp)
                        .clip(Forge.r2)
                        .background(if (on) Forge.accent else Forge.panelHi)
                        .border(1.dp, if (on) Forge.accent else Forge.stroke, Forge.r2)
                        .clickable { onSet(if (i == 0) min else t) }
                )
            }
        }
    }
}

@Composable
private fun ToggleChip(label: String, on: Boolean, onSet: (Boolean) -> Unit) {
    Box(
        Modifier.clip(Forge.r4)
            .background(if (on) Forge.accentSoft else Forge.panelHi)
            .border(1.dp, if (on) Forge.accent.copy(alpha = 0.45f) else Forge.stroke, Forge.r4)
            .clickable { onSet(!on) }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            (if (on) "● " else "○ ") + label,
            color = if (on) Forge.accentDim else Forge.textDim, fontSize = 10.sp
        )
    }
}
