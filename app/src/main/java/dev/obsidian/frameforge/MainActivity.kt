package dev.obsidian.frameforge

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.obsidian.frameforge.ui.dashboard.DashboardViewModel
import dev.obsidian.frameforge.ui.onboarding.GameZRoot
import dev.obsidian.frameforge.ui.theme.GameZTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        Log.i(TAG, "onCreate")
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val application = application as FrameForgeApp
        setContent {
            GameZTheme {
                val dashboardViewModel: DashboardViewModel = viewModel(
                    factory = DashboardViewModel.Factory(application)
                )
                LaunchedEffect(Unit) {
                    withFrameNanos { }
                    dashboardViewModel.checkForUpdates()
                }
                GameZRoot(dashboardViewModel)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Log.i(TAG, "onConfigurationChanged orientation=${newConfig.orientation}")
    }

    companion object {
        private const val TAG = "GameZ"
    }
}
