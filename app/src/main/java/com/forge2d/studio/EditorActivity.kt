package com.forge2d.studio

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.forge2d.studio.engine.EngineHost
import com.forge2d.studio.ui.StudioScreen
import com.forge2d.studio.ui.EditorState
import com.forge2d.studio.ui.ForgeTheme
import kotlinx.coroutines.delay

class EditorActivity : ComponentActivity() {

    companion object {
        const val EXTRA_ID = "projectId"
        const val EXTRA_NAME = "projectName"
        const val EXTRA_PLAY = "autoPlay"
    }

    private var state: EditorState? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        EngineHost.appContext = applicationContext
        HighRefresh.apply(this)

        val id = intent.getStringExtra(EXTRA_ID) ?: "local"
        val name = intent.getStringExtra(EXTRA_NAME) ?: "Project"
        val st = EditorState(applicationContext, id, name)
        state = st

        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = true
        hideSystemBars()

        setContent {
            ForgeTheme {
                StudioScreen(state = st, onExit = {
                    st.saveToDisk()
                    finish()
                })
                BackHandler {
                    st.saveToDisk()
                    finish()
                }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    var guard = 0
                    while (!EngineHost.ready.value && guard < 200) {
                        delay(50)
                        guard++
                    }
                    st.boot()
                    if (intent.getBooleanExtra(EXTRA_PLAY, false)) st.play()
                }
            }
        }
    }

    private fun hideSystemBars() {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onPause() {
        super.onPause()
        state?.saveToDisk()
    }

    override fun onDestroy() {
        super.onDestroy()
        state = null
    }
}