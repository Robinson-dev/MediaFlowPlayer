package com.mediaflow.ui.feature.player

import android.content.pm.ActivityInfo
import android.view.OrientationEventListener
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

@Composable
fun FullscreenController(
    isFullscreen: Boolean,
    onFullscreenChange: (Boolean) -> Unit,
) {
    val context  = LocalContext.current
    val activity = context as? ComponentActivity ?: return

    // rememberUpdatedState garantiza que el listener siempre lea el valor actual,
    // evitando el bug de closure estale que causaba que portrait nunca se detectara.
    val currentIsFullscreen  = rememberUpdatedState(isFullscreen)
    val currentOnChange      = rememberUpdatedState(onFullscreenChange)

    val orientationListener = remember(context) {
        object : OrientationEventListener(context) {
            override fun onOrientationChanged(angle: Int) {
                if (angle == ORIENTATION_UNKNOWN) return
                val landscape = angle in 60..120 || angle in 240..300
                val portrait  = angle in 0..30   || angle in 150..210 || angle in 330..360
                when {
                    landscape && !currentIsFullscreen.value -> currentOnChange.value(true)
                    portrait  &&  currentIsFullscreen.value -> currentOnChange.value(false)
                }
            }
        }
    }

    LaunchedEffect(Unit) { orientationListener.enable() }
    DisposableEffect(Unit) { onDispose { orientationListener.disable() } }

    LaunchedEffect(isFullscreen) {
        val insetsController = WindowCompat.getInsetsController(
            activity.window,
            activity.window.decorView,
        )
        if (isFullscreen) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            insetsController.apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            insetsController.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
