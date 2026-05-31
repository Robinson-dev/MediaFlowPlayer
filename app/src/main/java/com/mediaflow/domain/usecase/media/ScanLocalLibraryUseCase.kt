package com.mediaflow.domain.usecase.media

import com.mediaflow.core.util.FlowLog
import com.mediaflow.domain.model.ScanResult
import com.mediaflow.domain.repository.MediaRepository
import javax.inject.Inject

class ScanLocalLibraryUseCase @Inject constructor(
    private val repository: MediaRepository,
) {
    suspend operator fun invoke(): ScanResult {
        FlowLog.d(TAG, "VIDEO_SCAN_START")
        val start  = System.currentTimeMillis()
        val result = repository.scanLocalLibrary()
        val ms     = System.currentTimeMillis() - start
        FlowLog.d(TAG, "VIDEO_SCAN_COMPLETE: added=${result.added}, updated=${result.updated}, deleted=${result.deleted}, durationMs=$ms")
        return result
    }

    companion object {
        private const val TAG = "MediaFlow.Video"
    }
}
