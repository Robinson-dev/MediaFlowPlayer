# CLAUDE.md — MediaFlow Player
> Contexto maestro para Claude Code. Leer completo antes de cualquier acción.

---

## Qué es este proyecto

**MediaFlow** es una app Android de reproducción de audio/video con fuentes duales:
archivos locales del dispositivo y archivos alojados en Google Drive.
Soporta reproducción en background, Android Auto, Wear OS, playlists,
y caché inteligente de favoritos desde Drive.

---

## Stack tecnológico — NO negociable

| Capa | Tecnología | Versión mínima |
|---|---|---|
| Lenguaje | Kotlin | 2.0+ |
| UI | Jetpack Compose + Material 3 | BOM 2024.09+ |
| Reproducción | Media3 (ExoPlayer) | 1.4+ |
| Background media | **MediaLibraryService** (Media3) | — |
| DI | Hilt | 2.52+ |
| Local DB | Room + WAL mode | 2.6+ |
| Async | Kotlin Coroutines + Flow | 1.8+ |
| Auth | Google Credential Manager | androidx.credentials 1.3+ |
| Drive | Google Drive API v3 | — |
| Background sync | WorkManager | 2.9+ |
| Navigation | Navigation 3 (Jetpack) | ver SKILL navigation-3 |
| JSON | kotlinx.serialization | 1.7.3+ |
| Min SDK | 26 (Android 8.0) | — |
| Target SDK | 35 | — |
| AGP | 9.x | ver SKILL agp-9-upgrade |

---

## Arquitectura — Clean Architecture + MVVM

```
UI Layer        →  Compose Screens + ViewModels (StateFlow)
Domain Layer    →  UseCases + Entities + Repository interfaces (sin Android)
Data Layer      →  Repository impls + DataSources (Room, Drive API, MediaStore)
Service Layer   →  MediaLibraryService (extiende MediaSessionService), CacheSyncWorker
```

**Regla de dependencia estricta:** Data → Domain ← UI. Domain NO importa nada de Android.

---

## Estructura de paquetes

```
com.mediaflow/
├── core/
│   ├── di/                        # AppModule, DatabaseModule, NetworkModule, AuthModule, PlayerModule, RepositoryModule, RadioModule (@RadioApi qualifier aquí)
│   ├── media/                     # MediaFlowPlaybackService, PlayerController (singleton)
│   ├── network/                   # OkHttp con OAuthAuthenticator para Drive
│   ├── security/                  # TokenManager (EncryptedSharedPreferences)
│   └── util/                      # Result<T>, Extensions, Constants
│
├── data/
│   ├── local/
│   │   ├── dao/                   # MediaDao, PlaylistDao, CacheDao, RadioStationDao
│   │   ├── entity/                # MediaEntity, PlaylistEntity, PlaylistItemEntity, CacheEntry, RadioStationEntity
│   │   ├── mapper/                # Entity ↔ Domain mappers
│   │   └── database/              # AppDatabase.kt (WAL, versión 2), Migration_1_2.kt
│   ├── mediastore/                # LocalMediaDataSource (MediaStore API)
│   ├── drive/
│   │   ├── DriveApiClient.kt      # Drive API v3 wrapper
│   │   ├── DriveAuthManager.kt    # Google Credential Manager + Authorization
│   │   └── DrivePollingSource.kt  # Flow<List<DriveFile>> con retry + backoff
│   ├── radio/                     # RadioBrowserApiClient, RadioBrowserDto.kt, RadioStationMapper.kt — OkHttp + kotlinx.serialization, sin OAuth
│   ├── cache/                     # CacheDataSource, CacheSyncWorker
│   └── repository/                # MediaRepositoryImpl, DriveRepositoryImpl, PlaylistRepositoryImpl, RadioRepositoryImpl
│
├── domain/
│   ├── model/                     # MediaItem, Playlist, DriveFile, Source, PlayerState, RadioStation
│   ├── repository/                # MediaRepository, DriveRepository, PlaylistRepository, RadioRepository (interfaces)
│   └── usecase/
│       ├── media/                 # GetLocalMediaUseCase, ScanLocalLibraryUseCase
│       ├── drive/                 # GetDriveMediaUseCase, ObserveDriveChangesUseCase, GetDriveStreamUrlUseCase
│       ├── player/                # PlayMediaUseCase, GetPlayerStateUseCase
│       ├── playlist/              # GetPlaylistsUseCase, CreatePlaylistUseCase, AddToPlaylistUseCase
│       ├── radio/                 # SearchRadioStationsUseCase, GetRadioByGenreUseCase, GetFavoriteRadiosUseCase, ToggleRadioFavoriteUseCase, PlayRadioUseCase
│       └── cache/                 # SyncFavoritesUseCase, ClearExpiredCacheUseCase, GetCacheStatsUseCase
│
└── ui/
    ├── theme/                     # Color.kt, Type.kt, Shape.kt, Spacing.kt, Theme.kt
    ├── navigation/                # AppNavGraph.kt, Routes.kt (Navigation 3)
    ├── components/                # MiniPlayer, RadioStationCard, MediaCard, PlaylistChip
    └── feature/
        ├── library/               # LibraryScreen (tabs: Local·Drive·Playlists + Radio→navega) + LibraryViewModel
        ├── drive/                 # DriveScreen + DriveViewModel
        ├── player/                # PlayerScreen + PlayerViewModel
        ├── playlist/              # PlaylistScreen + PlaylistViewModel
        ├── radio/                 # RadioScreen (tabs: Buscar·Género·Favoritos) + RadioViewModel + RadioUiState
        ├── search/                # SearchScreen + SearchViewModel
        └── settings/              # SettingsScreen + SettingsViewModel
```

