package com.mediaflow.ui.feature.radio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mediaflow.core.util.Result
import com.mediaflow.domain.model.RadioStation
import com.mediaflow.domain.usecase.radio.GetFavoriteRadiosUseCase
import com.mediaflow.domain.usecase.radio.GetNationalPresetsUseCase
import com.mediaflow.domain.usecase.radio.GetPopularTagsUseCase
import com.mediaflow.domain.usecase.radio.GetRadioByGenreUseCase
import com.mediaflow.domain.usecase.radio.PlayRadioUseCase
import com.mediaflow.domain.usecase.radio.SearchRadioStationsUseCase
import com.mediaflow.domain.usecase.radio.ToggleRadioFavoriteUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RadioUiState(
    val searchQuery: String = "",
    val searchResults: List<RadioStation> = emptyList(),
    val isSearchLoading: Boolean = false,
    val genreResults: List<RadioStation> = emptyList(),
    val isGenreLoading: Boolean = false,
    val popularTags: List<String> = emptyList(),
    val selectedTag: String? = null,
    val nationalPresets: List<RadioStation> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class RadioViewModel @Inject constructor(
    private val searchUseCase: SearchRadioStationsUseCase,
    private val byGenreUseCase: GetRadioByGenreUseCase,
    private val popularTagsUseCase: GetPopularTagsUseCase,
    private val favoritesUseCase: GetFavoriteRadiosUseCase,
    private val toggleFavoriteUseCase: ToggleRadioFavoriteUseCase,
    private val playUseCase: PlayRadioUseCase,
    private val presetsUseCase: GetNationalPresetsUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RadioUiState())
    val uiState: StateFlow<RadioUiState> = _uiState.asStateFlow()

    val favorites: StateFlow<List<RadioStation>> = favoritesUseCase()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var searchJob: Job? = null

    init {
        _uiState.update { it.copy(nationalPresets = presetsUseCase()) }
        loadPopularTags()
    }

    fun search(query: String) {
        searchJob?.cancel()
        _uiState.update { it.copy(searchQuery = query, error = null) }
        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearchLoading = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(500)
            _uiState.update { it.copy(isSearchLoading = true) }
            when (val r = searchUseCase(query)) {
                is Result.Success -> _uiState.update {
                    it.copy(isSearchLoading = false, searchResults = r.data)
                }
                is Result.Error -> _uiState.update {
                    it.copy(isSearchLoading = false, error = r.message ?: "Error al buscar")
                }
                else -> Unit
            }
        }
    }

    fun loadByTag(tag: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isGenreLoading = true, selectedTag = tag, error = null) }
            when (val r = byGenreUseCase(tag)) {
                is Result.Success -> _uiState.update {
                    it.copy(isGenreLoading = false, genreResults = r.data)
                }
                is Result.Error -> _uiState.update {
                    it.copy(isGenreLoading = false, error = r.message ?: "Error al cargar género")
                }
                else -> Unit
            }
        }
    }

    fun play(station: RadioStation) = playUseCase(station)

    fun toggleFavorite(station: RadioStation) {
        viewModelScope.launch { toggleFavoriteUseCase(station) }
    }

    fun clearError() = _uiState.update { it.copy(error = null) }

    private fun loadPopularTags() {
        viewModelScope.launch {
            when (val r = popularTagsUseCase()) {
                is Result.Success -> _uiState.update { it.copy(popularTags = r.data.take(24)) }
                else -> Unit
            }
        }
    }
}
