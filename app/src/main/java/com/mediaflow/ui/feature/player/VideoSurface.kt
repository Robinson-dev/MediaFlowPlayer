package com.mediaflow.ui.feature.player

import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import com.mediaflow.core.util.FlowLog

@Composable
fun VideoSurface(
    onSurfaceAvailable: (SurfaceView) -> Unit,
    onSurfaceCleared: () -> Unit,
    aspectRatio: Float = 16f / 9f,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { context ->
            SurfaceView(context).also { surfaceView ->
                onSurfaceAvailable(surfaceView)
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .background(Color.Black),
    )

    DisposableEffect(Unit) {
        onDispose {
            FlowLog.d("MediaFlow.Video", "VIDEO_SURFACE_DISPOSED")
            onSurfaceCleared()
        }
    }
}
