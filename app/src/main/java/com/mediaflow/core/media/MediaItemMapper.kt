package com.mediaflow.core.media

import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.mediaflow.domain.model.RepeatMode
import androidx.media3.common.MediaItem as ExoMediaItem
import com.mediaflow.domain.model.MediaItem as DomainMediaItem

fun DomainMediaItem.toExoMediaItem(): ExoMediaItem = ExoMediaItem.Builder()
    .setMediaId(id)
    .setUri(filePath)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .build()
    )
    .build()

fun Int.toDomainRepeatMode(): RepeatMode = when (this) {
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    else -> RepeatMode.OFF
}

fun RepeatMode.toExoRepeatMode(): Int = when (this) {
    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
}
