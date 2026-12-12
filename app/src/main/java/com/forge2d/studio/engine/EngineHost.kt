package com.forge2d.studio.engine

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.SurfaceHolder
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import com.forge2d.studio.art.Assets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Bridges the Android world (a GLSurfaceView + Compose) to the C engine.
 * Every native scene mutation is funnelled onto the GL thread so the
 * editor UI can never race the render loop.
 */
object EngineHost {

    @Volatile
    var glThread: Thread? = null

    @Volatile
    var width: Int = 1

    @Volatile
    var height: Int = 1

    @Volatile
    var appContext: Context? = null

    val ready = androidx.compose.runtime.mutableStateOf(false)

    @Volatile
    private var view: EngineView? = null

    @Volatile
    private var assetsLoaded = false

    @Volatile
    var pendingScene: String? = null

    fun attach(v: EngineView) {
        view = v
    }

    fun detach(v: EngineView) {
        if (view === v) {
            view = null
            ready.value = false
            assetsLoaded = false
        }
    }

    /** Runs [block] on the GL thread, blocking the caller until it finishes. */
    fun <T> onGl(block: () -> T): T? {
        if (Thread.currentThread() === glThread) return block()
        if (!ready.value) return null
        val v = view ?: return null
        var out: T? = null
        val latch = CountDownLatch(1)
        v.queueEvent {
            try {
                out = block()
            } catch (t: Throwable) {
                Log.e("Forge2D", "gl task failed", t)
            } finally {
                latch.countDown()
            }
        }
        if (!latch.await(3, TimeUnit.SECONDS)) return null
        return out
    }

    /** Called from ForgeRenderer.onSurfaceCreated — GL thread only. */
    fun bootOnGlThread(w: Int, h: Int) {
        glThread = Thread.currentThread()
        NativeEngine.nativeInit(w, h)
        if (!assetsLoaded) {
            try {
                Assets.uploadAll()
                assetsLoaded = true
            } catch (t: Throwable) {
                Log.e("Forge2D", "asset upload failed", t)
            }
        }
        ready.value = true
        val json = pendingScene
        if (json != null) {
            NativeEngine.nativeLoadScene(json)
            pendingScene = null
        }
        Log.i("Forge2D", "engine ready ${NativeEngine.nativeVersion()}")
    }
}

class EngineView(context: Context) : GLSurfaceView(context) {

    private val forgeRenderer = ForgeRenderer()

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        preserveEGLContextOnPause = true
        setRenderer(forgeRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        EngineHost.attach(this)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(h: SurfaceHolder) {
                    com.forge2d.studio.HighRefresh.pinSurface(h.surface)
                }
                override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, ht: Int) {
                    com.forge2d.studio.HighRefresh.pinSurface(h.surface)
                }
                override fun surfaceDestroyed(h: SurfaceHolder) = Unit
            })
        }
    }

    override fun onDetachedFromWindow() {
        EngineHost.detach(this)
        super.onDetachedFromWindow()
    }
}

class ForgeRenderer : GLSurfaceView.Renderer {

    private var lastNanos = 0L

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        lastNanos = 0L
        EngineHost.bootOnGlThread(EngineHost.width, EngineHost.height)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        EngineHost.width = if (width > 0) width else 1
        EngineHost.height = if (height > 0) height else 1
        NativeEngine.nativeResize(EngineHost.width, EngineHost.height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        var dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1_000_000_000.0).toFloat()
        lastNanos = now
        if (dt <= 0f || dt > 0.1f) dt = 0.016f
        NativeEngine.nativeFrame(dt)
    }
}