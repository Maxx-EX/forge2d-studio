package com.forge2d.studio

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.forge2d.studio.engine.EngineHost
import com.forge2d.studio.ui.CodeHome
import com.forge2d.studio.ui.ForgeTheme
import com.forge2d.studio.ui.HomeScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
            .isAppearanceLightStatusBars = true
        EngineHost.appContext = applicationContext
        HighRefresh.apply(this)

        setContent {
            ForgeTheme {
                var browsing by remember {
                    mutableStateOf(com.forge2d.studio.data.ProjectStore.list(this@MainActivity).isEmpty())
                }
                if (browsing) {
                    BackHandler { browsing = false }
                    HomeScreen(onOpen = { meta -> openEditor(meta.id, meta.name, play = false) })
                } else {
                    CodeHome(
                        onRun = { meta -> openEditor(meta.id, meta.name, play = true) },
                        onProjects = { browsing = true }
                    )
                }
            }
        }
    }

    private fun openEditor(id: String, name: String, play: Boolean) {
        startActivity(
            Intent(this, EditorActivity::class.java)
                .putExtra(EditorActivity.EXTRA_ID, id)
                .putExtra(EditorActivity.EXTRA_NAME, name)
                .putExtra(EditorActivity.EXTRA_PLAY, play)
        )
    }
}

/**
 * Asks the display for its fastest mode, then pins the GL surface to it.
 * Panels with 120/144/165/240 Hz stay unlocked instead of being dragged
 * down to 60 Hz by the platform default.
 */
object HighRefresh {

    @Volatile
    var hz: Float = 60f

    fun apply(activity: Activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        try {
            val display = activity.windowManager.defaultDisplay
            val modes = display.supportedModes ?: return
            val best = modes.maxByOrNull { it.refreshRate } ?: return
            hz = best.refreshRate
            if (best.refreshRate > 60.5f) {
                val lp = activity.window.attributes
                lp.preferredDisplayModeId = best.modeId
                activity.window.attributes = lp
            }
        } catch (t: Throwable) {
            /* some OEMs throw on unknown mode ids — keep the default mode */
        }
    }

    /** Called from the GL thread once a surface exists. */
    fun pinSurface(surface: Surface?) {
        if (surface == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            surface.setFrameRate(hz, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
        } catch (t: Throwable) {
            /* not fatal */
        }
    }
}