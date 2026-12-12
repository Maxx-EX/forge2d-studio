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
    external fun nativeTilemapInit(id: Int, cols: Int, rows: Int, tile: Float)
    external fun nativeTileSet(id: Int, index: Int, value: Int)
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