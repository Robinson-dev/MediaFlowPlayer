package com.mediaflow.domain.repository

import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.model.ScanResult
import kotlinx.coroutines.flow.Flow

interface MediaRepository {
    fun getLocalMedia(): Flow<List<MediaItem>>
    suspend fun scanLocalLibrary(): ScanResult
}
