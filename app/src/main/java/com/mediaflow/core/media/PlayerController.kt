package com.mediaflow.core.media

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.mediaflow.domain.model.PlayerState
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
    }

    private fun syncState() {
        val c = controller ?: return
        val domainItem = c.currentMediaItem?.mediaId?.let { id ->
            domainQueue.find { it.id == id }
        }
        _playerState.update {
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
            )
        }
    }

    override fun setQueue(items: List<DomainMediaItem>, startIndex: Int) {
        val c = controller ?: return
        domainQueue = items
        c.setMediaItems(items.map { it.toExoMediaItem() }, startIndex, 0L)
        c.prepare()
        c.play()
    }

    override fun play(mediaItem: DomainMediaItem) = setQueue(listOf(mediaItem), 0)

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
}
