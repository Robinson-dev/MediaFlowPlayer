package com.mediaflow.domain.usecase.video

import com.mediaflow.domain.model.DownloadProgress
import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.model.PrepareVideoResult
import com.mediaflow.domain.model.Source
import com.mediaflow.domain.repository.CacheRepository
import com.mediaflow.domain.repository.DriveRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

class PrepareVideoUseCase @Inject constructor(
    private val cacheRepository: CacheRepository,
    private val driveRepository: DriveRepository,
) {
    operator fun invoke(item: MediaItem): Flow<PrepareVideoResult> = when (item.source) {
        Source.LOCAL -> flowOf(PrepareVideoResult.Ready(requireNotNull(item.filePath)))
        Source.RADIO -> flowOf(PrepareVideoResult.Error("Radio no soporta video"))
        Source.DRIVE -> flow {
            val cachedPath = cacheRepository.getCachedVideoPath(item.id)
            if (cachedPath != null) {
                emit(PrepareVideoResult.Ready(cachedPath))
                return@flow
            }
            driveRepository.downloadVideoToCache(item).collect { progress ->
                when (progress) {
                    is DownloadProgress.InProgress ->
                        emit(PrepareVideoResult.Downloading(progress.fraction))
                    is DownloadProgress.Complete ->
                        emit(PrepareVideoResult.Ready(progress.localPath))
                    is DownloadProgress.Error ->
                        emit(PrepareVideoResult.Error(progress.message))
                }
            }
        }
    }
}
