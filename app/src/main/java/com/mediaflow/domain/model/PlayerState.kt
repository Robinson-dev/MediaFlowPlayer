package com.mediaflow.domain.model

data class PlayerState(
    val isPlaying: Boolean = false,
    val currentItem: MediaItem? = null,
    val queue: List<MediaItem> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPercent: Int = 0,
    val playbackSpeed: Float = 1f,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val videoSize: VideoSize? = null,
    val isFullscreen: Boolean = false,
    val downloadProgress: Float? = null,
)
