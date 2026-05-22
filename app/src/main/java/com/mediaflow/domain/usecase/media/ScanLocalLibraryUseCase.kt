package com.mediaflow.domain.usecase.media

import com.mediaflow.domain.model.ScanResult
import com.mediaflow.domain.repository.MediaRepository
import javax.inject.Inject

class ScanLocalLibraryUseCase @Inject constructor(
    private val repository: MediaRepository,
) {
    suspend operator fun invoke(): ScanResult = repository.scanLocalLibrary()
}