---

## Entidades Room — versión actual

**v1** → media_items, playlists, playlist_items, cache_entries
**v2** → + radio_stations (Migration_1_2, Bloque K de Fase 2.5)

```kotlin
// media_items
id: String (UUID, PK)
title: String
artist: String?
album: String?
duration_ms: Long
source: String            // CHECK IN ('LOCAL','DRIVE')
file_path: String?        // local: URI absoluta; null para DRIVE
drive_file_id: String?    // null para LOCAL
mime_type: String
size_bytes: Long
is_favorite: Boolean DEFAULT false
last_played_at: Long?
file_modified_at: Long?   // ← NUEVO: timestamp de modificación del archivo (LOCAL only)
                          //   usado por ScanLocalLibraryUseCase para delta scan
created_at: Long

// playlists
id: String (UUID, PK)
name: String
created_at: Long
updated_at: Long

// playlist_items  (junction many-to-many)
playlist_id: String (FK → playlists.id, CASCADE DELETE)
media_id: String    (FK → media_items.id, CASCADE DELETE)
position: Int
PK compuesta: (playlist_id, media_id)
// Clase de resultado: PlaylistWithItems(@Embedded PlaylistEntity + @Relation List<MediaEntity> via @Junction)

// cache_entries
media_id: String (FK → media_items.id, PK, CASCADE DELETE)
local_path: String
downloaded_at: Long
expires_at: Long          // downloaded_at + 30 días por defecto
size_bytes: Long

// radio_stations  ← v2, Migration_1_2
id: String (PK, = stationuuid de RadioBrowser)
name: String
streamUrl: String         // url_resolved — NO usar url (puede ser redirección)
faviconUrl: String?
tags: String              // CSV: "jazz,blues" — split al mapear a domain
country: String
countryCode: String
language: String?
codec: String
bitrate: Int
addedAt: Long
```

---

## Modelo PlayerState — contrato completo

```kotlin
// domain/model/PlayerState.kt
data class PlayerState(
    val isPlaying: Boolean = false,
    val currentItem: MediaItem? = null,
    val queue: List<MediaItem> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPercent: Int = 0,       // para indicador de buffering en Drive stream
    val playbackSpeed: Float = 1f,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val isLoading: Boolean = false,     // true durante buffering inicial de Drive
    val error: String? = null           // mensaje de error si PlaybackException
)

enum class RepeatMode { OFF, ONE, ALL }
```

---

## Autenticación Google Drive — FLUJO EN DOS PASOS

⚠️ Credential Manager separa Sign-In y Authorization. Son dos llamadas distintas.

