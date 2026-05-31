package com.mediaflow.data.local.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.mediaflow.data.local.database.AppDatabase
import com.mediaflow.data.local.entity.CacheEntry
import com.mediaflow.data.local.entity.MediaEntity
import com.mediaflow.domain.model.Source
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CacheDaoVideoTest {

    private lateinit var db: AppDatabase
    private lateinit var cacheDao: CacheDao
    private lateinit var mediaDao: MediaDao

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        cacheDao = db.cacheDao()
        mediaDao = db.mediaDao()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun getTotalSizeByType_retorna0_cuandoNoHayEntradas() = runTest {
        assertThat(cacheDao.getTotalSizeByType("VIDEO")).isEqualTo(0L)
        assertThat(cacheDao.getTotalSizeByType("AUDIO")).isEqualTo(0L)
    }

    @Test
    fun getTotalSizeByType_sumaCorrectamentePorTipo() = runTest {
        insertMediaItem("v1")
        insertMediaItem("v2")
        insertMediaItem("a1")
        cacheDao.insert(buildCacheEntry("v1", "VIDEO", 500_000L))
        cacheDao.insert(buildCacheEntry("v2", "VIDEO", 300_000L))
        cacheDao.insert(buildCacheEntry("a1", "AUDIO", 100_000L))

        assertThat(cacheDao.getTotalSizeByType("VIDEO")).isEqualTo(800_000L)
        assertThat(cacheDao.getTotalSizeByType("AUDIO")).isEqualTo(100_000L)
    }

    @Test
    fun getTotalSizeByType_ignoraTipoNoCoincidente() = runTest {
        insertMediaItem("a1")
        cacheDao.insert(buildCacheEntry("a1", "AUDIO", 200_000L))

        assertThat(cacheDao.getTotalSizeByType("VIDEO")).isEqualTo(0L)
    }

    @Test
    fun getOldestVideoCacheEntry_retornaNull_sinEntradas() = runTest {
        assertThat(cacheDao.getOldestVideoCacheEntry()).isNull()
    }

    @Test
    fun getOldestVideoCacheEntry_ignoraEntradasDeAudio() = runTest {
        insertMediaItem("a1")
        cacheDao.insert(buildCacheEntry("a1", "AUDIO", 100_000L))

        assertThat(cacheDao.getOldestVideoCacheEntry()).isNull()
    }

    @Test
    fun getOldestVideoCacheEntry_retornaEntradaVideo() = runTest {
        insertMediaItem("v1")
        cacheDao.insert(buildCacheEntry("v1", "VIDEO", 500_000L))

        assertThat(cacheDao.getOldestVideoCacheEntry()?.mediaId).isEqualTo("v1")
    }

    // --- helpers ---

    private suspend fun insertMediaItem(id: String) {
        mediaDao.upsertAll(listOf(
            MediaEntity(
                id = id,
                title = "Item $id",
                artist = null,
                album = null,
                durationMs = 0L,
                source = Source.LOCAL,
                filePath = "/test/$id",
                driveFileId = null,
                mimeType = "audio/mpeg",
                sizeBytes = 0L,
                isFavorite = false,
                lastPlayedAt = null,
                fileModifiedAt = null,
                createdAt = 0L,
            )
        ))
    }

    private fun buildCacheEntry(mediaId: String, cacheType: String, sizeBytes: Long) = CacheEntry(
        mediaId = mediaId,
        localPath = "/cache/$mediaId",
        downloadedAt = System.currentTimeMillis(),
        expiresAt = Long.MAX_VALUE,
        sizeBytes = sizeBytes,
        cacheType = cacheType,
    )
}
