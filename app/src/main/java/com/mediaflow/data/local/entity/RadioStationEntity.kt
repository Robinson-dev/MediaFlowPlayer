package com.mediaflow.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.mediaflow.domain.model.RadioStation

@Entity(tableName = "radio_stations")
data class RadioStationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val streamUrl: String,
    val faviconUrl: String?,
    val tags: String,
    val country: String,
    val countryCode: String,
    val language: String?,
    val codec: String,
    val bitrate: Int,
    val addedAt: Long = System.currentTimeMillis(),
)

fun RadioStationEntity.toDomain() = RadioStation(
    id = id,
    name = name,
    streamUrl = streamUrl,
    faviconUrl = faviconUrl,
    tags = tags.split(",").map { it.trim() }.filter { it.isNotBlank() },
    country = country,
    countryCode = countryCode,
    language = language,
    codec = codec,
    bitrate = bitrate,
    isFavorite = true,
)

fun RadioStation.toEntity() = RadioStationEntity(
    id = id,
    name = name,
    streamUrl = streamUrl,
    faviconUrl = faviconUrl,
    tags = tags.joinToString(","),
    country = country,
    countryCode = countryCode,
    language = language,
    codec = codec,
    bitrate = bitrate,
)
