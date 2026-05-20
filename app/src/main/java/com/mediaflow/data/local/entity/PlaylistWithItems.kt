package com.mediaflow.data.local.entity

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation

data class PlaylistWithItems(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = PlaylistItemEntity::class,
            parentColumn = "playlist_id",
            entityColumn = "media_id",
        )
    )
    val items: List<MediaEntity>,
)