```
PASO 1 — Identidad (quién eres):
  CredentialManager.getCredential(GetGoogleIdOption)
  → Retorna: GoogleIdTokenCredential (sabe quién eres, pero NO tiene acceso a Drive)

PASO 2 — Autorización (qué puede hacer la app):
  Identity.getAuthorizationClient(context).authorize(AuthorizationRequest)
  → Scope: DriveScopes.DRIVE_READONLY
  → Retorna: AuthorizationResult con accessToken para Drive API

Ambos pasos en DriveAuthManager.signIn(): suspend fun que ejecuta 1 → 2 en secuencia.
```

**Almacenamiento:**
- `idToken` (paso 1) → `TokenManager` vía EncryptedSharedPreferences
- `accessToken` Drive (paso 2) → `TokenManager` separado (clave distinta)

**Refresh de token:**
- Implementar como `OkHttp Authenticator` (NO como Interceptor)
- `Authenticator.authenticate()` se llama solo cuando el servidor responde 401
- Evita el doble-request que ocurriría con Interceptor
- Patrón: `synchronized(this)` para evitar refresh concurrente múltiple

---

## MediaLibraryService — implementación requerida para Android Auto

`MediaFlowPlaybackService` extiende `MediaLibraryService` (no solo `MediaSessionService`).
Para que Android Auto muestre contenido, **estos métodos son obligatorios**:

```kotlin
// Raíz del árbol de navegación de Auto
override fun onGetLibraryRoot(session, browser, params): ListenableFuture<LibraryResult<MediaItem>>

// Hijos de un nodo (ej: "Recientes" → lista de MediaItems)
override fun onGetChildren(session, browser, parentId, page, pageSize, params): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>>

// Búsqueda por voz desde Auto
override fun onSearch(session, browser, query, params): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>>
```

**Browse tree de Android Auto:**
```
ROOT
├── recent        → últimos 10 reproducidos (last_played_at DESC)
├── library       → todos los ítems de audio (local + Drive cacheado)
├── playlists     → lista de playlists del usuario
└── radio         → favoritos de radio (RadioStation con isFavorite=true en Room)
```
⚠️ Exactamente 4 nodos — límite máximo del constraint de Auto UX. No agregar más.

**Constraint Android Auto UX (requerido para review de Google):**
- Máximo 4 ítems en la raíz del browse tree
- Títulos de ítem: máximo 120 caracteres
- Sin imágenes de alta resolución en listas de Auto (usar thumbnails 200x200)
- Sin interacciones de más de 1 tap para iniciar reproducción

---

## Permisos Android — completos y correctos

```xml
<!-- AndroidManifest.xml -->
<uses-permission android:name="android.permission.INTERNET" />

<!-- Lectura de medios locales -->
<uses-permission android:name="android.permission.READ_MEDIA_AUDIO" />        <!-- API 33+ -->
<uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />        <!-- API 33+ -->
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE"
    android:maxSdkVersion="32" />                                              <!-- API < 33 -->

<!-- Servicio en background — OBLIGATORIO declarar tipo en API 34+ -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />

<!-- Notificaciones (API 33+) -->
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

<!-- MediaStore: detectar archivos de apps de música (API 30+) -->
<queries>
    <intent>
        <action android:name="android.intent.action.VIEW" />
        <data android:mimeType="audio/*" />
    </intent>
    <intent>
        <action android:name="android.intent.action.VIEW" />
        <data android:mimeType="video/*" />
    </intent>
</queries>

<!-- MediaFlowPlaybackService — foregroundServiceType OBLIGATORIO para API 34+ -->
<service
    android:name=".core.media.MediaFlowPlaybackService"
    android:foregroundServiceType="mediaPlayback"
    android:exported="true">
    <intent-filter>
        <action android:name="androidx.media3.session.MediaLibraryService" />
        <action android:name="android.media.browse.MediaBrowserService" />
    </intent-filter>
</service>
```

---

## Modo Drive-only (sin permisos locales)

Sign-In ya fue superado. Los permisos de audio determinan qué tabs ve el usuario:

```
PermissionState.GRANTED   → LibraryScreen: tabs Local | Drive | Playlists
PermissionState.DENIED    → LibraryScreen: tabs Drive | Playlists + banner "Conceder acceso local"
PermissionState.PERMANENT → Banner con botón "Ir a Ajustes del sistema" (sin opción de solicitud directa)
```

