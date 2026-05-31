package com.mediaflow.ui.feature.player

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.mediaflow.core.media.PlayerController
import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.model.MediaType
import com.mediaflow.domain.model.PlayerState
import com.mediaflow.domain.model.PrepareVideoResult
import com.mediaflow.domain.model.Source
import com.mediaflow.domain.repository.PlayerRepository
import com.mediaflow.domain.usecase.player.GetPlayerStateUseCase
import com.mediaflow.domain.usecase.video.PrepareVideoUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@ExperimentalCoroutinesApi
class PlayerViewModelVideoTest {

    private val testDispatcher = StandardTestDispatcher()

    private val fakePlayerState = MutableStateFlow(PlayerState())
    private val getPlayerState  = mockk<GetPlayerStateUseCase>()
    private val repository      = mockk<PlayerRepository>(relaxed = true)
    private val playerController = mockk<PlayerController>(relaxed = true)
    private val prepareVideo    = mockk<PrepareVideoUseCase>()

    private lateinit var viewModel: PlayerViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        every { getPlayerState() } returns fakePlayerState
        viewModel = PlayerViewModel(getPlayerState, repository, playerController, prepareVideo)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `video LOCAL llama play directamente y emite Playing`() = runTest {
        val item = localVideoItem()
        coEvery { prepareVideo(any()) } returns flowOf()

        viewModel.uiState.test {
            assertThat(awaitItem()).isInstanceOf(PlayerUiState.Idle::class.java)
            viewModel.prepareAndPlayVideo(item)
            advanceUntilIdle()
            assertThat(awaitItem()).isInstanceOf(PlayerUiState.Playing::class.java)
            cancelAndIgnoreRemainingEvents()
        }
        verify { repository.play(item) }
    }

    @Test
    fun `video DRIVE emite PreparingVideo luego Playing`() = runTest {
        val item = driveVideoItem()
        every { prepareVideo(item) } returns flowOf(
            PrepareVideoResult.Downloading(0.4f),
            PrepareVideoResult.Downloading(0.8f),
            PrepareVideoResult.Ready("/cache/video.mp4"),
        )

        viewModel.uiState.test {
            assertThat(awaitItem()).isInstanceOf(PlayerUiState.Idle::class.java)
            viewModel.prepareAndPlayVideo(item)
            advanceUntilIdle()
            val states = cancelAndConsumeRemainingEvents()
                .filterIsInstance<app.cash.turbine.Event.Item<PlayerUiState>>()
                .map { it.value }

            assertThat(states.any { it is PlayerUiState.PreparingVideo }).isTrue()
            assertThat(states.last()).isInstanceOf(PlayerUiState.Playing::class.java)
        }
        verify { playerController.playFromLocalPath("/cache/video.mp4", item) }
    }

    @Test
    fun `video DRIVE con error emite Error`() = runTest {
        val item = driveVideoItem()
        every { prepareVideo(item) } returns flowOf(PrepareVideoResult.Error("Sin red"))

        viewModel.uiState.test {
            awaitItem() // Idle
            viewModel.prepareAndPlayVideo(item)
            advanceUntilIdle()
            val result = awaitItem()
            assertThat(result).isInstanceOf(PlayerUiState.Error::class.java)
            assertThat((result as PlayerUiState.Error).message).isEqualTo("Sin red")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `toggleFullscreen delega a playerController`() {
        viewModel.toggleFullscreen()
        verify { playerController.toggleFullscreen() }
    }

    // --- helpers ---

    private fun localVideoItem() = MediaItem(
        id = "local-v1", title = "Video Local", artist = null, album = null,
        durationMs = 0L, source = Source.LOCAL, filePath = "/sdcard/video.mp4",
        driveFileId = null, mimeType = "video/mp4", sizeBytes = 0L,
        isFavorite = false, lastPlayedAt = null, fileModifiedAt = null,
        createdAt = 0L, mediaType = MediaType.VIDEO,
    )

    private fun driveVideoItem() = MediaItem(
        id = "drive-v1", title = "Video Drive", artist = null, album = null,
        durationMs = 0L, source = Source.DRIVE, filePath = null,
        driveFileId = "drive-abc", mimeType = "video/mp4", sizeBytes = 0L,
        isFavorite = false, lastPlayedAt = null, fileModifiedAt = null,
        createdAt = 0L, mediaType = MediaType.VIDEO,
    )
}
