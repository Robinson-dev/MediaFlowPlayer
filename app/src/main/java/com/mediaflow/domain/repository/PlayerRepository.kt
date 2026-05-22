package com.mediaflow.domain.repository

import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.model.PlayerState
import kotlinx.coroutines.flow.StateFlow

interface PlayerRepository {
    val playerState: StateFlow<PlayerState>
    fun play(mediaItem: MediaItem)
    fun setQueue(items: List<MediaItem>, startIndex: Int)
    fun pause()
    fun resume()
    fun seekTo(positionMs: Long)
    fun skipNext()
    fun skipPrevious()
    fun toggleRepeat()
    fun toggleShuffle()
}
