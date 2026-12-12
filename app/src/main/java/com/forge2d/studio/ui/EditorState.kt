package com.forge2d.studio.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.forge2d.studio.art.Assets
import com.forge2d.studio.data.ProjectStore
import com.forge2d.studio.engine.EngineHost
import com.forge2d.studio.engine.NativeEngine
import org.json.JSONObject

data class NodeInfo(
    val id: Int,
    val name: String,
    val parent: Int,
    val kind: Int,
    val tag: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val rot: Float,
    val visible: Boolean,
    val z: Int,
    val tex: String,
    val script: String,
    val text: String,
    val bodyOn: Boolean,
    val bodyType: Int,
    val animMode: Int,
    val frames: Int,
    val depth: Int = 0
) {
    val kindName: String
        get() = when (kind) {
            1 -> "SPR"
            2 -> "LBL"
            3 -> "TILE"
            4 -> "PTC"
            else -> "NODE"
        }
}

/**
 * All editor state. Every mutation is pushed to the C engine through the GL
 * thread, then the scene snapshot is re-read so the UI never drifts from the
 * authoritative state living in native memory.
 */
class EditorState(
    val ctx: Context,
    val projectId: String,
    var projectName: String
) {
    var sceneJson by mutableStateOf("")
    var nodes by mutableStateOf<List<NodeInfo>>(emptyList())
    var selectedId by mutableStateOf(-1)
    var playing by mutableStateOf(false)
    var gridOn by mutableStateOf(true)
    var zoom by mutableStateOf(1f)
    var camX by mutableStateOf(0f)
    var camY by mutableStateOf(0f)
    var logs by mutableStateOf("")
    var stats by mutableStateOf(floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f))
    var scripts by mutableStateOf<Map<String, String>>(emptyMap())
    var status by mutableStateOf("BOOTING")
    var tab by mutableStateOf(1)
    var dirty by mutableStateOf(false)

    /* ---- tilemap authoring ---- */
    var tileMode by mutableStateOf(false)
    var tileTool by mutableStateOf(TILE_BRUSH)
    var tilePaint by mutableStateOf(1)
    var tileSetCols by mutableStateOf(8)
    var tileSetRows by mutableStateOf(8)
    var tileTexName by mutableStateOf("tiles")
    var mapCols by mutableStateOf(0)
    var mapRows by mutableStateOf(0)
    var mapTiles by mutableStateOf(0)
    var tileCells by mutableStateOf<IntArray>(IntArray(0))
    var tileEpoch by mutableStateOf(0)
    var tilesetBitmap by mutableStateOf<android.graphics.Bitmap?>(null)
    private val undoStack = ArrayDeque<IntArray>()
    var canUndo by mutableStateOf(false)

    companion object {
        const val TILE_BRUSH = 0
        const val TILE_RECT = 1
        const val TILE_FILL = 2
        const val TILE_PICK = 3
    }

    val selected: NodeInfo?
        get() = nodes.firstOrNull { it.id == selectedId }

    var extraScenes by mutableStateOf<Map<String, String>>(emptyMap())
    var activeScene by mutableStateOf("Main")
    var mainSceneJson: String? = null

    fun boot() {
        scripts = ProjectStore.readScripts(ctx, projectId)
        extraScenes = ProjectStore.readExtraScenes(ctx, projectId)
        val scene = ProjectStore.readScene(ctx, projectId) ?: "{}"
        mainSceneJson = scene
        EngineHost.onGl {
            for ((name, src) in scripts) {
                val idx = NativeEngine.nativeCompileScript(name, src)
                if (idx < 0) {
                    appendLog("compile failed: $name\n" + NativeEngine.nativeScriptError(idx))
                }
            }
            NativeEngine.nativeLoadScene(scene)
            for ((sname, sjson) in extraScenes) NativeEngine.nativeRegisterScene(sname, sjson)
            NativeEngine.nativeRegisterScene("Main", NativeEngine.nativeSaveScene())
            NativeEngine.nativeSetGrid(gridOn, 32f)
            NativeEngine.nativeSetEditing(true)
            NativeEngine.nativeSetPlaying(false)
            NativeEngine.nativeSetCamera(camX, camY, zoom)
        }
        status = "READY"
        refresh()
    }

    fun appendLog(s: String) {
        logs = (s + "\n" + logs).take(20000)
    }

    fun drainLogs() {
        val txt = EngineHost.onGl { NativeEngine.nativeLog() } ?: return
        if (txt.isNotBlank()) logs = (txt + logs).take(20000)
    }

    fun refreshStats() {
        val s = EngineHost.onGl { NativeEngine.nativeStats() }
        if (s != null && s.size >= 7) stats = s
    }

    fun refresh() {
        val json = EngineHost.onGl { NativeEngine.nativeSaveScene() } ?: return
        sceneJson = json
        nodes = parseNodes(json)
    }

    private fun parseNodes(json: String): List<NodeInfo> {
        val out = ArrayList<NodeInfo>()
        try {
            val root = JSONObject(json)
            val arr = root.optJSONArray("nodes") ?: return out
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val b = o.optJSONObject("body")
                val an = o.optJSONObject("anim")
                out.add(
                    NodeInfo(
                        id = o.optInt("id", i),
                        name = o.optString("name", "Node"),
                        parent = o.optInt("parent", -1),
                        kind = o.optInt("kind", 0),
                        tag = o.optString("tag", ""),
                        x = o.optDouble("x", 0.0).toFloat(),
                        y = o.optDouble("y", 0.0).toFloat(),
                        w = o.optDouble("w", 0.0).toFloat(),
                        h = o.optDouble("h", 0.0).toFloat(),
                        rot = o.optDouble("rot", 0.0).toFloat(),
                        visible = o.optBoolean("visible", true),
                        z = o.optInt("z", 0),
                        tex = o.optString("tex", ""),
                        script = o.optString("script", ""),
                        text = o.optString("text", ""),
                        bodyOn = b?.optBoolean("on", false) ?: false,
                        bodyType = b?.optInt("type", 1) ?: 1,
                        animMode = an?.optInt("mode", 0) ?: 0,
                        frames = an?.optInt("frames", 1) ?: 1
                    )
                )
            }
        } catch (t: Throwable) {
            appendLog("scene parse: ${t.message}")
        }
        // resolve hierarchy depth
        val byId = out.associateBy { it.id }
        return out.map { n ->
            var d = 0
            var p = n.parent
            var guard = 0
            while (p >= 0 && guard++ < 32) {
                p = byId[p]?.parent ?: -1
                d++
            }
            n.copy(depth = d)
        }
    }

    fun select(id: Int) {
        selectedId = id
        EngineHost.onGl { NativeEngine.nativeSelect(id) }
    }

    fun setF(key: String, v: Float) {
        val id = selectedId
        if (id < 0) return
        EngineHost.onGl { NativeEngine.nativeSetFloat(id, key, v) }
        dirty = true
        refresh()
    }

    /** recompiles every script file after an edit */
    fun reloadScripts() {
        scripts = ProjectStore.readScripts(ctx, projectId)
        EngineHost.onGl {
            for ((name, src) in scripts) {
                val idx = NativeEngine.nativeCompileScript(name, src)
                if (idx < 0) appendLog("compile failed: $name\n" + NativeEngine.nativeScriptError(idx))
            }
        }
        appendLog("[script] recompiled ${scripts.size} file(s)")
    }

    fun applyAnim(frames: Int, fps: Float, loop: Boolean, pingpong: Boolean) {
        val id = selectedId
        if (id < 0) return
        val f = frames.coerceAtLeast(1)
        EngineHost.onGl {
            NativeEngine.nativeSetAnim(id, if (f > 1) 1 else 0, f, fps, loop, pingpong, 1.0f / f)
        }
        dirty = true
        refresh()
    }

    /** applies one cell of the built-in actor sheet to the selected node */
    fun applyActorCell(cell: Int, frames: Int = 1) {
        val id = selectedId
        if (id < 0) return
        val uv = Assets.actorUv(cell)
        EngineHost.onGl {
            NativeEngine.nativeSetSprite(id, "actors", uv[0], uv[1], uv[2], uv[3], frames, if (frames > 1) 10f else 0f)
        }
        dirty = true
        refresh()
    }

    /** applies the whole texture (or a custom uploaded one) to the selected node */
    fun applyTexture(name: String, uv: FloatArray = floatArrayOf(0f, 0f, 1f, 1f)) {
        val id = selectedId
        if (id < 0) return
        EngineHost.onGl {
            NativeEngine.nativeSetSprite(id, name, uv[0], uv[1], uv[2], uv[3], 1, 0f)
        }
        dirty = true
        refresh()
    }

    fun setS(key: String, v: String) {
        val id = selectedId
        if (id < 0) return
        EngineHost.onGl { NativeEngine.nativeSetStr(id, key, v) }
        dirty = true
        refresh()
    }

    fun addNode(kind: Int, name: String) {
        val idx = EngineHost.onGl {
            val id = NativeEngine.nativeAddNode(kind, name, camX, camY)
            if (kind == 3) NativeEngine.nativeTilemapInit(id, 20, 12, 32f)
            id
        } ?: -1
        if (idx >= 0) select(idx)
        dirty = true
        refresh()
    }

    fun deleteSelected() {
        val id = selectedId
        if (id < 0) return
        EngineHost.onGl { NativeEngine.nativeDeleteNode(id) }
        selectedId = -1
        dirty = true
        refresh()
    }

    fun nudgeSelected(dx: Float, dy: Float) {
        val n = selected ?: return
        EngineHost.onGl {
            NativeEngine.nativeSetFloat(n.id, "x", n.x + dx)
            NativeEngine.nativeSetFloat(n.id, "y", n.y + dy)
        }
        dirty = true
        refresh()
    }

    fun pick(sx: Float, sy: Float): Int = EngineHost.onGl { NativeEngine.nativePick(sx, sy) } ?: -1

    fun toggleVisible(n: NodeInfo) {
        EngineHost.onGl { NativeEngine.nativeSetFloat(n.id, "visible", if (n.visible) 0f else 1f) }
        refresh()
    }

    fun setCamera(x: Float, y: Float, z: Float) {
        camX = x
        camY = y
        zoom = z
        EngineHost.onGl { NativeEngine.nativeSetCamera(x, y, z) }
    }

    fun toggleGrid() {
        gridOn = !gridOn
        EngineHost.onGl { NativeEngine.nativeSetGrid(gridOn, 32f) }
    }

    fun play() {
        if (playing) return
        playing = true
        val sceneJsonNow = EngineHost.onGl { NativeEngine.nativeSaveScene() } ?: sceneJson
        EngineHost.onGl {
            NativeEngine.nativeRegisterScene("Main", sceneJsonNow)
            NativeEngine.nativeSetEditing(false)
            NativeEngine.nativeSetPlaying(true)
            val player = parseNodes(sceneJsonNow).firstOrNull { it.tag == "player" }
            NativeEngine.nativeSetCamTarget(player?.id ?: -1)
            NativeEngine.nativeTimeScale(1f)
            NativeEngine.nativeFade(0.30f)
        }
    }

    fun stop() {
        if (!playing) return
        playing = false
        EngineHost.onGl {
            NativeEngine.nativeSetPlaying(false)
            NativeEngine.nativeSetCamTarget(-1)
            NativeEngine.nativeRestart()
            NativeEngine.nativeTimeScale(1f)
            NativeEngine.nativeSetEditing(true)
        }
        refresh()
    }

    /* ------------------------------------------------------------------ */
    /* tilemap                                                             */
    /* ------------------------------------------------------------------ */
    fun tileNode(): NodeInfo? = nodes.firstOrNull { it.kind == 3 }

    fun enterTileMode() {
        var n = tileNode()
        if (n == null) {
            addNode(3, "Tilemap")
            n = tileNode()
        }
        if (n != null) {
            selectedId = n.id
            EngineHost.onGl { NativeEngine.nativeSelect(n.id) }
            tileMode = true
            tab = 1
            if (tilesetBitmap == null || tileTexName == "tiles") {
                tilesetBitmap = com.forge2d.studio.art.Assets.builtinTiles()
            }
            refreshTileInfo()
        }
    }

    fun screenToWorld(sx: Float, sy: Float): FloatArray? =
        EngineHost.onGl { NativeEngine.nativeScreenToWorld(sx, sy) }

    fun cellOf(wx: Float, wy: Float): IntArray? {
        val n = tileNode() ?: return null
        return EngineHost.onGl { NativeEngine.nativeTileWorldToCell(n.id, wx, wy) }
    }

    fun refreshTileInfo() {
        val n = tileNode() ?: return
        val info = EngineHost.onGl { NativeEngine.nativeTileInfo(n.id) }
        if (info != null && info.size >= 5) {
            mapCols = info[0]
            mapRows = info[1]
            tileSetCols = if (info[3] > 0) info[3] else 8
            tileSetRows = if (info[4] > 0) info[4] else 8
        }
        val cells = EngineHost.onGl { NativeEngine.nativeTileCells(n.id) }
        if (cells != null) {
            tileCells = cells
            mapTiles = cells.count { it != 0 }
            tileEpoch++
        }
    }

    private fun snapshot() {
        undoStack.addLast(tileCells.copyOf())
        while (undoStack.size > 24) undoStack.removeFirst()
        canUndo = undoStack.isNotEmpty()
    }

    fun undo() {
        val n = tileNode() ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        canUndo = undoStack.isNotEmpty()
        EngineHost.onGl { NativeEngine.nativeTileSetCells(n.id, prev) }
        refreshTileInfo()
    }

    /** paints one cell from world coordinates; returns the cell that was touched */
    fun paintAt(wx: Float, wy: Float, first: Boolean) {
        val n = tileNode() ?: return
        val cell = EngineHost.onGl { NativeEngine.nativeTileWorldToCell(n.id, wx, wy) } ?: return
        if (cell.size < 2) return
        val c = cell[0]
        val r = cell[1]
        if (c < 0 || r < 0 || c >= mapCols || r >= mapRows) return
        if (first) snapshot()
        when (tileTool) {
            TILE_FILL -> {
                val cur = EngineHost.onGl { NativeEngine.nativeTileGet(n.id, c, r) } ?: 0
                EngineHost.onGl { NativeEngine.nativeTileFill(n.id, c, r, tilePaint, cur) }
                refreshTileInfo()
            }
            TILE_RECT -> {
                /* handled on release, this only tracks the anchor */
            }
            TILE_PICK -> {
                val v = EngineHost.onGl { NativeEngine.nativeTileGet(n.id, c, r) } ?: 0
                if (v > 0) tilePaint = v
            }
            else -> {
                EngineHost.onGl { NativeEngine.nativePaintWorld(n.id, wx, wy, tilePaint) }
                tileEpoch++
            }
        }
    }

    fun rectCommit(c0: Int, r0: Int, c1: Int, r1: Int) {
        val n = tileNode() ?: return
        snapshot()
        EngineHost.onGl { NativeEngine.nativeTileRect(n.id, c0, r0, c1, r1, tilePaint) }
        refreshTileInfo()
    }

    fun resizeMap(cols: Int, rows: Int) {
        val n = tileNode() ?: return
        snapshot()
        EngineHost.onGl { NativeEngine.nativeTileResize(n.id, cols, rows) }
        refreshTileInfo()
        refresh()
    }

    fun clearMap() {
        val n = tileNode() ?: return
        snapshot()
        EngineHost.onGl { NativeEngine.nativeTileRect(n.id, 0, 0, mapCols - 1, mapRows - 1, 0) }
        refreshTileInfo()
    }

    fun importTileset(bitmap: android.graphics.Bitmap, tilePx: Int) {
        val n = tileNode() ?: return
        val w = bitmap.width
        val h = bitmap.height
        val setCols = (w / tilePx).coerceAtLeast(1)
        val setRows = (h / tilePx).coerceAtLeast(1)
        val name = "user_" + System.currentTimeMillis().toString(36)
        EngineHost.onGl {
            com.forge2d.studio.art.Assets.uploadBitmap(name, bitmap)
            NativeEngine.nativeTileSetup(n.id, name, tilePx, setCols, setRows)
        }
        tileTexName = name
        tilesetBitmap = bitmap
        tileSetCols = setCols
        tileSetRows = setRows
        tilePaint = 1
        refreshTileInfo()
        refresh()
        appendLog("[tileset] 导入 $name  ${setCols}x$setRows 格 @ ${tilePx}px")
    }

    fun newMapFromTileset(cols: Int, rows: Int, tilePx: Int) {
        val n = tileNode() ?: return
        snapshot()
        EngineHost.onGl {
            NativeEngine.nativeTileResize(n.id, cols, rows)
            NativeEngine.nativeTileSetup(n.id, tileTexName, tilePx, tileSetCols, tileSetRows)
        }
        refreshTileInfo()
        refresh()
    }

    /** loads another scene of the project into the editor */
    fun switchScene(name: String) {
        if (name == activeScene) return
        val target = if (name == "Main") mainSceneJson else extraScenes[name]
        if (target == null) return
        saveToDisk()
        EngineHost.onGl {
            NativeEngine.nativeLoadScene(target)
            NativeEngine.nativeRegisterScene("Main", NativeEngine.nativeSaveScene())
        }
        activeScene = name
        tileMode = false
        refresh()
        refreshTileInfo()
        appendLog("[scene] switched to $name")
    }

    fun saveToDisk() {
        val json = EngineHost.onGl { NativeEngine.nativeSaveScene() } ?: sceneJson
        if (activeScene == "Main") {
            mainSceneJson = json
            ProjectStore.writeScene(ctx, projectId, json)
        } else {
            ProjectStore.writeExtraScene(ctx, projectId, activeScene, json)
        }
        ProjectStore.touch(ctx, projectId, nodes.size)
        dirty = false
        status = "SAVED"
    }

    fun saveScript(name: String, src: String) {
        ProjectStore.writeScript(ctx, projectId, name, src)
        scripts = ProjectStore.readScripts(ctx, projectId)
        val idx = EngineHost.onGl { NativeEngine.nativeCompileScript(name, src) }
        if (idx != null && idx < 0) {
            val err = EngineHost.onGl { NativeEngine.nativeScriptError(idx) } ?: ""
            status = "SCRIPT ERROR"
            appendLog("[$name] $err")
        } else {
            status = "SCRIPT OK"
            appendLog("[$name] compiled")
        }
    }

    fun newScript(name: String) {
        val file = if (name.endsWith(".fgs")) name else "$name.fgs"
        val stub = """
            # $file
            on start {
              log("$file online")
            }

            on update(dt) {

            }
        """.trimIndent()
        saveScript(file, stub)
    }
}