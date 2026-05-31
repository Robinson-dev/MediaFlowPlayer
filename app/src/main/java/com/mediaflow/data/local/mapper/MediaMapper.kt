package com.mediaflow.data.local.mapper

import com.mediaflow.data.local.dao.MediaDao
import com.mediaflow.data.local.entity.MediaEntity
import com.mediaflow.data.mediastore.LocalMediaFile
import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.model.MediaType
import com.mediaflow.domain.model.Source
import java.util.UUID

fun MediaEntity.toMediaItem(): MediaItem = MediaItem(
    id            = id,
    title         = title,
    artist        = artist,
    album         = album,
    durationMs    = durationMs,
    source        = source,
    filePath      = filePath,
    driveFileId   = driveFileId,
    mimeType      = mimeType,
    sizeBytes     = sizeBytes,
    isFavorite    = isFavorite,
    lastPlayedAt  = lastPlayedAt,
    fileModifiedAt = fileModifiedAt,
    createdAt     = createdAt,
    mediaType     = runCatching { MediaType.valueOf(mediaType) }.getOrElse { MediaType.AUDIO },
)

// Para ítems nuevos detectados en MediaStore
fun LocalMediaFile.toNewEntity(): MediaEntity = MediaEntity(
    id             = UUID.randomUUID().toString(),
    title          = title,
    artist         = artist,
    album          = album,
    durationMs     = durationMs,
    source         = Source.LOCAL,
    filePath       = uri,
    driveFileId    = null,
    mimeType       = mimeType,
    sizeBytes      = sizeBytes,
    isFavorite     = false,
    lastPlayedAt   = null,
    fileModifiedAt = dateModified,
    createdAt      = System.currentTimeMillis(),
    mediaType      = MediaType.fromMimeType(mimeType).name,
)

// Para ítems ya existentes — preserva id, isFavorite, lastPlayedAt, createdAt
fun LocalMediaFile.toUpdatedEntity(existing: MediaDao.LocalFileIndex): MediaEntity = MediaEntity(
    id             = existing.id,
    title          = title,
    artist         = artist,
    album          = album,
    durationMs     = durationMs,
    source         = Source.LOCAL,
    filePath       = uri,
    driveFileId    = null,
    mimeType       = mimeType,
    sizeBytes      = sizeBytes,
    isFavorite     = existing.is_favorite,
    lastPlayedAt   = existing.last_played_at,
    fileModifiedAt = dateModified,
    createdAt      = existing.created_at,
    mediaType      = MediaType.fromMimeType(mimeType).name,
)
