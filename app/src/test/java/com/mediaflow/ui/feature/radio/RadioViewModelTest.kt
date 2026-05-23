package com.mediaflow.ui.feature.radio

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.mediaflow.core.util.Result
import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.model.PlayerState
import com.mediaflow.domain.model.RadioStation
import com.mediaflow.domain.repository.PlayerRepository
import com.mediaflow.domain.repository.RadioRepository
import com.mediaflow.domain.usecase.radio.GetFavoriteRadiosUseCase
import com.mediaflow.domain.usecase.radio.GetNationalPresetsUseCase
import com.mediaflow.domain.usecase.radio.GetPopularTagsUseCase
import com.mediaflow.domain.usecase.radio.GetRadioByGenreUseCase
import com.mediaflow.domain.usecase.radio.PlayRadioUseCase
import com.mediaflow.domain.usecase.radio.SearchRadioStationsUseCase
import com.mediaflow.domain.usecase.radio.ToggleRadioFavoriteUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RadioViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var fakeRepository: FakeRadioRepository
    private lateinit var fakePlayerRepository: FakePlayerRepository
    private lateinit var viewModel: RadioViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeRadioRepository()
        fakePlayerRepository = FakePlayerRepository()
        viewModel = buildViewModel()
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `search transitions through loading state and emits results`() = runTest {
        fakeRepository.searchResult = Result.Success(listOf(aStation("s1", "Rock FM")))

        viewModel.uiState.test {
            awaitItem() // initial state

            viewModel.search("rock")
            awaitItem() // query updated, before debounce

            advanceTimeBy(600) // past the 500ms debounce
            val loading = awaitItem()
            assertThat(loading.isSearchLoading).isTrue()

            advanceUntilIdle()
            val results = awaitItem()
            assertThat(results.isSearchLoading).isFalse()
            assertThat(results.searchResults).hasSize(1)
            assertThat(results.searchResults.first().name).isEqualTo("Rock FM")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `blank query clears results without triggering network call`() = runTest {
        var searchCallCount = 0
        fakeRepository.onSearchCalled = { searchCallCount++ }

        viewModel.uiState.test {
            awaitItem() // initial

            viewModel.search("  ")
            advanceUntilIdle()

            assertThat(searchCallCount).isEqualTo(0)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `search error sets error message in state`() = runTest {
        fakeRepository.searchResult = Result.Error(Exception("network"), "Sin conexión a internet")

        viewModel.uiState.test {
            awaitItem() // initial

            viewModel.search("jazz")
            advanceTimeBy(600) // past debounce
            awaitItem() // query update
            awaitItem() // loading = true
            advanceUntilIdle()
            val errorState = awaitItem()

            assertThat(errorState.isSearchLoading).isFalse()
            assertThat(errorState.error).isEqualTo("Sin conexión a internet")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `toggleFavorite propagates to repository and favorites Flow updates`() = runTest {
        val station = aStation("fav-1", "My Radio")
        val favoritesFlow = MutableStateFlow<List<RadioStation>>(emptyList())
        fakeRepository.favoritesFlow = favoritesFlow

        val vm = buildViewModel()

        vm.favorites.test {
            assertThat(awaitItem()).isEmpty()

            vm.toggleFavorite(station)
            advanceUntilIdle()

            favoritesFlow.value = listOf(station.copy(isFavorite = true))
            val updated = awaitItem()
            assertThat(updated).hasSize(1)
            assertThat(updated.first().id).isEqualTo("fav-1")
            cancelAndIgnoreRemainingEvents()
        }

        assertThat(fakeRepository.toggledStations).contains(station)
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private fun buildViewModel(): RadioViewModel = RadioViewModel(
        searchUseCase = SearchRadioStationsUseCase(fakeRepository),
        byGenreUseCase = GetRadioByGenreUseCase(fakeRepository),
        popularTagsUseCase = GetPopularTagsUseCase(fakeRepository),
        favoritesUseCase = GetFavoriteRadiosUseCase(fakeRepository),
        toggleFavoriteUseCase = ToggleRadioFavoriteUseCase(fakeRepository),
        playUseCase = PlayRadioUseCase(fakePlayerRepository),
        presetsUseCase = GetNationalPresetsUseCase(fakeRepository),
    )

    private fun aStation(id: String, name: String) = RadioStation(
        id = id,
        name = name,
        streamUrl = "https://stream.test/$id",
        faviconUrl = null,
        tags = emptyList(),
        country = "Chile",
        countryCode = "CL",
        language = "Spanish",
        codec = "MP3",
        bitrate = 128,
    )

    // ── Fakes ─────────────────────────────────────────────────────────────────

    private class FakeRadioRepository : RadioRepository {
        var searchResult: Result<List<RadioStation>> = Result.Success(emptyList())
        var onSearchCalled: (() -> Unit)? = null
        var favoritesFlow: Flow<List<RadioStation>> = flowOf(emptyList())
        val toggledStations = mutableListOf<RadioStation>()

        override suspend fun searchStations(query: String, limit: Int): Result<List<RadioStation>> {
            onSearchCalled?.invoke()
            return searchResult
        }

        override suspend fun getStationsByTag(tag: String, limit: Int): Result<List<RadioStation>> =
            Result.Success(emptyList())

        override suspend fun getPopularTags(limit: Int): Result<List<String>> =
            Result.Success(emptyList())

        override fun getFavoriteStations(): Flow<List<RadioStation>> = favoritesFlow

        override suspend fun toggleFavorite(station: RadioStation) {
            toggledStations.add(station)
        }

        override fun getNationalPresets(): List<RadioStation> = emptyList()
    }

    private class FakePlayerRepository : PlayerRepository {
        override val playerState: StateFlow<PlayerState> =
            MutableStateFlow(PlayerState())

        override fun play(mediaItem: MediaItem) {}
        override fun pause() {}
        override fun resume() {}
        override fun seekTo(positionMs: Long) {}
        override fun skipNext() {}
        override fun skipPrevious() {}
        override fun toggleRepeat() {}
        override fun toggleShuffle() {}
        override fun setQueue(items: List<MediaItem>, startIndex: Int) {}
    }
}
