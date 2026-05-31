package com.mediaflow.core.media

import android.content.ComponentName
import android.content.Context
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.mediaflow.core.util.FlowLog
import com.mediaflow.domain.model.MediaType
import com.mediaflow.domain.model.PlayerState
import com.mediaflow.domain.model.VideoSize
import com.mediaflow.domain.repository.PlayerRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton
import com.mediaflow.domain.model.MediaItem as DomainMediaItem

@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
) : PlayerRepository {

    private var controller: MediaController? = null
    private var domainQueue: List<DomainMediaItem> = emptyList()
    private var videoWasPausedForBackground = false
    private val surfaceCallbacks = mutableMapOf<SurfaceView, SurfaceHolder.Callback>()

    private val _playerState = MutableStateFlow(PlayerState())
    override val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    init {
        val token = SessionToken(
            context,
            ComponentName(context, MediaFlowPlaybackService::class.java),
        )
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                try {
                    controller = future.get().also { it.addListener(playerListener) }
                } catch (_: Exception) {}
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = syncState()
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) = syncState()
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

    private fun syncState() {
        val c = controller ?: return
        val domainItem = c.currentMediaItem?.mediaId?.let { id ->
            domainQueue.find { it.id == id }
        }
        _playerState.update { current ->
            PlayerState(
                isPlaying       = c.isPlaying,
                currentItem     = domainItem,
                queue           = domainQueue,
                currentIndex    = c.currentMediaItemIndex,
                positionMs      = c.currentPosition,
                durationMs      = c.duration.coerceAtLeast(0L),
                bufferedPercent = c.bufferedPercentage,
                playbackSpeed   = c.playbackParameters.speed,
                repeatMode      = c.repeatMode.toDomainRepeatMode(),
                shuffleEnabled  = c.shuffleModeEnabled,
                isLoading       = c.playbackState == Player.STATE_BUFFERING,
                // preserve video-specific fields across sync
                videoSize       = current.videoSize,
                isFullscreen    = current.isFullscreen,
                downloadProgress = current.downloadProgress,
            )
        }
    }

    // ── Playback ─────────────────────────────────────────────────────────────

    override fun setQueue(items: List<DomainMediaItem>, startIndex: Int) {
        val c = controller ?: return
        domainQueue = items
        c.setMediaItems(items.map { it.toExoMediaItem() }, startIndex, 0L)
        c.prepare()
        c.play()
    }

    override fun play(mediaItem: DomainMediaItem) = setQueue(listOf(mediaItem), 0)

    fun playFromLocalPath(localPath: String, item: DomainMediaItem) {
        setQueue(listOf(item.copy(filePath = localPath)), 0)
    }

    override fun pause() { controller?.pause() }
    override fun resume() { controller?.play() }
    override fun seekTo(positionMs: Long) { controller?.seekTo(positionMs) }
    override fun skipNext() { controller?.seekToNextMediaItem() }
    override fun skipPrevious() { controller?.seekToPreviousMediaItem() }

    override fun toggleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncState()
    }

    override fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
        syncState()
    }

    // ── Video surface ─────────────────────────────────────────────────────────

    fun setVideoSurface(surfaceView: SurfaceView) {
        val callback = object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                controller?.setVideoSurface(holder.surface)
                if (videoWasPausedForBackground) {
                    controller?.play()
                    videoWasPausedForBackground = false
                    FlowLog.d(PLAYER_TAG, "VIDEO_FOREGROUND_RESUME: mediaId=${_playerState.value.currentItem?.id}")
                }
            }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
            override fun surfaceDestroyed(holder: SurfaceHolder) {}
        }
        surfaceCallbacks[surfaceView]?.let { surfaceView.holder.removeCallback(it) }
        surfaceCallbacks[surfaceView] = callback
        surfaceView.holder.addCallback(callback)
        // fast path: surface already valid when composable recomposes
        surfaceView.holder.surface?.takeIf { it.isValid }?.let { surface ->
            controller?.setVideoSurface(surface)
            if (videoWasPausedForBackground) {
                controller?.play()
                videoWasPausedForBackground = false
            }
        }
        FlowLog.d(PLAYER_TAG, "VIDEO_SURFACE_ATTACHED: surfaceView=$surfaceView")
    }

    fun clearVideoSurface() {
        val current = _playerState.value.currentItem
        if (current?.mediaType == MediaType.VIDEO && controller?.isPlaying == true) {
            FlowLog.d(PLAYER_TAG, "VIDEO_BACKGROUND_PAUSE: mediaId=${current.id}")
            controller?.pause()
            videoWasPausedForBackground = true
        }
        controller?.clearVideoSurface()
        FlowLog.d(PLAYER_TAG, "VIDEO_SURFACE_CLEARED")
    }

    // ── Video state ───────────────────────────────────────────────────────────

    fun updateVideoSize(size: VideoSize) {
        _playerState.update { it.copy(videoSize = size) }
        FlowLog.d(PLAYER_TAG, "VIDEO_SIZE_CHANGED: width=${size.width}, height=${size.height}, aspectRatio=${size.aspectRatio}")
    }

    fun toggleFullscreen() {
        val entering = !_playerState.value.isFullscreen
        _playerState.update { it.copy(isFullscreen = entering) }
        if (entering)
            FlowLog.d(FULLSCREEN_TAG, "FULLSCREEN_ENTER: trigger=MANUAL")
        else
            FlowLog.d(FULLSCREEN_TAG, "FULLSCREEN_EXIT: trigger=MANUAL")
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
        private const val PLAYER_TAG    = "MediaFlow.Player"
        private const val FULLSCREEN_TAG = "MediaFlow.Fullscreen"
    }
}
