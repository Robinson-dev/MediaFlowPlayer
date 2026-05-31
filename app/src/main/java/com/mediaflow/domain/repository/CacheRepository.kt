package com.mediaflow.domain.repository

interface CacheRepository {
    suspend fun getCachedVideoPath(mediaId: String): String?
}
