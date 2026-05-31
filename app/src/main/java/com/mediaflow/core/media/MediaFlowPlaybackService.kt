package com.mediaflow.core.media

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.mediaflow.core.util.FlowLog
import com.mediaflow.domain.model.MediaType
import com.mediaflow.domain.usecase.media.GetLocalMediaUseCase
import com.mediaflow.domain.usecase.radio.GetNationalPresetsUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.mediaflow.domain.model.MediaItem as DomainMediaItem

@AndroidEntryPoint
class MediaFlowPlaybackService : MediaLibraryService() {

    // Mismo ExoPlayer singleton que usa PlayerController — inyectado por Hilt
    @Inject lateinit var player: ExoPlayer
    @Inject lateinit var nationalPresetsUseCase: GetNationalPresetsUseCase
    @Inject lateinit var getLocalMediaUseCase: GetLocalMediaUseCase

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var cachedAudioItems: List<DomainMediaItem> = emptyList()
    private lateinit var mediaSession: MediaLibrarySession

    private val videoListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            FlowLog.d(TAG, "VIDEO_SIZE_CHANGED: ${videoSize.width}x${videoSize.height}")
        }
    }

    override fun onCreate() {
        super.onCreate()
        player.addListener(videoListener)
        mediaSession = MediaLibrarySession.Builder(this, player, LibraryCallback()).build()

        serviceScope.launch {
            getLocalMediaUseCase().collect { items ->
                cachedAudioItems = items.filter { it.mediaType == MediaType.AUDIO }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = mediaSession

    override fun onDestroy() {
        serviceScope.cancel()
        player.removeListener(videoListener)
        mediaSession.release()
        // NO llamar player.release() — PlayerController (singleton) sigue usándolo
        super.onDestroy()
    }

    // ── Android Auto browse tree ──────────────────────────────────────────────

    @OptIn(UnstableApi::class)
    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(browseNode("ROOT", "MediaFlow"), params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val children: ImmutableList<MediaItem> = when (parentId) {
                "ROOT" -> ImmutableList.of(
                    browseNode("recent",    "Recientes"),
                    browseNode("library",   "Biblioteca"),
                    browseNode("playlists", "Playlists"),
                    browseNode("radio",     "Radio"),
                )
                "library" -> ImmutableList.copyOf(
                    cachedAudioItems
                        .drop(page * pageSize)
                        .take(pageSize)
                        .map { it.toAutoMediaItem() }
                )
                "radio" -> ImmutableList.copyOf(
                    nationalPresetsUseCase().map { station ->
                        MediaItem.Builder()
                            .setMediaId("radio:${station.id}")
                            .setUri(station.streamUrl)
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle(station.name.take(120))
                                    .setArtist(station.country)
                                    .setIsPlayable(true)
                                    .setIsBrowsable(false)
                                    .build()
                            )
                            .build()
                    }
                )
                else -> ImmutableList.of()
            }
            return Futures.immediateFuture(LibraryResult.ofItemList(children, params))
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> =
            Futures.immediateFuture(LibraryResult.ofVoid())
    }

    companion object {
        private const val TAG = "MediaFlow.Player"
    }

    private fun browseNode(id: String, title: String): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build()
        )
        .build()

    private fun DomainMediaItem.toAutoMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setUri(filePath)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title.take(120))
                .setArtist(artist)
                .setAlbumTitle(album)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .build()
        )
        .build()
}
