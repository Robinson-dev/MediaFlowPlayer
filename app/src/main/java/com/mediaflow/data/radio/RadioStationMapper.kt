package com.mediaflow.data.radio

import com.mediaflow.domain.model.RadioStation

fun RadioStationDto.toDomain(isFavorite: Boolean = false) = RadioStation(
    id = stationUuid,
    name = name.trim(),
    streamUrl = urlResolved,
    faviconUrl = favicon.takeIf { it.isNotBlank() },
    tags = tags.split(",").map { it.trim() }.filter { it.isNotBlank() },
    country = country,
    countryCode = countryCode,
    language = language.takeIf { it.isNotBlank() },
    codec = codec.uppercase(),
    bitrate = bitrate,
    isFavorite = isFavorite,
)
