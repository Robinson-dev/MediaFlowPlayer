package com.mediaflow.data.cache

import com.mediaflow.core.util.FlowLog
import com.mediaflow.data.local.dao.CacheDao
import com.mediaflow.data.local.entity.CacheEntry
import com.mediaflow.domain.repository.CacheRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CacheDataSource @Inject constructor(
    private val cacheDao: CacheDao,
) : CacheRepository {

    override suspend fun getCachedVideoPath(mediaId: String): String? = withContext(Dispatchers.IO) {
        cacheDao.getByMediaId(mediaId)
            ?.takeIf { it.cacheType == "VIDEO" }
            ?.localPath
    }

    suspend fun registerVideoCache(mediaId: String, localPath: String, sizeBytes: Long) {
        withContext(Dispatchers.IO) {
            cacheDao.insert(
                CacheEntry(
                    mediaId      = mediaId,
                    localPath    = localPath,
                    downloadedAt = System.currentTimeMillis(),
                    expiresAt    = System.currentTimeMillis() + VIDEO_CACHE_TTL_MS,
                    sizeBytes    = sizeBytes,
                    cacheType    = "VIDEO",
                )
            )
        }
    }

    suspend fun getAudioCacheSize(): Long = withContext(Dispatchers.IO) {
        cacheDao.getTotalSizeByType("AUDIO")
    }

    suspend fun getVideoCacheSize(): Long = withContext(Dispatchers.IO) {
        cacheDao.getTotalSizeByType("VIDEO")
    }

    suspend fun evictVideoIfNeeded(requiredBytes: Long, limitBytes: Long) {
        withContext(Dispatchers.IO) {
            var used = cacheDao.getTotalSizeByType("VIDEO")
            while (used + requiredBytes > limitBytes) {
                val oldest = cacheDao.getOldestVideoCacheEntry() ?: break
                FlowLog.d(
                    "MediaFlow.VideoCache",
                    "VIDEO_CACHE_EVICT: evicting mediaId=${oldest.mediaId}, freed=${oldest.sizeBytes}B"
                )
                java.io.File(oldest.localPath).delete()
                cacheDao.deleteByMediaId(oldest.mediaId)
                used -= oldest.sizeBytes
            }
        }
    }

    companion object {
        const val VIDEO_CACHE_TTL_MS = 30L * 24 * 60 * 60 * 1000
        const val DEFAULT_AUDIO_LIMIT_BYTES = 524_288_000L   // 500 MB
        const val DEFAULT_VIDEO_LIMIT_BYTES = 1_610_612_736L // 1.5 GB
    }
}