`permissionState` es parte de `AppStartState` — no un ViewModel separado.
`LibraryViewModel` lo recibe y decide qué tabs renderizar.

---

## Escaneo de biblioteca local — estrategia delta

**Al abrir la app:** `ScanLocalLibraryUseCase` ejecuta un **delta scan**:

```
1. Consultar MediaStore: lista de (uri, date_modified) de todos los audios
2. Consultar Room: lista de (file_path, file_modified_at) de ítems LOCAL
3. Calcular diff:
   - Nuevos (en MediaStore, no en Room)    → insertar en Room
   - Modificados (date_modified cambió)    → actualizar metadatos en Room
   - Eliminados (en Room, no en MediaStore)→ DELETE FROM media_items WHERE id IN (...)
4. Emitir resultado: (added, updated, deleted) counts para logging
```

`file_modified_at` en `MediaEntity` corresponde a `MediaStore.Audio.Media.DATE_MODIFIED`.
El delta scan es O(n) en comparaciones simples. Para 10.000 archivos: < 500ms.

---

## Streaming Drive — URL autenticada

Los archivos Drive NO se reproducen con `webContentLink`. El flujo correcto es:

```
1. GetDriveStreamUrlUseCase(driveFileId) 
2. → DriveApiClient.getStreamUrl(fileId)
3. → GET https://www.googleapis.com/drive/v3/files/{fileId}?alt=media
   con header: Authorization: Bearer <accessToken>
4. → ExoPlayer recibe esta URL + DriveDataSourceFactory (agrega el header automáticamente)
5. ExoPlayer hace el request real con el header OAuth incluido
```

`DriveDataSourceFactory` envuelve `DefaultHttpDataSource.Factory` inyectando el token:
```kotlin
DefaultHttpDataSource.Factory()
    .setDefaultRequestProperties(mapOf("Authorization" to "Bearer ${tokenManager.getAccessToken()}"))
```

---

## Radio Internet — RadioBrowser API

**URL base:** `https://de1.api.radio-browser.info` (producción: `https://all.api.radio-browser.info`)
**Auth:** ninguna. `User-Agent: MediaFlowPlayer/1.0` obligatorio por política de RadioBrowser.
**JSON:** `kotlinx.serialization` con `ignoreUnknownKeys = true` y `coerceInputValues = true`.

**Endpoints usados:**
```
GET /json/stations/search?name={q}&limit=30&order=clickcount&hidebroken=true
GET /json/stations/bytag/{tag}?limit=30&order=clickcount&hidebroken=true
GET /json/tags?order=stationcount&limit=50&hidebroken=true
```

**Reglas críticas:**
- Usar **siempre** `url_resolved`, no `url` — el campo `url` puede ser una playlist PLS/M3U.
- Campos vacíos `""` en lugar de `null` — el mapper usa `takeIf { it.isNotBlank() }`.
- `tags` llega como CSV `"jazz,blues"` → `split(",").map { it.trim() }.filter { it.isNotBlank() }`.

**Presets Chile:** `ChileanRadioPresets.kt` — 8 emisoras curadas con `id = "preset-*"`. Se muestran en la tab Buscar cuando `searchQuery` está vacío, y como hijos del nodo `"radio"` en el browse tree de Auto. Sin llamada de red, disponibles offline.

**`isFavorite` en resultados de búsqueda:** los ítems del API siempre tienen `isFavorite = false`. La `RadioScreen` mantiene `favoriteIds: Set<String>` derivado del `Flow<List<RadioStation>>` de Room y lo pasa a cada `RadioStationCard`. Nunca confiar en `station.isFavorite` para mostrar el estado del corazón.

**`RadioBrowserApiClient.baseUrl`** es `internal var` (default `"https://de1.api.radio-browser.info"`).
En tests se sobreescribe con la URL del `MockWebServer` antes de cualquier llamada.
No modificar en producción.

**OkHttpClient separado `@RadioApi`** (definido en `RadioModule`):
```kotlin
// Radio NO usa OAuth — instancia separada del cliente de Drive
@Provides @Singleton @RadioApi
fun provideRadioOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .build()
```
Nunca inyectar el `OkHttpClient` de Drive en `RadioBrowserApiClient`.

