package com.mediaflow.domain.usecase.radio

import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.model.RadioStation
import com.mediaflow.domain.model.Source
import com.mediaflow.domain.repository.PlayerRepository
import javax.inject.Inject

class PlayRadioUseCase @Inject constructor(
    private val playerRepository: PlayerRepository,
) {
    operator fun invoke(station: RadioStation) {
        playerRepository.play(station.toMediaItem())
    }

    private fun RadioStation.toMediaItem() = MediaItem(
        id = "radio:$id",
        title = name,
        artist = country.takeIf { it.isNotBlank() },
        album = buildCodecLabel(),
        durationMs = 0L,
        source = Source.RADIO,
        filePath = streamUrl,
        driveFileId = null,
        mimeType = "audio/*",
        sizeBytes = 0L,
        isFavorite = isFavorite,
        lastPlayedAt = null,
        fileModifiedAt = null,
        createdAt = System.currentTimeMillis(),
    )

    private fun RadioStation.buildCodecLabel(): String? {
        val parts = buildList {
            if (codec.isNotBlank()) add(codec)
            if (bitrate > 0) add("$bitrate kbps")
        }
        return parts.joinToString(" · ").takeIf { it.isNotBlank() }
    }
}
