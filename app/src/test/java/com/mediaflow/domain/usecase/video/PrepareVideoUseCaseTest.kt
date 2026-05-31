package com.mediaflow.domain.usecase.video

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.mediaflow.domain.model.DownloadProgress
import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.model.MediaType
import com.mediaflow.domain.model.PrepareVideoResult
import com.mediaflow.domain.model.Source
import com.mediaflow.domain.repository.CacheRepository
import com.mediaflow.domain.repository.DriveRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class PrepareVideoUseCaseTest {

    private lateinit var fakeCache: FakeCacheRepository
    private lateinit var fakeDrive: FakeDriveRepository
    private lateinit var useCase: PrepareVideoUseCase

    @Before
    fun setup() {
        fakeCache = FakeCacheRepository()
        fakeDrive = FakeDriveRepository()
        useCase = PrepareVideoUseCase(fakeCache, fakeDrive)
    }

    @Test
    fun `video LOCAL retorna Ready inmediatamente con filePath`() = runTest {
        val item = testVideoItem(source = Source.LOCAL, filePath = "/sdcard/test.mp4")
        useCase(item).test {
            val result = awaitItem()
            assertThat(result).isInstanceOf(PrepareVideoResult.Ready::class.java)
            assertThat((result as PrepareVideoResult.Ready).localPath).isEqualTo("/sdcard/test.mp4")
            awaitComplete()
        }
    }

    @Test
    fun `video DRIVE cacheado retorna Ready sin llamar a Drive`() = runTest {
        val item = testVideoItem(source = Source.DRIVE, driveFileId = "drive-123")
        fakeCache.cachedPaths[item.id] = "/cache/video.mp4"

        useCase(item).test {
            val result = awaitItem()
            assertThat(result).isInstanceOf(PrepareVideoResult.Ready::class.java)
            assertThat((result as PrepareVideoResult.Ready).localPath).isEqualTo("/cache/video.mp4")
            awaitComplete()
        }
        assertThat(fakeDrive.downloadCalled).isFalse()
    }

    @Test
    fun `video DRIVE sin cache emite Downloading luego Ready`() = runTest {
        val item = testVideoItem(source = Source.DRIVE, driveFileId = "drive-456")
        fakeDrive.events = mutableListOf(
            DownloadProgress.InProgress(0.5f),
            DownloadProgress.Complete("/cache/drive-456.mp4"),
        )

        useCase(item).test {
            assertThat(awaitItem()).isInstanceOf(PrepareVideoResult.Downloading::class.java)
            val ready = awaitItem()
            assertThat(ready).isInstanceOf(PrepareVideoResult.Ready::class.java)
            assertThat((ready as PrepareVideoResult.Ready).localPath).isEqualTo("/cache/drive-456.mp4")
            awaitComplete()
        }
    }

    @Test
    fun `video DRIVE con error de red emite Error`() = runTest {
        val item = testVideoItem(source = Source.DRIVE, driveFileId = "drive-error")
        fakeDrive.events = mutableListOf(DownloadProgress.Error("Sin conexión"))

        useCase(item).test {
            val result = awaitItem()
            assertThat(result).isInstanceOf(PrepareVideoResult.Error::class.java)
            assertThat((result as PrepareVideoResult.Error).message).isEqualTo("Sin conexión")
            awaitComplete()
        }
    }

    // --- helpers ---

    private fun testVideoItem(
        source: Source,
        filePath: String? = null,
        driveFileId: String? = null,
    ) = MediaItem(
        id = "test-video-1",
        title = "Test Video",
        artist = null,
        album = null,
        durationMs = 60_000L,
        source = source,
        filePath = filePath,
        driveFileId = driveFileId,
        mimeType = "video/mp4",
        sizeBytes = 50_000_000L,
        isFavorite = false,
        lastPlayedAt = null,
        fileModifiedAt = null,
        createdAt = 0L,
        mediaType = MediaType.VIDEO,
    )

    private inner class FakeCacheRepository : CacheRepository {
        val cachedPaths = mutableMapOf<String, String>()
        override suspend fun getCachedVideoPath(mediaId: String): String? = cachedPaths[mediaId]
    }

    private inner class FakeDriveRepository : DriveRepository {
        var downloadCalled = false
        var events: MutableList<DownloadProgress> = mutableListOf()

        override fun downloadVideoToCache(item: MediaItem): Flow<DownloadProgress> = flow {
            downloadCalled = true
            events.forEach { emit(it) }
        }
    }
}