**Streams infinitos — detección en UI:**
```kotlin
val isLiveStream = playerState.durationMs <= 0L || playerState.durationMs == Long.MIN_VALUE
// En PlayerScreen: si isLiveStream → ocultar Slider, mostrar chip "EN VIVO"
// MiniPlayer ya lo maneja: if (playerState.durationMs > 0) { LinearProgressIndicator(...) }
```

**Navegación Radio:**
- `LibraryScreen` tiene tab "Radio" (ícono `Icons.Filled.Radio`) que llama `onNavigateToRadio()` → push `RadioRoute`.
- `RadioScreen` es ruta independiente con `TopAppBar` propio y botón back.
- El tab Radio en LibraryScreen nunca queda "seleccionado" (navega inmediatamente).

**`RadioUiState`:**
```kotlin
data class RadioUiState(
    val searchQuery: String, val searchResults: List<RadioStation>,
    val isSearchLoading: Boolean, val genreResults: List<RadioStation>,
    val isGenreLoading: Boolean, val popularTags: List<String>,
    val selectedTag: String?, val nationalPresets: List<RadioStation>, val error: String?
)
// RadioViewModel.favorites es StateFlow separado (desde Room, no en RadioUiState)
```

---

## Tests de radio — estructura y patrones (Bloque N)

**Unit tests en `app/src/test/`:**

```
com.mediaflow.data.repository.RadioRepositoryImplTest   (T-125)
  → MockWebServer + RadioBrowserApiClient real + FakeRadioStationDao
  → 4 casos: búsqueda OK, tags CSV, favicon vacío→null, HTTP 500→Result.Error

com.mediaflow.ui.feature.radio.RadioViewModelTest       (T-126)
  → FakeRadioRepository + FakePlayerRepository + Turbine
  → 4 casos: estados de carga, query en blanco sin red, error state, toggleFavorite→Flow
```

**Patrón FakeRadioStationDao** (no MockK) — implementa `RadioStationDao` con `mutableMapOf`:
```kotlin
class FakeRadioStationDao : RadioStationDao {
    private val store = mutableMapOf<String, RadioStationEntity>()
    override suspend fun insert(s: RadioStationEntity) { store[s.id] = s }
    override suspend fun delete(id: String) { store.remove(id) }
    override fun getAllFavorites() = flowOf(store.values.toList())
    override suspend fun isFavorite(id: String) = store.containsKey(id)
}
```

**Test dispatcher:** `StandardTestDispatcher` + `Dispatchers.setMain(testDispatcher)` en `@Before`.
Usar `advanceTimeBy(600)` para superar el debounce de 500ms de la búsqueda, luego `advanceUntilIdle()`.

**Dependencias test (ya configuradas en `build.gradle.kts`):**
- `testImplementation`: junit, mockk, turbine, truth, kotlinx-coroutines-test, okhttp-mockwebserver
- `androidTestImplementation`: room-testing, turbine, truth, kotlinx-coroutines-test, junit, espresso

---

## Caché inteligente — límites separados por tipo

| Tipo | Default | Mínimo | Máximo | Clave DataStore |
|------|---------|--------|--------|-----------------|
| Audio | 500 MB | 100 MB | 2 GB | `audio_cache_limit_bytes` |
| Video | 1.5 GB | 500 MB | 10 GB | `video_cache_limit_bytes` |

Total efectivo por defecto: 2GB (500MB audio + 1.5GB video).

- **Evicción:** LRU por `last_played_at` por tipo — audio y video evictan de sus propios presupuestos
- **`CacheSyncWorker` / `VideoCacheSyncWorker` antes de descargar:**
  1. Verificar espacio libre en `filesDir` (> 200MB mínimo libre en el dispositivo)
  2. Verificar suma de `cache_entries.size_bytes WHERE cache_type = 'AUDIO'|'VIDEO'` < límite del tipo
  3. Si supera límite: eliminar el ítem más antiguo del mismo tipo (LRU)
  4. Proceder con la descarga

---

## DrivePollingSource — con manejo de errores

