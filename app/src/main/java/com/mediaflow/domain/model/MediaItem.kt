package com.mediaflow.domain.model

data class MediaItem(
    val id: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    val source: Source,
    val filePath: String?,
    val driveFileId: String?,
    val mimeType: String,
    val sizeBytes: Long,
    val isFavorite: Boolean = false,
    val lastPlayedAt: Long?,
    val fileModifiedAt: Long?,
    val createdAt: Long,
    val mediaType: MediaType = MediaType.AUDIO,
)
