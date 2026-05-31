package com.mediaflow.ui.feature.player

import android.view.SurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import com.mediaflow.core.media.PlayerController
import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.model.MediaType
import com.mediaflow.domain.model.PlayerState
import com.mediaflow.domain.model.PrepareVideoResult
import com.mediaflow.domain.model.RepeatMode
import com.mediaflow.domain.model.Source
import com.mediaflow.domain.repository.PlayerRepository
import com.mediaflow.domain.usecase.player.GetPlayerStateUseCase
import com.mediaflow.domain.usecase.video.PrepareVideoUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

// ── PlayerUiState ──────────────────────────────────────────────────────────────

sealed class PlayerUiState {
    object Idle : PlayerUiState()
    object Playing : PlayerUiState()
    data class PreparingVideo(val progress: Float) : PlayerUiState()
    data class Error(val message: String) : PlayerUiState()
}

// ── ViewModel ─────────────────────────────────────────────────────────────────

@HiltViewModel
class PlayerViewModel @Inject constructor(
    getPlayerState: GetPlayerStateUseCase,
    private val repository: PlayerRepository,
    private val playerController: PlayerController,
    private val prepareVideoUseCase: PrepareVideoUseCase,
) : ViewModel() {

    val playerState: StateFlow<PlayerState> = getPlayerState()

    private val _uiState = MutableStateFlow<PlayerUiState>(PlayerUiState.Idle)
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    fun togglePlayPause() {
        if (playerState.value.isPlaying) repository.pause() else repository.resume()
    }

    fun seekTo(positionMs: Long) = repository.seekTo(positionMs)
    fun skipNext() = repository.skipNext()
    fun skipPrevious() = repository.skipPrevious()
    fun toggleRepeat() = repository.toggleRepeat()
    fun toggleShuffle() = repository.toggleShuffle()
    fun toggleFullscreen() = playerController.toggleFullscreen()

    fun setVideoSurface(surfaceView: SurfaceView) = playerController.setVideoSurface(surfaceView)
    fun clearVideoSurface() = playerController.clearVideoSurface()

    fun prepareAndPlayVideo(item: MediaItem) {
        if (item.source == Source.LOCAL) {
            // LOCAL: play directly — ExoPlayer handles local files natively
            repository.play(item)
            _uiState.value = PlayerUiState.Playing
            return
        }
        viewModelScope.launch {
            prepareVideoUseCase(item).collect { result ->
                when (result) {
                    is PrepareVideoResult.Downloading ->
                        _uiState.value = PlayerUiState.PreparingVideo(result.progress)
                    is PrepareVideoResult.Ready -> {
                        playerController.playFromLocalPath(result.localPath, item)
                        _uiState.value = PlayerUiState.Playing
                    }
                    is PrepareVideoResult.Error ->
                        _uiState.value = PlayerUiState.Error(result.message)
                }
            }
        }
    }
}

// ── Screen ────────────────────────────────────────────────────────────────────

@Composable
fun PlayerScreen(
    onNavigateUp: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val playerState by viewModel.playerState.collectAsState()
    val uiState     by viewModel.uiState.collectAsState()

    // Oculta barra de navegación al reproducir; la restaura al pausar o salir
    ImmersiveMode(
        isPlaying    = playerState.isPlaying,
        isFullscreen = playerState.isFullscreen,
    )

    when {
        playerState.currentItem?.mediaType == MediaType.VIDEO ->
            VideoPlayerScreen(
                playerState       = playerState,
                uiState           = uiState,
                onTogglePlay      = viewModel::togglePlayPause,
                onSeek            = viewModel::seekTo,
                onToggleFullscreen = viewModel::toggleFullscreen,
                onSurfaceAvailable = viewModel::setVideoSurface,
                onSurfaceCleared   = viewModel::clearVideoSurface,
                onNavigateUp      = onNavigateUp,
            )
        else ->
            AudioPlayerScreen(
                playerState  = playerState,
                onNavigateUp = onNavigateUp,
                onTogglePlay = viewModel::togglePlayPause,
                onSeek       = viewModel::seekTo,
                onNext       = viewModel::skipNext,
                onPrevious   = viewModel::skipPrevious,
                onRepeat     = viewModel::toggleRepeat,
                onShuffle    = viewModel::toggleShuffle,
            )
    }
}

