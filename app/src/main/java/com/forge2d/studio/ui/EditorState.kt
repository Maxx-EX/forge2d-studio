package com.forge2d.studio.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

    val selected: NodeInfo?
        get() = nodes.firstOrNull { it.id == selectedId }

    fun boot() {
        scripts = ProjectStore.readScripts(ctx, projectId)
        val scene = ProjectStore.readScene(ctx, projectId) ?: "{}"
        EngineHost.onGl {
            for ((name, src) in scripts) {
                val idx = NativeEngine.nativeCompileScript(name, src)
                if (idx < 0) {
                    appendLog("compile failed: $name\n" + NativeEngine.nativeScriptError(idx))
                }
            }
            NativeEngine.nativeLoadScene(scene)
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
        }
    }

    fun stop() {
        if (!playing) return
        playing = false
        EngineHost.onGl {
            NativeEngine.nativeSetPlaying(false)
            NativeEngine.nativeSetCamTarget(-1)
            NativeEngine.nativeRestart()
            NativeEngine.nativeSetEditing(true)
        }
        refresh()
    }

    fun saveToDisk() {
        val json = EngineHost.onGl { NativeEngine.nativeSaveScene() } ?: sceneJson
        ProjectStore.writeScene(ctx, projectId, json)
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