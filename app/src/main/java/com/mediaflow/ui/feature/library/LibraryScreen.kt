package com.mediaflow.ui.feature.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

@Composable
fun LibraryScreen(showLocalTab: Boolean) {
    // Placeholder — implementado en Fase 2
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (showLocalTab) "Biblioteca — Local · Drive · Playlists" else "Biblioteca — Drive · Playlists",
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
