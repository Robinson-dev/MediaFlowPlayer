package com.mediaflow.domain.model

enum class MediaType {
    AUDIO, VIDEO;

    companion object {
        fun fromMimeType(mimeType: String): MediaType = when {
            mimeType.startsWith("video/") -> VIDEO
            else -> AUDIO
        }
    }
}