```kotlin
fun observeDriveFiles(): Flow<Result<List<DriveFile>>> = flow {
    while (true) {
        try {
            emit(Result.Success(driveApi.listAudioFiles()))
        } catch (e: IOException) {
            emit(Result.Error(e, "Sin conexión"))     // no mata el Flow
        } catch (e: Exception) {
            emit(Result.Error(e, "Error al leer Drive"))
        }
        delay(30_000)
    }
}
.flowOn(Dispatchers.IO)
.distinctUntilChanged()
// DriveViewModel expone último estado conocido + error flag por separado
```

---

## MiniPlayer — posición en el NavGraph

`MiniPlayer` vive en el **Scaffold global** del `AppNavGraph`, fuera del `NavHost`.
Usa `AnimatedVisibility` controlado por `PlayerState.currentItem != null`.

```kotlin
// AppNavGraph.kt — estructura
Scaffold(
    bottomBar = { BottomNavigationBar(...) }
) { paddingValues ->
    Box(modifier = Modifier.padding(paddingValues)) {
        NavHost(...)             // todas las screens
        AnimatedVisibility(
            visible = playerState.currentItem != null,
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            MiniPlayer(...)      // flotante sobre el contenido
        }
    }
}
```

Las Screens que tienen listas deben usar `contentPadding` con la altura del MiniPlayer
para que el último ítem no quede oculto detrás de él.

---

## PlaylistWithItems — relación Room correcta

```kotlin
// domain/model/PlaylistWithItems.kt
data class PlaylistWithItems(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = PlaylistItemEntity::class,
            parentColumn = "playlist_id",
            entityColumn = "media_id"
        )
    )
    val items: List<MediaEntity>
)
// ⚠️ El orden NO está garantizado por @Relation.
// Para orden correcto: query manual con JOIN y ORDER BY position
```

---

## AppStartState — routing inicial

**Sign-In con Google es obligatorio.** Sin cuenta Google → `WelcomeScreen`, sin excepción.
Los permisos de audio son opcionales: determinan qué tabs se muestran, no si se puede entrar.

```kotlin
// domain/model/AppStartState.kt
data class AppStartState(
    val isSignedIn: Boolean,
    val hasAudioPermission: Boolean
) {
    // Sign-In es el único gate keeper
    val canStart: Boolean     get() = isSignedIn
    val showLocalTab: Boolean get() = hasAudioPermission
    val showDriveTab: Boolean get() = true   // siempre visible si canStart == true
}

// domain/usecase/GetAppStartStateUseCase.kt
class GetAppStartStateUseCase @Inject constructor(
    private val tokenManager: TokenManager,
    private val permissionChecker: AudioPermissionChecker  // interfaz, sin Android en Domain
) {
    operator fun invoke(): AppStartState = AppStartState(
        isSignedIn = tokenManager.isSignedIn(),
        hasAudioPermission = permissionChecker.hasAudioPermission()
    )
}
```

**Regla de routing en AppNavGraph:**
- `isSignedIn == false` → `WelcomeScreen` (única acción: "Continuar con Google")
- `isSignedIn == true && hasAudioPermission == true` → `LibraryScreen` tabs: Local · Drive · Playlists
- `isSignedIn == true && hasAudioPermission == false` → `LibraryScreen` tabs: Drive · Playlists + banner

---

## Seguridad — reglas obligatorias

```
✅ Tokens OAuth → EncryptedSharedPreferences (Jetpack Security, AES256-GCM)
✅ API keys → local.properties (NUNCA en código fuente ni git)
✅ BuildConfig.DEBUG para ocultar logs sensibles en release
✅ Network Security Config activo en res/xml/
✅ minifyEnabled = true en release
✅ Scope Drive mínimo: DRIVE_READONLY
✅ OkHttp Authenticator (no Interceptor) para token refresh
✅ SHA-1 debug y release registrados en Google Cloud Console
❌ NUNCA loggear tokens, IDs de archivo Drive ni rutas sensibles
❌ NUNCA usar GlobalScope
❌ NUNCA guardar credenciales en Room
❌ NUNCA usar webContentLink de Drive directamente en ExoPlayer
```

---

## Manejo de errores — patrón Result