// ── Audio player ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioPlayerScreen(
    playerState: PlayerState,
    onNavigateUp: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onRepeat: () -> Unit,
    onShuffle: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reproduciendo") },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
            )
        }
    ) { padding ->
        if (playerState.currentItem == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text("Nada en reproducción", style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Zona superior: arte + info — ocupa el espacio disponible
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(160.dp),
                )
                Spacer(Modifier.height(32.dp))
                Text(
                    text = playerState.currentItem?.title ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = listOfNotNull(
                        playerState.currentItem?.artist,
                        playerState.currentItem?.album,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Zona inferior: controles
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SeekBar(playerState, onSeek)
                Spacer(Modifier.height(24.dp))
                PlaybackControls(playerState, onTogglePlay, onNext, onPrevious, onRepeat, onShuffle)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// ── Video player ──────────────────────────────────────────────────────────────

@Composable
private fun VideoPlayerScreen(
    playerState: PlayerState,
    uiState: PlayerUiState,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
    onSurfaceAvailable: (android.view.SurfaceView) -> Unit,
    onSurfaceCleared: () -> Unit,
    onNavigateUp: () -> Unit,
) {
    FullscreenController(
        isFullscreen = playerState.isFullscreen,
        onFullscreenChange = { shouldBeFullscreen ->
            if (shouldBeFullscreen != playerState.isFullscreen) onToggleFullscreen()
        },
    )

    // Auto-hide controls: visible al tocar, se ocultan a los 3s si está reproduciendo
    var controlsVisible by remember { mutableStateOf(true) }

    LaunchedEffect(controlsVisible, playerState.isPlaying) {
        if (controlsVisible && playerState.isPlaying) {
            delay(3_000)
            controlsVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication        = null,
            ) { controlsVisible = !controlsVisible },
    ) {
        when (uiState) {
            is PlayerUiState.PreparingVideo ->
                VideoPreparingOverlay(progress = uiState.progress)

            is PlayerUiState.Error ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(uiState.message, color = Color.White)
                }

            else -> {
                val aspectRatio = playerState.videoSize?.aspectRatio ?: (16f / 9f)
                VideoSurface(
                    onSurfaceAvailable = onSurfaceAvailable,
                    onSurfaceCleared   = onSurfaceCleared,
                    aspectRatio        = aspectRatio,
                    modifier           = Modifier.align(Alignment.Center),
                )

                AnimatedVisibility(
                    visible = controlsVisible,
                    enter   = fadeIn(),
                    exit    = fadeOut(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    VideoOverlayControls(
                        playerState        = playerState,
                        isFullscreen       = playerState.isFullscreen,
                        onTogglePlay       = onTogglePlay,
                        onSeek             = onSeek,
                        onToggleFullscreen = onToggleFullscreen,
                        onNavigateUp       = onNavigateUp,
                        modifier           = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoPreparingOverlay(progress: Float) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(64.dp),
                color    = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text  = "Preparando video… ${(progress * 100).toInt()}%",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text      = "El video se guarda en tu dispositivo para reproducción fluida",
                color     = Color.White.copy(alpha = 0.7f),
                style     = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier  = Modifier.padding(horizontal = 32.dp),
            )
        }
    }
}

@Composable
private fun VideoOverlayControls(
    playerState: PlayerState,
    isFullscreen: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top row — back + fullscreen
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (!isFullscreen) {
                IconButton(onClick = onNavigateUp) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                        tint = Color.White,
                    )
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }
            IconButton(onClick = onToggleFullscreen) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = if (isFullscreen) "Salir de pantalla completa" else "Pantalla completa",
                    tint = Color.White,
                )
            }
        }

        // Bottom controls — play + seek
        Column {
            playerState.currentItem?.let {
                Text(
                    text  = it.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            Slider(
                value      = playerState.positionMs.toFloat(),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..playerState.durationMs.toFloat().coerceAtLeast(1f),
                modifier   = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    playerState.positionMs.toMinSec(),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                )
                Text(
                    playerState.durationMs.toMinSec(),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                IconButton(onClick = onTogglePlay, modifier = Modifier.size(56.dp)) {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playerState.isPlaying) "Pausar" else "Reproducir",
                        tint     = Color.White,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
        }
    }
}

// ── Shared components ─────────────────────────────────────────────────────────

@Composable
private fun SeekBar(state: PlayerState, onSeek: (Long) -> Unit) {
    Column {
        Slider(
            value         = state.positionMs.toFloat(),
            onValueChange = { onSeek(it.toLong()) },
            valueRange    = 0f..state.durationMs.toFloat().coerceAtLeast(1f),
            modifier      = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(state.positionMs.toMinSec(), style = MaterialTheme.typography.labelSmall)
            Text(state.durationMs.toMinSec(), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun PlaybackControls(
    state: PlayerState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onRepeat: () -> Unit,
    onShuffle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onShuffle) {
            Icon(
                Icons.Filled.Shuffle,
                contentDescription = "Aleatorio",
                tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary
                       else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onPrevious, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.SkipPrevious, contentDescription = "Anterior", modifier = Modifier.size(32.dp))
        }
        IconButton(onClick = onTogglePlay, modifier = Modifier.size(64.dp)) {
            Icon(
                imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (state.isPlaying) "Pausar" else "Reproducir",
                modifier = Modifier.size(48.dp),
            )
        }
        IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.SkipNext, contentDescription = "Siguiente", modifier = Modifier.size(32.dp))
        }
        IconButton(onClick = onRepeat) {
            Icon(
                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                contentDescription = "Repetir",
                tint = if (state.repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary
                       else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ── Immersive mode ────────────────────────────────────────────────────────────

// Oculta la barra de navegación mientras hay reproducción activa.
// Al pausar o salir del PlayerScreen la restaura.
// No interfiere con FullscreenController: cuando isFullscreen=true, ese composable
// ya gestiona las barras del sistema.
@Composable
private fun ImmersiveMode(isPlaying: Boolean, isFullscreen: Boolean) {
    val context  = LocalContext.current
    val activity = context as? ComponentActivity ?: return

    LaunchedEffect(isPlaying, isFullscreen) {
        if (isFullscreen) return@LaunchedEffect          // FullscreenController lo maneja
        val ctrl = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (isPlaying) {
            ctrl.hide(WindowInsetsCompat.Type.navigationBars())
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            ctrl.show(WindowInsetsCompat.Type.navigationBars())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

// ── Helpers ───────────────────────────────────────────────────────────────────

private fun Long.toMinSec(): String {
    val min = TimeUnit.MILLISECONDS.toMinutes(this)
    val sec = TimeUnit.MILLISECONDS.toSeconds(this) % 60
    return "%d:%02d".format(min, sec)
}
