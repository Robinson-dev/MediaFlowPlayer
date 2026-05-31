package com.mediaflow.data.cache

import android.content.Context
import androidx.hilt.work.HiltWorker
import com.mediaflow.core.util.FlowLog
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class VideoCacheSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val cacheDataSource: CacheDataSource,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val mediaId       = inputData.getString(KEY_MEDIA_ID) ?: return Result.failure()
        val requiredBytes = inputData.getLong(KEY_REQUIRED_BYTES, 0L)
        val limitBytes    = inputData.getLong(KEY_LIMIT_BYTES, CacheDataSource.DEFAULT_VIDEO_LIMIT_BYTES)

        val usedBytes = cacheDataSource.getVideoCacheSize()
        FlowLog.d(TAG, "VIDEO_CACHE_CHECK: mediaId=$mediaId, required=${requiredBytes}B, used=${usedBytes}B, limit=${limitBytes}B")

        cacheDataSource.evictVideoIfNeeded(requiredBytes, limitBytes)
        return Result.success()
    }

    companion object {
        const val KEY_MEDIA_ID       = "media_id"
        const val KEY_REQUIRED_BYTES = "required_bytes"
        const val KEY_LIMIT_BYTES    = "limit_bytes"
        private const val TAG        = "MediaFlow.VideoCache"
    }
}
