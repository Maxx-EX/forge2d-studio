package com.forge2d.studio.engine

import java.nio.ByteBuffer

/**
 * Thin, hand written JNI surface. Every symbol here maps 1:1 to a
 * function in f2d_jni.c — no code generators, no wrappers.
 */
object NativeEngine {

    init {
        System.loadLibrary("forge2d")
    }

    /* ---- lifecycle ---- */
    external fun nativeInit(w: Int, h: Int): Boolean
    external fun nativeResize(w: Int, h: Int)
    external fun nativeFrame(dt: Float)
    external fun nativeShutdown()
    external fun nativeStats(): FloatArray
    external fun nativeLog(): String
    external fun nativeClearLog()
    external fun nativeVersion(): String

    /* ---- scene ---- */
    external fun nativeNewScene(name: String)
    external fun nativeLoadScene(json: String)
    external fun nativeSaveScene(): String
    external fun nativeSetSceneFloat(key: String, v: Float)
    external fun nativeRegisterScene(name: String, json: String)
    external fun nativeRestart()
    external fun nativeGotoScene(name: String)

    /* ---- nodes ---- */
    external fun nativeAddNode(kind: Int, name: String, x: Float, y: Float): Int
    external fun nativeDeleteNode(id: Int)
    external fun nativeRenameNode(id: Int, name: String)
    external fun nativeSetParent(id: Int, parent: Int)
    external fun nativeSetFloat(id: Int, key: String, v: Float)
    external fun nativeSetStr(id: Int, key: String, value: String)
    external fun nativePick(sx: Float, sy: Float): Int
    external fun nativeScreenToWorld(sx: Float, sy: Float): FloatArray
    external fun nativeWorldToScreen(wx: Float, wy: Float): FloatArray
    external fun nativeTilemapInit(id: Int, cols: Int, rows: Int, tile: Float)
    external fun nativeTileSet(id: Int, index: Int, value: Int)

    /* ---- editor services (C side) ---- */
    external fun nativeHighlight(src: String): IntArray?
    external fun nativeComplete(src: String, caret: Int, kindOut: IntArray): Array<String>?
    external fun nativeTilePaint(id: Int, col: Int, row: Int, tile: Int): Int
    external fun nativePaintWorld(id: Int, wx: Float, wy: Float, tile: Int): Int

    /* 3.2 runtime knobs */
    external fun nativeTimeScale(v: Float)
    external fun nativeGetTimeScale(): Float
    external fun nativeCamBounds(x: Float, y: Float, w: Float, h: Float)
    external fun nativeCamFree()
    external fun nativeFade(dur: Float)

    external fun nativeSetAnim(
        id: Int, mode: Int, frames: Int, fps: Float,
        loop: Boolean, pingpong: Boolean, frameW: Float
    )

    external fun nativePlayAnim(id: Int, play: Boolean)

    /** assigns a sprite slice (uv in 0..1) and optional strip animation */
    external fun nativeSetSprite(
        id: Int, tex: String,
        u: Float, v: Float, w: Float, h: Float,
        frames: Int, fps: Float
    )
    external fun nativeTileGet(id: Int, col: Int, row: Int): Int
    external fun nativeTileFill(id: Int, col: Int, row: Int, tile: Int, replace: Int): Int
    external fun nativeTileRect(id: Int, c0: Int, r0: Int, c1: Int, r1: Int, tile: Int): Int
    external fun nativeTileResize(id: Int, cols: Int, rows: Int): Int
    external fun nativeTileInfo(id: Int): IntArray?
    external fun nativeTileCells(id: Int): IntArray?
    external fun nativeTileSetCells(id: Int, cells: IntArray): Int
    external fun nativeTileSetup(id: Int, texName: String, tilePx: Int, setCols: Int, setRows: Int)
    external fun nativeTileWorldToCell(id: Int, wx: Float, wy: Float): IntArray?
    external fun nativeBurst(id: Int)

    /* ---- assets ---- */
    external fun nativeUploadTexture(name: String, buf: ByteBuffer, w: Int, h: Int): Int
    external fun nativeRegisterSound(name: String, buf: ByteBuffer, frames: Int, rate: Int): IntArray
    external fun nativePlaySound(name: String)

    /* ---- scripts ---- */
    external fun nativeCompileScript(name: String, src: String): Int
    external fun nativeScriptError(idx: Int): String

    /* ---- runtime ---- */
    external fun nativeSetPlaying(playing: Boolean)
    external fun nativeSetEditing(editing: Boolean)
    external fun nativeSetGrid(on: Boolean, size: Float)
    external fun nativeSetCamera(x: Float, y: Float, zoom: Float)
    external fun nativeSetCamTarget(id: Int)
    external fun nativeSelect(id: Int)
    external fun nativeSetAxis(idx: Int, v: Float)
    external fun nativeAction(name: String, down: Boolean)
    external fun nativeTouch(phase: Int, sx: Float, sy: Float)
}