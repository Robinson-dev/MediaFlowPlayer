package com.mediaflow.ui.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mediaflow.domain.model.AudioPermissionChecker
import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.usecase.media.GetLocalMediaUseCase
import com.mediaflow.domain.usecase.media.ScanLocalLibraryUseCase
import com.mediaflow.domain.usecase.player.PlayMediaUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val localMedia: List<MediaItem> = emptyList(),
    val hasAudioPermission: Boolean = false,
    val isLoadingLocal: Boolean = true,
    val isScanning: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val getLocalMedia: GetLocalMediaUseCase,
    private val scanLocalLibrary: ScanLocalLibraryUseCase,
    private val permissionChecker: AudioPermissionChecker,
    private val playMedia: PlayMediaUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LibraryUiState(hasAudioPermission = permissionChecker.hasAudioPermission())
    )
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        if (permissionChecker.hasAudioPermission()) {
            startObservingLocalMedia()
            launchScan()
        }
    }

    fun playFromLibrary(item: MediaItem) {
        playMedia(item, _uiState.value.localMedia)
    }

    fun onPermissionGranted() {
        _uiState.update { it.copy(hasAudioPermission = true) }
        startObservingLocalMedia()
        launchScan()
    }

    private fun startObservingLocalMedia() {
        viewModelScope.launch {
            getLocalMedia().collect { items ->
                _uiState.update { it.copy(localMedia = items, isLoadingLocal = false) }
            }
        }
    }

    private fun launchScan() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true) }
            runCatching { scanLocalLibrary() }
            _uiState.update { it.copy(isScanning = false) }
        }
    }
}
