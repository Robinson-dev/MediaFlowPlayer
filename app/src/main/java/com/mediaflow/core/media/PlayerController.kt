package com.mediaflow.core.media

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.mediaflow.core.util.FlowLog
import com.mediaflow.domain.model.MediaType
import com.mediaflow.domain.model.PlayerState
import com.mediaflow.domain.model.VideoSize
import com.mediaflow.domain.repository.PlayerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton
import com.mediaflow.domain.model.MediaItem as DomainMediaItem

@Singleton
class PlayerController @Inject constructor(
    private val exoPlayer: ExoPlayer,
) : PlayerRepository {

    private var domainQueue: List<DomainMediaItem> = emptyList()
    private var videoWasPausedForBackground = false
    private val surfaceCallbacks = mutableMapOf<SurfaceView, SurfaceHolder.Callback>()

    private val _playerState = MutableStateFlow(PlayerState())
    override val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = syncState()
        override fun onMediaItemTransition(
            mediaItem: androidx.media3.common.MediaItem?,
            reason: Int,
        ) = syncState()
        override fun onPlaybackStateChanged(playbackState: Int) = syncState()
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) = syncState()
        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            updateVideoSize(VideoSize(videoSize.width, videoSize.height))
        }
    }

    init {
        exoPlayer.addListener(playerListener)
    }

    private fun syncState() {
        val domainItem = exoPlayer.currentMediaItem?.mediaId?.let { id ->
            domainQueue.find { it.id == id }
        }
        _playerState.update { current ->
            PlayerState(
                isPlaying        = exoPlayer.isPlaying,
                currentItem      = domainItem,
                queue            = domainQueue,
                currentIndex     = exoPlayer.currentMediaItemIndex,
                positionMs       = exoPlayer.currentPosition,
                durationMs       = exoPlayer.duration.coerceAtLeast(0L),
                bufferedPercent  = exoPlayer.bufferedPercentage,
                playbackSpeed    = exoPlayer.playbackParameters.speed,
                repeatMode       = exoPlayer.repeatMode.toDomainRepeatMode(),
                shuffleEnabled   = exoPlayer.shuffleModeEnabled,
                isLoading        = exoPlayer.playbackState == Player.STATE_BUFFERING,
                videoSize        = current.videoSize,
                isFullscreen     = current.isFullscreen,
                downloadProgress = current.downloadProgress,
            )
        }
    }

    // ── Playback ─────────────────────────────────────────────────────────────

    override fun setQueue(items: List<DomainMediaItem>, startIndex: Int) {
        domainQueue = items
        exoPlayer.setMediaItems(items.map { it.toExoMediaItem() }, startIndex, 0L)
        exoPlayer.prepare()
        exoPlayer.play()
    }

    override fun play(mediaItem: DomainMediaItem) = setQueue(listOf(mediaItem), 0)

    fun playFromLocalPath(localPath: String, item: DomainMediaItem) {
        setQueue(listOf(item.copy(filePath = localPath)), 0)
    }

    override fun pause()                    { exoPlayer.pause() }
    override fun resume()                   { exoPlayer.play() }
    override fun seekTo(positionMs: Long)   { exoPlayer.seekTo(positionMs) }
    override fun skipNext()                 { exoPlayer.seekToNextMediaItem() }
    override fun skipPrevious()             { exoPlayer.seekToPreviousMediaItem() }

    override fun toggleRepeat() {
        exoPlayer.repeatMode = when (exoPlayer.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else                   -> Player.REPEAT_MODE_OFF
        }
        syncState()
    }

    override fun toggleShuffle() {
        exoPlayer.shuffleModeEnabled = !exoPlayer.shuffleModeEnabled
        syncState()
    }

    // ── Video surface ─────────────────────────────────────────────────────────

    fun setVideoSurface(surfaceView: SurfaceView) {
        val callback = object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                exoPlayer.setVideoSurface(holder.surface)   // directo, sin IPC
                if (videoWasPausedForBackground) {
                    exoPlayer.play()
                    videoWasPausedForBackground = false
                    FlowLog.d(PLAYER_TAG, "VIDEO_FOREGROUND_RESUME: mediaId=${_playerState.value.currentItem?.id}")
                }
            }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {}
            override fun surfaceDestroyed(holder: SurfaceHolder) {}
        }
        surfaceCallbacks[surfaceView]?.let { surfaceView.holder.removeCallback(it) }
        surfaceCallbacks[surfaceView] = callback
        surfaceView.holder.addCallback(callback)
        surfaceView.holder.surface?.takeIf { it.isValid }?.let {
            exoPlayer.setVideoSurface(it)
            if (videoWasPausedForBackground) {
                exoPlayer.play()
                videoWasPausedForBackground = false
            }
        }
        FlowLog.d(PLAYER_TAG, "VIDEO_SURFACE_ATTACHED: surfaceView=$surfaceView")
    }

    fun clearVideoSurface() {
        val current = _playerState.value.currentItem
        if (current?.mediaType == MediaType.VIDEO && exoPlayer.isPlaying) {
            FlowLog.d(PLAYER_TAG, "VIDEO_BACKGROUND_PAUSE: mediaId=${current.id}")
            exoPlayer.pause()
            videoWasPausedForBackground = true
        }
        exoPlayer.clearVideoSurface()
        FlowLog.d(PLAYER_TAG, "VIDEO_SURFACE_CLEARED")
    }

    // ── Video state ───────────────────────────────────────────────────────────

    fun updateVideoSize(size: VideoSize) {
        _playerState.update { it.copy(videoSize = size) }
        FlowLog.d(PLAYER_TAG, "VIDEO_SIZE_CHANGED: width=${size.width}, height=${size.height}")
    }

    fun toggleFullscreen() {
        val entering = !_playerState.value.isFullscreen
        _playerState.update { it.copy(isFullscreen = entering) }
        if (entering) FlowLog.d(FULLSCREEN_TAG, "FULLSCREEN_ENTER: trigger=MANUAL")
        else          FlowLog.d(FULLSCREEN_TAG, "FULLSCREEN_EXIT: trigger=MANUAL")
    }

    fun enterFullscreen() {
        _playerState.update { it.copy(isFullscreen = true) }
        FlowLog.d(FULLSCREEN_TAG, "FULLSCREEN_ENTER: trigger=AUTO_LANDSCAPE")
    }

    fun exitFullscreen() {
        _playerState.update { it.copy(isFullscreen = false) }
        FlowLog.d(FULLSCREEN_TAG, "FULLSCREEN_EXIT: trigger=AUTO_PORTRAIT")
    }

    companion object {
        private const val PLAYER_TAG     = "MediaFlow.Player"
        private const val FULLSCREEN_TAG = "MediaFlow.Fullscreen"
    }
}
