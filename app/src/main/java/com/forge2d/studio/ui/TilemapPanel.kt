package com.forge2d.studio.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The tilemap page. Everything that touches cells goes straight into the
 * C tilemap (f2d_editor.c) — this file is only the palette and the numbers.
 */
@Composable
fun TilemapPanel(state: EditorState, onImport: () -> Unit) {
    val bmp = state.tilesetBitmap
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {

        SectionLabel("tilemap", trailing = {
            Text(
                "退出",
                color = Forge.warn, fontSize = 9.sp,
                modifier = Modifier.clickable { state.tileMode = false }.padding(4.dp)
            )
        })

        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ToolChip("画笔", state.tileTool == EditorState.TILE_BRUSH) { state.tileTool = EditorState.TILE_BRUSH }
            ToolChip("矩形", state.tileTool == EditorState.TILE_RECT) { state.tileTool = EditorState.TILE_RECT }
            ToolChip("填充", state.tileTool == EditorState.TILE_FILL) { state.tileTool = EditorState.TILE_FILL }
            ToolChip("吸管", state.tileTool == EditorState.TILE_PICK) { state.tileTool = EditorState.TILE_PICK }
            ToolChip("撤销", false) { state.undo() }
        }

        Spacer(Modifier.height(8.dp))
        InfoRow("地图", "${state.mapCols} × ${state.mapRows} · ${state.mapTiles} 块")
        InfoRow("图集", "${state.tileTexName}  ${state.tileSetCols}×${state.tileSetRows}")
        InfoRow("当前笔刷", if (state.tilePaint == 0) "橡皮 (0)" else "#${state.tilePaint}")

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = Forge.stroke)

        /* ---------- palette ---------- */
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("调色板", color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono)
            Spacer(Modifier.weight(1f))
            Text(
                "橡皮",
                color = if (state.tilePaint == 0) Forge.warn else Forge.textDim,
                fontSize = 9.sp,
                modifier = Modifier.clickable { state.tilePaint = 0 }.padding(4.dp)
            )
        }

        if (bmp == null) {
            Text(
                "没有图集。导入一张 PNG 图集，或使用内置瓦片。",
                color = Forge.textFaint, fontSize = 9.sp,
                modifier = Modifier.padding(12.dp)
            )
        } else {
            PaletteGrid(state, bmp)
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = Forge.stroke)

        /* ---------- map size ---------- */
        SectionLabel("画布")
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            NumStep("列", state.mapCols) { state.resizeMap(it, state.mapRows) }
            Spacer(Modifier.width(8.dp))
            NumStep("行", state.mapRows) { state.resizeMap(state.mapCols, it) }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionChip("清空") { state.clearMap() }
            ActionChip("居中") {
                val n = state.tileNode()
                if (n != null) {
                    val tile = 32f
                    state.setCamera(n.x + state.mapCols * tile / 2f, n.y + state.mapRows * tile / 2f, state.zoom)
                }
            }
            ActionChip("适应") {
                val n = state.tileNode()
                val w = state.mapCols * 32f
                if (n != null && w > 0f) {
                    val vw = com.forge2d.studio.engine.EngineHost.width.toFloat()
                    val z = (vw / w).coerceIn(0.15f, 3f)
                    state.setCamera(n.x + w / 2f, n.y + state.mapRows * 32f / 2f, z)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = Forge.stroke)
        SectionLabel("图集来源")
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionChip("导入 PNG 图集…") { onImport() }
            ActionChip("用内置 8×8 瓦片") {
                state.tileTexName = "tiles"
                state.tileSetCols = 8
                state.tileSetRows = 8
                state.tilesetBitmap = com.forge2d.studio.art.Assets.builtinTiles()
                state.newMapFromTileset(state.mapCols.coerceAtLeast(10), state.mapRows.coerceAtLeast(8), 32)
            }
            Text(
                "图集会按 32px 网格切分，索引从 1 开始；导入后可以直接在视口里刷。",
                color = Forge.textFaint, fontSize = 8.sp, lineHeight = 12.sp
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PaletteGrid(state: EditorState, bmp: Bitmap) {
    val img = bmp.asImageBitmap()
    val cols = state.tileSetCols.coerceAtLeast(1)
    val rows = state.tileSetRows.coerceAtLeast(1)
    val cellPx = bmp.width / cols
    val cellPy = bmp.height / rows
    val total = cols * rows

    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        var index = 1
        while (index <= total) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (k in 0 until 4) {
                    val i = index + k
                    if (i > total) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val sel = state.tilePaint == i
                        Box(
                            Modifier.weight(1f).aspectRatio(1f)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Forge.panelHi)
                                .border(
                                    if (sel) 2.dp else 1.dp,
                                    if (sel) Forge.accent else Forge.stroke,
                                    RoundedCornerShape(3.dp)
                                )
                                .clickable { state.tilePaint = i }
                        ) {
                            Canvas(Modifier.fillMaxSize().padding(2.dp)) {
                                drawTileSlice(img, i - 1, cols, cellPx, cellPy)
                            }
                            Text(
                                i.toString(),
                                color = if (sel) Forge.accent else Forge.textFaint,
                                fontSize = 7.sp,
                                modifier = Modifier.align(Alignment.BottomStart).padding(2.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            index += 4
        }
    }
}

private fun DrawScope.drawTileSlice(
    img: androidx.compose.ui.graphics.ImageBitmap,
    index: Int,
    setCols: Int,
    cellW: Int,
    cellH: Int
) {
    if (cellW <= 0 || cellH <= 0) return
    val sx = (index % setCols) * cellW
    val sy = (index / setCols) * cellH
    if (sx + cellW > img.width || sy + cellH > img.height) return
    val scale = minOf(size.width / cellW, size.height / cellH)
    val dw = cellW * scale
    val dh = cellH * scale
    drawImage(
        image = img,
        srcOffset = IntOffset(sx, sy),
        srcSize = IntSize(cellW, cellH),
        dstOffset = IntOffset(((size.width - dw) / 2).toInt(), ((size.height - dh) / 2).toInt()),
        dstSize = IntSize(dw.toInt(), dh.toInt()),
        filterQuality = FilterQuality.None
    )
}

@Composable
private fun ToolChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(3.dp))
            .background(if (active) Forge.accent.copy(alpha = 0.18f) else Forge.panelHi)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(label, color = if (active) Forge.accent else Forge.textDim, fontSize = 10.sp)
    }
}

@Composable
private fun ActionChip(label: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(3.dp))
            .background(Forge.panelHi)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = Forge.textDim, fontSize = 10.sp)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)) {
        Text(label, color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono, modifier = Modifier.width(56.dp))
        Text(value, color = Forge.textDim, fontSize = 9.sp, fontFamily = Forge.mono)
    }
}

@Composable
private fun NumStep(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono)
        Spacer(Modifier.width(4.dp))
        Text(
            "−", color = Forge.accent, fontSize = 12.sp,
            modifier = Modifier.clickable { onChange((value - 1).coerceAtLeast(1)) }.padding(6.dp)
        )
        Text(
            value.toString(), color = Forge.text, fontSize = 11.sp,
            fontFamily = Forge.mono, modifier = Modifier.width(30.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Text(
            "+", color = Forge.accent, fontSize = 12.sp,
            modifier = Modifier.clickable { onChange(value + 1) }.padding(6.dp)
        )
    }
}