```kotlin
// core/util/Result.kt — wrapper en TODA la app
sealed class Result<out T> {
    data class Success<T>(val data: T) : Result<T>()
    data class Error(val exception: Throwable, val message: String? = null) : Result<Nothing>()
    data object Loading : Result<Nothing>()
}
// Todos los Repository impl usan safeCall{} — patrón:
private suspend fun <T> safeCall(block: suspend () -> T): Result<T> =
    try { Result.Success(block()) }
    catch (e: IOException) { Result.Error(e, "Sin conexión a internet") }
    catch (e: Exception)   { Result.Error(e, e.message ?: "Error inesperado") }

// Todos los ViewModel mapean Result a UiState sealed class
// La UI NUNCA recibe excepciones crudas
```

---

## Formatos de medios soportados

| Audio (prioridad) | Video (bonus) |
|---|---|
| MP3, AAC, M4A, FLAC, OGG, WAV, OPUS | MP4, MKV, WebM, MOV |

Media3/ExoPlayer los soporta nativamente.

---

## Wear OS — DataClient (no ChannelClient)

Para sincronizar estado de reproducción Phone → Wear OS en tiempo real:
- Usar `Wearable.getDataClient(context)` para sincronizar `PlayerState`
- Usar `Wearable.getMessageClient(context)` para comandos Wear → Phone (play, pause, skip)
- `ChannelClient` es para transferencia de archivos grandes, **no** para control de media

---

## Skills Android oficiales activos

Ver `android-skills-dev-android.md` en el proyecto. Aplicar:
- `edge-to-edge` — obligatorio en todas las Activities
- `navigation-3` — para NavGraph
- `agp-9-upgrade` — si se migra a AGP 9
- `r8-analyzer` — antes de release

---

## Fases de desarrollo

| Fase | Contenido | Estado | DoD |
|---|---|---|---|
| **1** | Setup + Hilt + Room + Auth Google (2 pasos) | ✅ Completa | App compila, Sign-In funciona, token Drive obtenido |
| **2** | Biblioteca local (MediaStore + delta scan + permisos) | ✅ Completa | Lista audios, modo Drive-only si sin permisos |
| **3** | Reproductor core (Media3 + MediaLibraryService + Auto) | ✅ Completa | Background OK, Auto funciona en DHU emulador |
| **2.5** | Radio Internet (RadioBrowser API + Room v2) | ✅ Completa | Búsqueda, stream en background, favoritos offline, 8 tests |
| **4** | Google Drive (stream autenticado + polling con retry) | ⏳ Pendiente | Lista y reproduce stream Drive |
| **4.5** | FlowVideo (video HD local + Drive, cache-first, fullscreen) | ✅ Completa | Video local reproduce, fullscreen landscape, caché separado audio/video, validado en dispositivo |
| **5** | Playlists + Caché inteligente (límite configurable) | ⏳ Pendiente | CRUD playlists, favoritos offline |
| **6** | Polish: Wear OS + FTS5 + edge-to-edge + release | ⏳ Pendiente | App publicable, review Auto enviada |

**MVP = Fases 1 + 2 + 3 + 4**  
**Completadas: 1, 2, 3, 2.5, 4.5. Siguiente: Fase 4 (Google Drive).**

---

## Convenciones de código

- Archivos mapper: `NombreMapper.kt` en `data/*/mapper/`
- Siempre comentar funciones públicas con KDoc
- UseCase: un archivo = una responsabilidad = un `operator fun invoke()`
- ViewModel: `_uiState` privado MutableStateFlow, `uiState` público StateFlow
- Compose: `key = { item.id }` obligatorio en todo `LazyColumn`/`LazyRow`
- No `runBlocking` en producción
- No `GlobalScope`
- Coroutines en ViewModel: siempre `viewModelScope`
- IO en Repository: siempre `withContext(Dispatchers.IO)`

---

## Archivos de documentación del proyecto

```
claude-docs/CLAUDE.md                        ← este archivo (contexto maestro)
claude-docs/roadmap.md                       ← fases con entregables demostrables
claude-docs/checklist-fase-1.md              ← tareas T-001–T-069 (Fase 1)
claude-docs/checklist-fase-2.5-radio.md     ← tareas T-100–T-127 (Fase 2.5 Radio)
claude-docs/checklist-flowvideo.md          ← tareas T-200–T-253 (Fase 4.5 FlowVideo)
claude-docs/ADRs.md                          ← decisiones arquitecturales
```
