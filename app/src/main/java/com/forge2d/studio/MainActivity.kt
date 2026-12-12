package com.forge2d.studio

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.forge2d.studio.engine.EngineHost
import com.forge2d.studio.ui.ForgeTheme
import com.forge2d.studio.ui.HomeScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        EngineHost.appContext = applicationContext
        setContent {
            ForgeTheme {
                HomeScreen(onOpen = { meta ->
                    startActivity(
                        Intent(this, EditorActivity::class.java)
                            .putExtra(EditorActivity.EXTRA_ID, meta.id)
                            .putExtra(EditorActivity.EXTRA_NAME, meta.name)
                    )
                })
            }
        }
    }
}