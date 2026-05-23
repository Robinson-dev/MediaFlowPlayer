package com.mediaflow.domain.model

data class RadioStation(
    val id: String,
    val name: String,
    val streamUrl: String,
    val faviconUrl: String?,
    val tags: List<String>,
    val country: String,
    val countryCode: String,
    val language: String?,
    val codec: String,
    val bitrate: Int,
    val isFavorite: Boolean = false,
)
