package com.mediaflow.data.cache

import com.google.common.truth.Truth.assertThat
import com.mediaflow.data.local.dao.CacheDao
import com.mediaflow.data.local.entity.CacheEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class CacheDataSourceTest {

    private lateinit var fakeDao: FakeCacheDao
    private lateinit var dataSource: CacheDataSource

    @Before
    fun setup() {
        fakeDao = FakeCacheDao()
        dataSource = CacheDataSource(fakeDao)
    }

    @Test
    fun `getCachedVideoPath retorna null cuando no hay entrada`() = runTest {
        assertThat(dataSource.getCachedVideoPath("missing")).isNull()
    }

    @Test
    fun `getCachedVideoPath retorna null para entrada de tipo AUDIO`() = runTest {
        fakeDao.insert(buildEntry("a1", "AUDIO", "/cache/audio.mp3"))
        assertThat(dataSource.getCachedVideoPath("a1")).isNull()
    }

    @Test
    fun `getCachedVideoPath retorna ruta para entrada de tipo VIDEO`() = runTest {
        fakeDao.insert(buildEntry("v1", "VIDEO", "/cache/v1.mp4"))
        assertThat(dataSource.getCachedVideoPath("v1")).isEqualTo("/cache/v1.mp4")
    }

    @Test
    fun `registerVideoCache inserta entrada con cacheType VIDEO`() = runTest {
        dataSource.registerVideoCache("v2", "/cache/v2.mp4", 100_000L)
        val entry = fakeDao.getByMediaId("v2")
        assertThat(entry).isNotNull()
        assertThat(entry!!.cacheType).isEqualTo("VIDEO")
        assertThat(entry.localPath).isEqualTo("/cache/v2.mp4")
        assertThat(entry.sizeBytes).isEqualTo(100_000L)
    }

    @Test
    fun `getAudioCacheSize suma solo entradas AUDIO`() = runTest {
        fakeDao.insert(buildEntry("a1", "AUDIO", "/a1", 200_000L))
        fakeDao.insert(buildEntry("v1", "VIDEO", "/v1", 500_000L))
        assertThat(dataSource.getAudioCacheSize()).isEqualTo(200_000L)
    }

    @Test
    fun `getVideoCacheSize suma solo entradas VIDEO`() = runTest {
        fakeDao.insert(buildEntry("a1", "AUDIO", "/a1", 200_000L))
        fakeDao.insert(buildEntry("v1", "VIDEO", "/v1", 500_000L))
        fakeDao.insert(buildEntry("v2", "VIDEO", "/v2", 300_000L))
        assertThat(dataSource.getVideoCacheSize()).isEqualTo(800_000L)
    }

    // --- helpers ---

    private fun buildEntry(
        mediaId: String,
        cacheType: String,
        localPath: String,
        sizeBytes: Long = 1L,
    ) = CacheEntry(
        mediaId      = mediaId,
        localPath    = localPath,
        downloadedAt = 0L,
        expiresAt    = Long.MAX_VALUE,
        sizeBytes    = sizeBytes,
        cacheType    = cacheType,
    )

    private inner class FakeCacheDao : CacheDao {
        private val store = mutableMapOf<String, CacheEntry>()

        override suspend fun insert(entry: CacheEntry) { store[entry.mediaId] = entry }
        override suspend fun getByMediaId(mediaId: String) = store[mediaId]
        override suspend fun deleteExpired(before: Long) {}
        override suspend fun getTotalSize() = store.values.sumOf { it.sizeBytes }
        override suspend fun getLruEntry() = store.values.firstOrNull()
        override fun getAllEntries(): Flow<List<CacheEntry>> = flowOf(store.values.toList())
        override suspend fun deleteByMediaId(mediaId: String) { store.remove(mediaId) }
        override suspend fun getTotalSizeByType(cacheType: String) =
            store.values.filter { it.cacheType == cacheType }.sumOf { it.sizeBytes }
        override suspend fun getOldestVideoCacheEntry() =
            store.values.filter { it.cacheType == "VIDEO" }.minByOrNull { it.downloadedAt }
    }
}
