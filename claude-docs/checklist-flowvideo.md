# FlowVideo — Plan de Implementación
> Feature: Soporte de video HD en MediaFlow Player  
> Versión: 1.0 | Estado: Listo para implementar  
> Prerrequisito: Fase 4 (Google Drive stream) completada

---

## Índice

1. [Contexto y decisiones de diseño](#1-contexto-y-decisiones-de-diseño)
2. [Impacto en arquitectura existente](#2-impacto-en-arquitectura-existente)
3. [ADR: Video cache-first vs stream directo](#3-adr-video-cache-first-vs-stream-directo)
4. [Cambios al modelo de datos — Migration_2_3](#4-cambios-al-modelo-de-datos--migration_2_3)
5. [Cambios al dominio](#5-cambios-al-dominio)
6. [Cambios a la capa Data](#6-cambios-a-la-capa-data)
7. [Cambios al Service Layer](#7-cambios-al-service-layer)
8. [Cambios a la UI](#8-cambios-a-la-ui)
9. [Política de caché separada (audio 500MB / video 1.5GB)](#9-política-de-caché-separada)
10. [Permisos adicionales](#10-permisos-adicionales)
11. [Checklist de implementación — orden obligatorio](#11-checklist-de-implementación)
12. [Plan de pruebas por capa](#12-plan-de-pruebas-por-capa)
13. [Logs de verificación](#13-logs-de-verificación)
14. [Qué NO hace FlowVideo](#14-qué-no-hace-flowvideo)

---

## 1. Contexto y decisiones de diseño

### Decisiones tomadas (no reabrir)

| # | Decisión | Valor |
|---|----------|-------|
| D-1 | Fuente de video | Archivos locales + Google Drive |
| D-2 | Estrategia de reproducción Drive | **Cache-first**: descargar al caché antes de reproducir |
| D-3 | Presupuesto de caché | Audio: **500 MB** · Video: **1.5 GB** (separados, configurables) |
| D-4 | Fullscreen | Landscape automático al rotar + botón manual de fullscreen |
| D-5 | Android Auto con video | Degradación automática a solo audio; video nunca en Auto |
| D-6 | Background con video | Video se pausa; audio continúa |
| D-7 | Motor de reproducción | ExoPlayer (Media3) ya existente — sin cambio de stack |

### Formatos de video soportados

Los mismos que ya declara el CLAUDE.md y soporta ExoPlayer nativamente:

```
MP4 (H.264/H.265), MKV (H.264/H.265), WebM (VP8/VP9), MOV (H.264)
Resolución máxima: hardware-dependent (ExoPlayer delega al codec del dispositivo)
```

---

## 2. Impacto en arquitectura existente

### Archivos nuevos (solo FlowVideo)

```
domain/model/         → MediaType.kt (enum)
domain/usecase/cache/ → GetVideoCacheStatsUseCase.kt
                      → ClearExpiredVideoCacheUseCase.kt
domain/usecase/video/ → PrepareVideoUseCase.kt  (cache-first para Drive)
data/cache/           → VideoCacheDataSource.kt
                      → VideoCacheSyncWorker.kt
ui/feature/player/    → VideoPlayerScreen.kt
                      → VideoSurface.kt (composable con AndroidView)
ui/feature/player/    → FullscreenController.kt
ui/feature/settings/  → VideoCacheSettingsSection.kt (nueva sección en SettingsScreen)
```

### Archivos modificados (cambios quirúrgicos)

```
domain/model/MediaItem.kt          → + mediaType: MediaType
domain/model/PlayerState.kt        → + videoSize: VideoSize?, isFullscreen: Boolean
data/local/entity/MediaEntity.kt   → + media_type: String (Migration_2_3)
data/local/entity/CacheEntry.kt    → + cache_type: String CHECK IN ('AUDIO','VIDEO')
data/local/dao/MediaDao.kt         → + getVideoItems(), getLocalVideoItems()
data/local/dao/CacheDao.kt         → + getAudioCacheSize(), getVideoCacheSize()
data/local/database/AppDatabase.kt → versión 2 → 3, Migration_2_3
data/mediastore/LocalMediaDataSource.kt → + scanVideoFiles()
data/cache/CacheDataSource.kt      → separar contadores audio/video
core/media/MediaFlowPlaybackService.kt → política background video→audio-only
core/media/PlayerController.kt     → + videoSurfaceView, + toggleFullscreen()
core/di/PlayerModule.kt            → proveedor de VideoSurface scope
ui/feature/player/PlayerScreen.kt  → routing audio vs video UI
ui/feature/player/PlayerViewModel.kt → + fullscreen state, + videoSize state
ui/feature/settings/SettingsViewModel.kt → + videoCacheLimit
ui/feature/library/LibraryScreen.kt → ítems de video en lista local
```

### Archivos que NO se tocan

```
DriveAuthManager.kt, DriveApiClient.kt, DrivePollingSource.kt  — Drive stream no cambia
RadioBrowserApiClient.kt y todo el stack de radio              — no relacionado
AppNavGraph.kt, Routes.kt                                      — sin nueva ruta
MediaLibraryService browse tree                                — video no aparece en Auto
```

---

## 3. ADR: Video cache-first vs stream directo

```
ADR-010: Estrategia de reproducción de video desde Drive

Estado: Aceptado
Fecha: [fecha de implementación]

Contexto:
Los archivos de video son significativamente más grandes que audio (100MB–4GB típico).
El stream directo autenticado usado para audio genera buffering frecuente en video HD,
degrada la experiencia y consume batería por re-autenticaciones frecuentes.

Opciones consideradas:
1. Stream directo (igual que audio) — simple, sin espera inicial, consume mucha red en uso repetido
2. Cache-first — descarga completa antes de reproducir, espera inicial, reproducción fluida garantizada
3. Adaptive (stream si buena red, caché si no) — complejo, requiere detección de red en tiempo real

Decisión: Cache-first (opción 2)

Razón:
- Video HD requiere bitrate sostenido que el stream OAuth de Drive no garantiza
- El usuario explícitamente eligió caché como estrategia
- Simplifica la implementación: mismo OkHttp + mismo DriveDataSourceFactory, solo descarga primero
- ExoPlayer puede reproducir desde archivo local sin modificar MediaSession ni MediaLibraryService

Consecuencias:
- PrepareVideoUseCase necesita mostrar progreso de descarga antes de permitir play
- UI necesita estado "descargando X%" antes de estado "reproduciendo"
- CacheDataSource maneja quota separada para video (1.5GB por defecto)
- Si el usuario cancela durante la descarga, el archivo parcial se elimina
```

---

## 4. Cambios al modelo de datos — Migration_2_3

### Nuevas columnas

```kotlin
// data/local/entity/MediaEntity.kt — agregar campo
@ColumnInfo(name = "media_type", defaultValue = "AUDIO")
val mediaType: String = "AUDIO"  // CHECK IN ('AUDIO', 'VIDEO')

// data/local/entity/CacheEntry.kt — agregar campo
@ColumnInfo(name = "cache_type", defaultValue = "AUDIO")
val cacheType: String = "AUDIO"  // CHECK IN ('AUDIO', 'VIDEO')
```

### Migration_2_3.kt

```kotlin
// data/local/database/Migration_2_3.kt
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL(
            "ALTER TABLE media_items ADD COLUMN media_type TEXT NOT NULL DEFAULT 'AUDIO'"
        )
        database.execSQL(
            "ALTER TABLE cache_entries ADD COLUMN cache_type TEXT NOT NULL DEFAULT 'AUDIO'"
        )
        database.execSQL(
            "CREATE INDEX IF NOT EXISTS index_media_items_media_type ON media_items(media_type)"
        )
    }
}
```

### AppDatabase.kt — actualizar versión

```kotlin
@Database(
    entities = [MediaEntity::class, PlaylistEntity::class,
                PlaylistItemEntity::class, CacheEntry::class, RadioStationEntity::class],
    version = 3,  // era 2
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    companion object {
        fun buildDatabase(context: Context) = Room.databaseBuilder(
            context, AppDatabase::class.java, "mediaflow.db"
        )
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
        .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
        .build()
    }
}
```

---

## 5. Cambios al dominio

### MediaType.kt (nuevo)

```kotlin
// domain/model/MediaType.kt
enum class MediaType {
    AUDIO, VIDEO;

    companion object {
        fun fromMimeType(mimeType: String): MediaType = when {
            mimeType.startsWith("video/") -> VIDEO
            else -> AUDIO
        }
    }
}
```

### MediaItem.kt — actualizar modelo de dominio

```kotlin
data class MediaItem(
    val id: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    val source: Source,
    val filePath: String?,
    val driveFileId: String?,
    val mimeType: String,
    val sizeBytes: Long,
    val isFavorite: Boolean,
    val lastPlayedAt: Long?,
    val mediaType: MediaType = MediaType.AUDIO  // ← nuevo, default AUDIO
)
```

### PlayerState.kt — actualizar estado del player

```kotlin
data class PlayerState(
    val isPlaying: Boolean = false,
    val currentItem: MediaItem? = null,
    val queue: List<MediaItem> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPercent: Int = 0,
    val playbackSpeed: Float = 1f,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val videoSize: VideoSize? = null,
    val isFullscreen: Boolean = false,
    val downloadProgress: Float? = null
)

// domain/model/VideoSize.kt
data class VideoSize(val width: Int, val height: Int) {
    val aspectRatio: Float get() = if (height == 0) 16f / 9f else width.toFloat() / height
    val isLandscape: Boolean get() = width > height
}
```

### PrepareVideoUseCase.kt (nuevo)

```kotlin
// domain/usecase/video/PrepareVideoUseCase.kt
class PrepareVideoUseCase @Inject constructor(
    private val cacheDataSource: CacheDataSource,
    private val driveRepository: DriveRepository
) {
    operator fun invoke(item: MediaItem): Flow<PrepareVideoResult> = when (item.source) {
        Source.LOCAL -> flowOf(PrepareVideoResult.Ready(item.filePath!!))
        Source.DRIVE -> flow {
            val cached = cacheDataSource.getCachedVideoPath(item.id)
            if (cached != null) {
                emit(PrepareVideoResult.Ready(cached))
                return@flow
            }
            driveRepository.downloadVideoToCache(item)
                .collect { progress ->
                    when (progress) {
                        is DownloadProgress.InProgress ->
                            emit(PrepareVideoResult.Downloading(progress.fraction))
                        is DownloadProgress.Complete ->
                            emit(PrepareVideoResult.Ready(progress.localPath))
                        is DownloadProgress.Error ->
                            emit(PrepareVideoResult.Error(progress.message))
                    }
                }
        }
    }
}

// domain/model/PrepareVideoResult.kt
sealed class PrepareVideoResult {
    data class Downloading(val progress: Float) : PrepareVideoResult()
    data class Ready(val localPath: String) : PrepareVideoResult()
    data class Error(val message: String) : PrepareVideoResult()
}
```

---

## 6. Cambios a la capa Data

### LocalMediaDataSource.kt — escaneo de video local

```kotlin
suspend fun scanVideoFiles(): List<MediaItem> = withContext(Dispatchers.IO) {
    val projection = arrayOf(
        MediaStore.Video.Media._ID,
        MediaStore.Video.Media.DISPLAY_NAME,
        MediaStore.Video.Media.DURATION,
        MediaStore.Video.Media.SIZE,
        MediaStore.Video.Media.DATA,
        MediaStore.Video.Media.MIME_TYPE,
        MediaStore.Video.Media.DATE_MODIFIED
    )
    val cursor = context.contentResolver.query(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        projection, null, null,
        "${MediaStore.Video.Media.DATE_ADDED} DESC"
    ) ?: return@withContext emptyList()

    val results = mutableListOf<MediaItem>()
    cursor.use {
        val idCol       = it.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
        val nameCol     = it.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
        val durationCol = it.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
        val sizeCol     = it.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
        val mimeCol     = it.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)

        while (it.moveToNext()) {
            val id  = it.getLong(idCol)
            val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
            results.add(
                MediaItem(
                    id          = "local-video-$id",
                    title       = it.getString(nameCol) ?: "Sin título",
                    artist      = null,
                    album       = null,
                    durationMs  = it.getLong(durationCol),
                    source      = Source.LOCAL,
                    filePath    = uri.toString(),
                    driveFileId = null,
                    mimeType    = it.getString(mimeCol) ?: "video/mp4",
                    sizeBytes   = it.getLong(sizeCol),
                    isFavorite  = false,
                    lastPlayedAt = null,
                    mediaType   = MediaType.VIDEO
                )
            )
        }
    }
    results
}
```

### CacheDataSource.kt — separar presupuestos audio/video

```kotlin
suspend fun getCacheSize(cacheType: String): Long = withContext(Dispatchers.IO) {
    cacheDao.getTotalSizeByType(cacheType)
}

suspend fun getCachedVideoPath(mediaId: String): String? = withContext(Dispatchers.IO) {
    cacheDao.getCacheEntry(mediaId)
        ?.takeIf { it.cacheType == "VIDEO" }
        ?.localPath
}

suspend fun registerVideoCache(mediaId: String, localPath: String, sizeBytes: Long) {
    withContext(Dispatchers.IO) {
        val entry = CacheEntry(
            mediaId      = mediaId,
            localPath    = localPath,
            downloadedAt = System.currentTimeMillis(),
            expiresAt    = System.currentTimeMillis() + VIDEO_CACHE_TTL_MS,
            sizeBytes    = sizeBytes,
            cacheType    = "VIDEO"
        )
        cacheDao.insert(entry)
    }
}

companion object {
    const val VIDEO_CACHE_TTL_MS = 30L * 24 * 60 * 60 * 1000
}
```

### CacheDao.kt — nuevas queries

```kotlin
@Query("SELECT COALESCE(SUM(size_bytes), 0) FROM cache_entries WHERE cache_type = :cacheType")
suspend fun getTotalSizeByType(cacheType: String): Long

@Query("SELECT * FROM cache_entries WHERE media_id = :mediaId LIMIT 1")
suspend fun getCacheEntry(mediaId: String): CacheEntry?

@Query("""
    SELECT ce.* FROM cache_entries ce
    INNER JOIN media_items mi ON ce.media_id = mi.id
    WHERE ce.cache_type = 'VIDEO'
    ORDER BY mi.last_played_at ASC NULLS FIRST
    LIMIT 1
""")
suspend fun getOldestVideoCacheEntry(): CacheEntry?
```

---

## 7. Cambios al Service Layer

### MediaFlowPlaybackService.kt — política background video

```kotlin
private val videoBackgroundListener = object : Player.Listener {
    override fun onVideoSizeChanged(videoSize: com.google.android.exoplayer2.video.VideoSize) {
        playerController.updateVideoSize(
            VideoSize(width = videoSize.width, height = videoSize.height)
        )
    }
}
// Agregar en onStartCommand: player.addListener(videoBackgroundListener)
```

### PlayerController.kt — surface y fullscreen

```kotlin
fun setVideoSurface(surfaceView: SurfaceView) {
    player.setVideoSurfaceView(surfaceView)
}

fun clearVideoSurface() {
    player.clearVideoSurface()
}

fun updateVideoSize(size: VideoSize) {
    _playerState.update { it.copy(videoSize = size) }
}

fun toggleFullscreen() {
    _playerState.update { it.copy(isFullscreen = !it.isFullscreen) }
}

fun enterFullscreen() {
    _playerState.update { it.copy(isFullscreen = true) }
}

fun exitFullscreen() {
    _playerState.update { it.copy(isFullscreen = false) }
}
```

---

## 8. Cambios a la UI

### VideoSurface.kt (nuevo composable)

```kotlin
@Composable
fun VideoSurface(
    playerController: PlayerController,
    aspectRatio: Float = 16f / 9f,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { context ->
            SurfaceView(context).also { surfaceView ->
                playerController.setVideoSurface(surfaceView)
            }
        },
        modifier = modifier.aspectRatio(aspectRatio)
    )

    DisposableEffect(playerController) {
        onDispose {
            playerController.clearVideoSurface()
        }
    }
}
```

### FullscreenController.kt (nuevo)

```kotlin
@Composable
fun FullscreenController(
    isFullscreen: Boolean,
    onFullscreenChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity ?: return

    val orientationObserver = remember {
        OrientationEventListener(context) { angle ->
            val isLandscape = angle in 60..120 || angle in 240..300
            onFullscreenChange(isLandscape)
        }
    }

    LaunchedEffect(Unit) { orientationObserver.enable() }
    DisposableEffect(Unit) { onDispose { orientationObserver.disable() } }

    LaunchedEffect(isFullscreen) {
        if (isFullscreen) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .apply {
                    hide(WindowInsetsCompat.Type.systemBars())
                    systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
```

### PlayerScreen.kt — routing audio vs video

```kotlin
@Composable
fun PlayerScreen(viewModel: PlayerViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()

    when {
        playerState.currentItem?.mediaType == MediaType.VIDEO ->
            VideoPlayerContent(
                playerState = playerState,
                uiState = uiState,
                onToggleFullscreen = viewModel::toggleFullscreen,
                onTogglePlay = viewModel::togglePlay,
                onSeek = viewModel::seekTo,
                onClose = viewModel::stopAndClose
            )
        else ->
            AudioPlayerContent(
                playerState = playerState,
                uiState = uiState,
                onTogglePlay = viewModel::togglePlay,
                onSeek = viewModel::seekTo,
                onNext = viewModel::skipNext,
                onPrevious = viewModel::skipPrevious
            )
    }
}

@Composable
private fun VideoPlayerContent(
    playerState: PlayerState,
    uiState: PlayerUiState,
    onToggleFullscreen: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit
) {
    FullscreenController(
        isFullscreen = playerState.isFullscreen,
        onFullscreenChange = { if (it != playerState.isFullscreen) onToggleFullscreen() }
    )

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (uiState is PlayerUiState.PreparingVideo) {
            VideoPreparingOverlay(progress = uiState.progress)
            return@Box
        }

        val aspectRatio = playerState.videoSize?.aspectRatio ?: (16f / 9f)
        VideoSurface(
            playerController = /* inyectado desde ViewModel */,
            aspectRatio = aspectRatio,
            modifier = Modifier.fillMaxWidth().align(Alignment.Center)
        )

        VideoControlsOverlay(
            isPlaying = playerState.isPlaying,
            positionMs = playerState.positionMs,
            durationMs = playerState.durationMs,
            isFullscreen = playerState.isFullscreen,
            title = playerState.currentItem?.title ?: "",
            onTogglePlay = onTogglePlay,
            onSeek = onSeek,
            onToggleFullscreen = onToggleFullscreen,
            onClose = onClose,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun VideoPreparingOverlay(progress: Float) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(64.dp),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Preparando video… ${(progress * 100).toInt()}%",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "El video se guarda en tu dispositivo para reproducción fluida",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp)
            )
        }
    }
}
```

### PlayerViewModel.kt — estado video + prepare

```kotlin
sealed class PlayerUiState {
    object Idle : PlayerUiState()
    object Playing : PlayerUiState()
    data class PreparingVideo(val progress: Float) : PlayerUiState()
    data class Error(val message: String) : PlayerUiState()
}

fun prepareAndPlayVideo(item: MediaItem) {
    viewModelScope.launch {
        prepareVideoUseCase(item).collect { result ->
            when (result) {
                is PrepareVideoResult.Downloading ->
                    _uiState.value = PlayerUiState.PreparingVideo(result.progress)
                is PrepareVideoResult.Ready -> {
                    _uiState.value = PlayerUiState.Playing
                    playerController.playFromLocalPath(result.localPath, item)
                }
                is PrepareVideoResult.Error ->
                    _uiState.value = PlayerUiState.Error(result.message)
            }
        }
    }
}

fun toggleFullscreen() {
    playerController.toggleFullscreen()
}
```

---

## 9. Política de caché separada

### Límites por tipo

| Tipo | Default | Mínimo | Máximo | Clave DataStore |
|------|---------|--------|--------|-----------------|
| Audio | 500 MB | 100 MB | 2 GB | `audio_cache_limit_bytes` |
| Video | 1.5 GB | 500 MB | 10 GB | `video_cache_limit_bytes` |

> El límite original de 2GB del CLAUDE.md se reemplaza por estos dos presupuestos separados.
> Total efectivo: 2GB (500MB + 1.5GB) — sin cambio en impacto de almacenamiento por defecto.

### Lógica de evicción en CacheSyncWorker (video)

```
Antes de descargar un video:
1. Verificar espacio libre en filesDir > 200MB
2. Calcular usage = CacheDao.getTotalSizeByType("VIDEO")
3. Si usage + videoSizeBytes > videoCacheLimit:
   a. Obtener CacheDao.getOldestVideoCacheEntry() → evict LRU
   b. Eliminar archivo físico del dispositivo
   c. Eliminar CacheEntry de Room
   d. Log: "VIDEO_CACHE_EVICT: mediaId=$id, freedBytes=$size"
   e. Repetir hasta que haya espacio suficiente
4. Proceder con la descarga
```

---

## 10. Permisos adicionales

`READ_MEDIA_VIDEO` ya está en el `AndroidManifest.xml`. Solo hay que incluirlo en la solicitud en runtime:

```kotlin
val mediaPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    arrayOf(
        Manifest.permission.READ_MEDIA_AUDIO,
        Manifest.permission.READ_MEDIA_VIDEO   // ← agregar
    )
} else {
    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}
```

---

## 11. Checklist de implementación

> **Regla crítica:** ejecutar en el orden listado. No avanzar al siguiente bloque si algún DoD del bloque anterior falla.

---

### Bloque A — Modelo de datos y migración *(base de todo)*

- [ ] **T-200** Crear `domain/model/MediaType.kt`
  - DoD: `MediaType.fromMimeType("video/mp4") == VIDEO`. Test unitario verde.

- [ ] **T-201** Agregar `mediaType: MediaType` a `MediaItem.kt` con default `AUDIO`
  - DoD: Todos los usos existentes de `MediaItem` siguen compilando sin cambios.

- [ ] **T-202** Agregar `media_type` a `MediaEntity.kt` con `defaultValue = "AUDIO"`
  - DoD: El mapper `MediaEntity.toDomain()` mapea correctamente el campo nuevo.

- [ ] **T-203** Agregar `cache_type` a `CacheEntry.kt` con `defaultValue = "AUDIO"`
  - DoD: Los registros existentes de caché de audio no se rompen.

- [ ] **T-204** Crear `Migration_2_3.kt` con ALTER TABLE para ambos campos + índice
  - DoD: Test de migración Room verde (`MigrationTestHelper`). DB v2 migra a v3 sin pérdida de datos.

- [ ] **T-205** Actualizar `AppDatabase.kt` a versión 3, agregar `MIGRATION_2_3`
  - DoD: App compila y arranca sin crash. Sin `IllegalStateException` de schema mismatch.

---

### Bloque B — Dominio video *(sin dependencias de Android)*

- [ ] **T-210** Crear `domain/model/VideoSize.kt`
  - DoD: `VideoSize(1920,1080).aspectRatio ≈ 1.777`. Test unitario verde.

- [ ] **T-211** Agregar `videoSize`, `isFullscreen`, `downloadProgress` a `PlayerState.kt`
  - DoD: `PlayerState()` crea instancia con todos los nuevos campos en sus defaults.

- [ ] **T-212** Crear `domain/model/PrepareVideoResult.kt`
  - DoD: Compila. Los tres casos cubren todos los estados posibles del cache-first.

- [ ] **T-213** Crear `domain/usecase/video/PrepareVideoUseCase.kt`
  - DoD: Test unitario verde para 3 casos: LOCAL (inmediato), DRIVE cached (inmediato), DRIVE sin caché (progreso → Ready).

- [ ] **T-214** Agregar queries nuevas a `CacheDao.kt`
  - DoD: Tests unitarios con Room in-memory verdes para las 3 queries.

---

### Bloque C — Capa Data *(depende de Bloque A)*

- [ ] **T-220** Actualizar `LocalMediaDataSource.kt` — agregar `scanVideoFiles()`
  - DoD: En dispositivo real con videos, `scanVideoFiles()` retorna lista no vacía. `mediaType == VIDEO` en todos los ítems.

- [ ] **T-221** Actualizar `MediaRepositoryImpl.kt` — incluir videos locales
  - DoD: `GetLocalMediaUseCase` retorna ítems de audio Y video.

- [ ] **T-222** Actualizar `CacheDataSource.kt` — agregar métodos de caché video
  - DoD: Los 3 métodos nuevos tienen tests unitarios verdes. Métodos de audio no cambian.

- [ ] **T-223** Crear `VideoCacheSyncWorker.kt` — evicción LRU separada para video
  - DoD: Test con `WorkManagerTestInitHelper`. Worker evicta correctamente. Log `VIDEO_CACHE_EVICT` visible.

- [ ] **T-224** Actualizar `DriveRepositoryImpl.kt` — agregar `downloadVideoToCache()` con progreso
  - DoD: Test con `MockWebServer`. Emite `InProgress` con fracciones crecientes y termina en `Complete`.

---

### Bloque D — Service Layer *(depende de Bloque B y C)*

- [ ] **T-230** Actualizar `PlayerController.kt` — 6 métodos nuevos de video
  - DoD: Compila. Los métodos existentes no cambian firma.

- [ ] **T-231** Actualizar `MediaFlowPlaybackService.kt` — política background video
  - DoD: Video pausa al ir a background. Log `VIDEO_BACKGROUND_PAUSE` visible.

- [ ] **T-232** Actualizar `PlayerModule.kt` — proveedor de surface scope
  - DoD: Sin `NullPointerException` al navegar a `PlayerScreen` con ítem de video.

---

### Bloque E — UI *(depende de Bloque D)*

- [ ] **T-240** Crear `VideoSurface.kt`
  - DoD: `DisposableEffect` se invoca al desmontar (verificar con log).

- [ ] **T-241** Crear `FullscreenController.kt`
  - DoD: Rotar a landscape → fullscreen activa. Rotar a portrait → desactiva. Botón manual → alterna.

- [ ] **T-242** Crear `VideoPlayerContent` y `VideoPreparingOverlay` en `PlayerScreen.kt`
  - DoD: Audio → `AudioPlayerContent` sin cambios. Video → `VideoPlayerContent` con surface.

- [ ] **T-243** Actualizar `PlayerViewModel.kt` — `prepareAndPlayVideo()`, `toggleFullscreen()`, `PreparingVideo`
  - DoD: Test unitario verde para flujo completo. VIDEO Drive emite `PreparingVideo` → `Playing`. LOCAL emite directamente `Playing`.

- [ ] **T-244** Actualizar `LibraryScreen.kt` — ítems de video con ícono diferenciador
  - DoD: Tab Local muestra videos con ícono de video. Audios mantienen ícono de audio.

- [ ] **T-245** Crear `VideoCacheSettingsSection.kt` e integrar en `SettingsScreen.kt`
  - DoD: Ajustes muestra "Caché de audio" (500MB) y "Caché de video" (1.5GB). Cambio persiste en DataStore.

---

### Bloque F — Integración y ajuste final

- [ ] **T-250** Actualizar `ScanLocalLibraryUseCase.kt` — delta scan de video junto al de audio
  - DoD: Agregar video a galería → aparece en biblioteca al reabrir app.

- [ ] **T-251** Verificar que `MiniPlayer` se oculta en fullscreen de video
  - DoD: En fullscreen, MiniPlayer oculto. Al salir de fullscreen, reaparece.

- [ ] **T-252** Verificar que Android Auto NO muestra ítems de video
  - DoD: Browse tree de Auto solo lista `mediaType == AUDIO`. Verificar con DHU emulador.

- [ ] **T-253** Actualizar `CLAUDE.md` — marcar FlowVideo ✅, actualizar tabla de caché
  - DoD: `CLAUDE.md` actualizado y commiteado.

---

## 12. Plan de pruebas por capa

### Tests unitarios — Domain

```kotlin
// MediaTypeTest.kt (T-200)
class MediaTypeTest {
    @Test fun `fromMimeType retorna VIDEO para video mp4`() =
        assertEquals(MediaType.VIDEO, MediaType.fromMimeType("video/mp4"))
    @Test fun `fromMimeType retorna VIDEO para video mkv`() =
        assertEquals(MediaType.VIDEO, MediaType.fromMimeType("video/x-matroska"))
    @Test fun `fromMimeType retorna AUDIO para audio mpeg`() =
        assertEquals(MediaType.AUDIO, MediaType.fromMimeType("audio/mpeg"))
    @Test fun `fromMimeType retorna AUDIO para tipo desconocido`() =
        assertEquals(MediaType.AUDIO, MediaType.fromMimeType("application/octet-stream"))
}

// VideoSizeTest.kt (T-210)
class VideoSizeTest {
    @Test fun `aspectRatio calcula correctamente para 1920x1080`() =
        assertEquals(16f / 9f, VideoSize(1920, 1080).aspectRatio, 0.001f)
    @Test fun `isLandscape retorna true cuando width mayor a height`() =
        assertTrue(VideoSize(1920, 1080).isLandscape)
    @Test fun `aspectRatio retorna 16-9 cuando height es cero`() =
        assertEquals(16f / 9f, VideoSize(100, 0).aspectRatio, 0.001f)
}

// PrepareVideoUseCaseTest.kt (T-213)
class PrepareVideoUseCaseTest {
    private val fakeDriveRepository = FakeDriveRepository()
    private val fakeCacheDataSource = FakeCacheDataSource()
    private val useCase = PrepareVideoUseCase(fakeCacheDataSource, fakeDriveRepository)

    @Test fun `video LOCAL retorna Ready inmediatamente`() = runTest {
        val localItem = testVideoItem(source = Source.LOCAL, filePath = "/sdcard/test.mp4")
        val result = useCase(localItem).first()
        assertIs<PrepareVideoResult.Ready>(result)
        assertEquals("/sdcard/test.mp4", result.localPath)
    }

    @Test fun `video DRIVE cacheado retorna Ready inmediatamente`() = runTest {
        val driveItem = testVideoItem(source = Source.DRIVE, driveFileId = "drive-123")
        fakeCacheDataSource.setCachedVideo(driveItem.id, "/cache/video.mp4")
        val result = useCase(driveItem).first()
        assertIs<PrepareVideoResult.Ready>(result)
    }

    @Test fun `video DRIVE sin cache emite Downloading luego Ready`() = runTest {
        val driveItem = testVideoItem(source = Source.DRIVE, driveFileId = "drive-456")
        val results = useCase(driveItem).toList()
        assertTrue(results.any { it is PrepareVideoResult.Downloading })
        assertIs<PrepareVideoResult.Ready>(results.last())
    }

    @Test fun `video DRIVE con error de red emite Error`() = runTest {
        val driveItem = testVideoItem(source = Source.DRIVE, driveFileId = "drive-error")
        fakeDriveRepository.setDownloadError("drive-error", "Sin conexión")
        val result = useCase(driveItem).last()
        assertIs<PrepareVideoResult.Error>(result)
    }
}
```

### Tests unitarios — Data (Room in-memory)

```kotlin
// CacheDaoVideoTest.kt (T-214)
@RunWith(AndroidJUnit4::class)
class CacheDaoVideoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: CacheDao

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), AppDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.cacheDao()
    }

    @After fun teardown() = db.close()

    @Test fun `getTotalSizeByType retorna 0 cuando no hay entradas`() = runTest {
        assertEquals(0L, dao.getTotalSizeByType("VIDEO"))
    }

    @Test fun `getTotalSizeByType suma solo entradas del tipo solicitado`() = runTest {
        dao.insert(buildCacheEntry("v1", "VIDEO", 500_000L))
        dao.insert(buildCacheEntry("v2", "VIDEO", 300_000L))
        dao.insert(buildCacheEntry("a1", "AUDIO", 100_000L))
        assertEquals(800_000L, dao.getTotalSizeByType("VIDEO"))
        assertEquals(100_000L, dao.getTotalSizeByType("AUDIO"))
    }
}
```

### Tests unitarios — ViewModel

```kotlin
// PlayerViewModelVideoTest.kt (T-243)
@ExperimentalCoroutinesApi
class PlayerViewModelVideoTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val fakePrepareVideo: PrepareVideoUseCase = mockk()
    private val fakePlayerController: PlayerController = mockk(relaxed = true)
    private lateinit var viewModel: PlayerViewModel

    @Before fun setup() {
        every { fakePlayerController.playerState } returns MutableStateFlow(PlayerState())
        viewModel = PlayerViewModel(fakePlayerController, fakePrepareVideo)
    }

    @Test fun `prepareAndPlayVideo emite PreparingVideo durante descarga`() = runTest {
        val item = testVideoItem(source = Source.DRIVE)
        every { fakePrepareVideo(item) } returns flow {
            emit(PrepareVideoResult.Downloading(0.3f))
            emit(PrepareVideoResult.Downloading(0.7f))
            emit(PrepareVideoResult.Ready("/cache/video.mp4"))
        }
        viewModel.prepareAndPlayVideo(item)
        advanceUntilIdle()
        verify { fakePlayerController.playFromLocalPath("/cache/video.mp4", item) }
    }

    @Test fun `toggleFullscreen delega al PlayerController`() {
        viewModel.toggleFullscreen()
        verify { fakePlayerController.toggleFullscreen() }
    }
}
```

### Tests de integración — Migration_2_3

```kotlin
// MigrationTest.kt (T-204)
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test fun `migration_2_3 agrega campos sin perder datos existentes`() {
        helper.createDatabase(TEST_DB, 2).apply {
            execSQL("INSERT INTO media_items (id, title, source, ...) VALUES ('1', 'Test', 'AUDIO', ...)")
            close()
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 3, true, MIGRATION_2_3)
        val cursor = db.query("SELECT media_type FROM media_items WHERE id = '1'")
        cursor.moveToFirst()
        assertEquals("AUDIO", cursor.getString(0))
        cursor.close()
    }
}
```

---

## 13. Logs de verificación

```kotlin
// core/util/LogTags.kt — agregar
object LogTags {
    const val DRIVE       = "MediaFlow.Drive"
    const val CACHE       = "MediaFlow.Cache"
    const val PLAYER      = "MediaFlow.Player"
    const val VIDEO       = "MediaFlow.Video"
    const val VIDEO_CACHE = "MediaFlow.VideoCache"
    const val FULLSCREEN  = "MediaFlow.Fullscreen"
}
```

### Puntos de log obligatorios

```
// VideoCacheSyncWorker
D/MediaFlow.VideoCache: VIDEO_CACHE_CHECK: mediaId=$id, required=${sizeBytes}B, used=${usedBytes}B, limit=${limitBytes}B
D/MediaFlow.VideoCache: VIDEO_CACHE_EVICT: evicting mediaId=$evictedId, freed=${freedBytes}B
D/MediaFlow.VideoCache: VIDEO_DOWNLOAD_START: mediaId=$id, driveFileId=$driveFileId, sizeBytes=$sizeBytes
D/MediaFlow.VideoCache: VIDEO_DOWNLOAD_PROGRESS: mediaId=$id, progress=${(fraction*100).toInt()}%
D/MediaFlow.VideoCache: VIDEO_DOWNLOAD_COMPLETE: mediaId=$id, localPath=$path, durationMs=$duration
E/MediaFlow.VideoCache: VIDEO_DOWNLOAD_ERROR: mediaId=$id, error=$message

// PrepareVideoUseCase
D/MediaFlow.Video: VIDEO_PREPARE_START: mediaId=$id, source=$source
D/MediaFlow.Video: VIDEO_CACHE_HIT: mediaId=$id, localPath=$path
D/MediaFlow.Video: VIDEO_CACHE_MISS: mediaId=$id, starting download
D/MediaFlow.Video: VIDEO_READY: mediaId=$id, localPath=$path

// PlayerController
D/MediaFlow.Player: VIDEO_SURFACE_ATTACHED: surfaceView=$surfaceView
D/MediaFlow.Player: VIDEO_SURFACE_CLEARED
D/MediaFlow.Player: VIDEO_SIZE_CHANGED: width=$width, height=$height, aspectRatio=$aspectRatio
D/MediaFlow.Fullscreen: FULLSCREEN_ENTER: trigger=$trigger (MANUAL|AUTO_LANDSCAPE)
D/MediaFlow.Fullscreen: FULLSCREEN_EXIT: trigger=$trigger (MANUAL|AUTO_PORTRAIT|BACK_PRESS)

// MediaFlowPlaybackService
D/MediaFlow.Player: VIDEO_BACKGROUND_PAUSE: mediaId=$id
D/MediaFlow.Player: VIDEO_FOREGROUND_RESUME: mediaId=$id

// ScanLocalLibraryUseCase
D/MediaFlow.Video: VIDEO_SCAN_START
D/MediaFlow.Video: VIDEO_SCAN_COMPLETE: added=$added, updated=$updated, deleted=$deleted, durationMs=$ms
```

### Secuencia esperada al reproducir video Drive por primera vez

```
D/MediaFlow.Video: VIDEO_PREPARE_START: mediaId=video-abc123, source=DRIVE
D/MediaFlow.Video: VIDEO_CACHE_MISS: mediaId=video-abc123, starting download
D/MediaFlow.VideoCache: VIDEO_CACHE_CHECK: mediaId=video-abc123, required=150MB, used=200MB, limit=1536MB
D/MediaFlow.VideoCache: VIDEO_DOWNLOAD_START: mediaId=video-abc123, driveFileId=1BxK..., sizeBytes=157286400
D/MediaFlow.VideoCache: VIDEO_DOWNLOAD_PROGRESS: mediaId=video-abc123, progress=25%
D/MediaFlow.VideoCache: VIDEO_DOWNLOAD_PROGRESS: mediaId=video-abc123, progress=50%
D/MediaFlow.VideoCache: VIDEO_DOWNLOAD_PROGRESS: mediaId=video-abc123, progress=75%
D/MediaFlow.VideoCache: VIDEO_DOWNLOAD_COMPLETE: mediaId=video-abc123, localPath=/data/.../cache/video-abc123.mp4, durationMs=4200
D/MediaFlow.Video: VIDEO_READY: mediaId=video-abc123, localPath=/data/.../cache/video-abc123.mp4
D/MediaFlow.Player: VIDEO_SURFACE_ATTACHED: surfaceView=android.view.SurfaceView@...
D/MediaFlow.Player: VIDEO_SIZE_CHANGED: width=1920, height=1080, aspectRatio=1.7777778
```

---

## 14. Qué NO hace FlowVideo

```
❌ No streaming adaptativo (HLS/DASH) — video se descarga completo antes de reproducir
❌ No subtítulos (.srt, .vtt) — fuera de alcance v1
❌ No HDR/Dolby Vision — hardware-dependent, sin gestión explícita
❌ No Picture-in-Picture (PiP) — fuera de alcance v1
❌ No reproducción de video en Android Auto — degradación a audio siempre
❌ No reproducción de video en Wear OS — Wear OS solo controla audio
❌ No playlist de video — playlists aceptan cualquier MediaItem, sin listas específicas de video
❌ No casting (Chromecast) — fuera de alcance v1
❌ No descarga de video local (ya está en el dispositivo)
❌ No edición o trimming de video
❌ No streaming externo (YouTube, URLs no autenticadas)
```

---

*FlowVideo v1.0 — rama `feature/flowVideo` · Prerrequisito: Fase 4 (Drive stream audio) completada*
