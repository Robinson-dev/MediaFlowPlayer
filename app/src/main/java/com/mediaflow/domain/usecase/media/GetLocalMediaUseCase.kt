package com.mediaflow.domain.usecase.media

import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.repository.MediaRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetLocalMediaUseCase @Inject constructor(
    private val repository: MediaRepository,
) {
    operator fun invoke(): Flow<List<MediaItem>> = repository.getLocalMedia()
}
