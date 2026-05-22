package com.mediaflow.domain.usecase.player

import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.repository.PlayerRepository
import javax.inject.Inject

class PlayMediaUseCase @Inject constructor(
    private val repository: PlayerRepository,
) {
    operator fun invoke(mediaItem: MediaItem, queue: List<MediaItem> = listOf(mediaItem)) {
        val startIndex = queue.indexOf(mediaItem).coerceAtLeast(0)
        repository.setQueue(queue, startIndex)
    }
}
