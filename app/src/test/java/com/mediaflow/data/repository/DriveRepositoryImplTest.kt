package com.mediaflow.data.repository

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.mediaflow.core.security.TokenManager
import com.mediaflow.data.cache.CacheDataSource
import com.mediaflow.domain.model.DownloadProgress
import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.model.MediaType
import com.mediaflow.domain.model.Source
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DriveRepositoryImplTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var tokenManager: TokenManager
    private lateinit var cacheDataSource: CacheDataSource
    private lateinit var repository: DriveRepositoryImpl

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()

        tokenManager    = mockk()
        cacheDataSource = mockk(relaxed = true)

        every { tokenManager.getAccessToken() } returns "test-token"

        // Usamos el cacheDir del tempFolder para evitar acceso al sistema de archivos real
        val fakeContext = mockk<android.content.Context> {
            every { cacheDir } returns tempFolder.root
        }

        repository = DriveRepositoryImpl(fakeContext, OkHttpClient(), tokenManager, cacheDataSource)
        repository.driveApiBaseUrl = server.url("").toString().trimEnd('/')
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun `downloadVideoToCache emite InProgress y termina en Complete`() = runTest {
        val body = ByteArray(1024) { it.toByte() }
        server.enqueue(
            MockResponse()
                .setBody(okio.Buffer().write(body))
                .addHeader("Content-Length", body.size.toString())
        )

        val item = testDriveVideoItem()
        repository.downloadVideoToCache(item).test {
            val events = mutableListOf<DownloadProgress>()
            var event = awaitItem()
            while (event !is DownloadProgress.Complete) {
                events.add(event)
                event = awaitItem()
            }
            events.add(event)
            awaitComplete()

            assertThat(events.any { it is DownloadProgress.InProgress }).isTrue()
            val complete = events.last()
            assertThat(complete).isInstanceOf(DownloadProgress.Complete::class.java)
        }
    }

    @Test
    fun `downloadVideoToCache registra entrada en cache al completar`() = runTest {
        val body = ByteArray(512) { 0 }
        server.enqueue(
            MockResponse()
                .setBody(okio.Buffer().write(body))
                .addHeader("Content-Length", body.size.toString())
        )

        val item = testDriveVideoItem()
        repository.downloadVideoToCache(item).test {
            while (awaitItem() !is DownloadProgress.Complete) { /* vaciar */ }
            awaitComplete()
        }

        coVerify { cacheDataSource.registerVideoCache(item.id, any(), any()) }
    }

    @Test
    fun `downloadVideoToCache emite Error cuando el servidor falla`() = runTest {
        server.enqueue(MockResponse().setResponseCode(403))

        val item = testDriveVideoItem()
        repository.downloadVideoToCache(item).test {
            val result = awaitItem()
            assertThat(result).isInstanceOf(DownloadProgress.Error::class.java)
            awaitComplete()
        }
    }

    @Test
    fun `downloadVideoToCache emite Error sin token de acceso`() = runTest {
        every { tokenManager.getAccessToken() } returns null

        val item = testDriveVideoItem()
        repository.downloadVideoToCache(item).test {
            val result = awaitItem()
            assertThat(result).isInstanceOf(DownloadProgress.Error::class.java)
            awaitComplete()
        }
    }

    // --- helpers ---

    private fun testDriveVideoItem() = MediaItem(
        id          = "test-video-drive",
        title       = "Video Drive",
        artist      = null,
        album       = null,
        durationMs  = 0L,
        source      = Source.DRIVE,
        filePath    = null,
        driveFileId = "drive-file-abc",
        mimeType    = "video/mp4",
        sizeBytes   = 1024L,
        isFavorite  = false,
        lastPlayedAt = null,
        fileModifiedAt = null,
        createdAt   = 0L,
        mediaType   = MediaType.VIDEO,
    )
}
