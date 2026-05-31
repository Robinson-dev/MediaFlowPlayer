package com.mediaflow.domain.repository

import com.mediaflow.domain.model.DownloadProgress
import com.mediaflow.domain.model.MediaItem
import kotlinx.coroutines.flow.Flow

interface DriveRepository {
    fun downloadVideoToCache(item: MediaItem): Flow<DownloadProgress>
}
