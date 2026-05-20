# MEDIAFLOW — Documentación Maestra para Claude Code
> Lee este archivo completo antes de ejecutar cualquier tarea.
> Contiene: contexto del proyecto, spec, decisiones arquitecturales, roadmap y checklist Fase 1.

---
---
---

# PARTE 1 — CONTEXTO MAESTRO (CLAUDE.md)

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
| Navigation | Navigation 3 (Jetpack) | — |
| Min SDK | 26 (Android 8.0) | — |
| Target SDK | 35 | — |
| AGP | 9.x | — |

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
│   ├── di/                        # Módulos Hilt (AppModule, MediaModule, DriveModule)
│   ├── media/                     # MediaFlowPlaybackService, PlayerController (singleton)
│   ├── network/                   # OkHttp con OAuthAuthenticator para Drive
│   ├── security/                  # TokenManager (EncryptedSharedPreferences)
│   └── util/                      # Result<T>, Extensions, Constants
│
├── data/
│   ├── local/
│   │   ├── dao/                   # MediaDao, PlaylistDao, CacheDao
│   │   ├── entity/                # MediaEntity, PlaylistEntity, PlaylistItemEntity, CacheEntry
│   │   ├── mapper/                # Entity ↔ Domain mappers
│   │   └── database/              # AppDatabase.kt (WAL, versión 1)
│   ├── mediastore/                # LocalMediaDataSource (MediaStore API)
│   ├── drive/
│   │   ├── DriveApiClient.kt      # Drive API v3 wrapper
│   │   ├── DriveAuthManager.kt    # Google Credential Manager + Authorization
│   │   └── DrivePollingSource.kt  # Flow<List<DriveFile>> con retry + backoff
│   ├── cache/                     # CacheDataSource, CacheSyncWorker
│   └── repository/                # MediaRepositoryImpl, DriveRepositoryImpl, PlaylistRepositoryImpl
│
├── domain/
│   ├── model/                     # MediaItem, Playlist, DriveFile, Source, PlayerState, AppStartState
│   ├── repository/                # MediaRepository, DriveRepository, PlaylistRepository (interfaces)
│   └── usecase/
│       ├── media/                 # GetLocalMediaUseCase, ScanLocalLibraryUseCase
│       ├── drive/                 # GetDriveMediaUseCase, ObserveDriveChangesUseCase, GetDriveStreamUrlUseCase
│       ├── player/                # PlayMediaUseCase, GetPlayerStateUseCase
│       ├── playlist/              # GetPlaylistsUseCase, CreatePlaylistUseCase, AddToPlaylistUseCase
│       └── cache/                 # SyncFavoritesUseCase, ClearExpiredCacheUseCase, GetCacheStatsUseCase
│
└── ui/
    ├── theme/                     # Color.kt, Type.kt, Shape.kt, Spacing.kt, Theme.kt
    ├── navigation/                # AppNavGraph.kt, Routes.kt (Navigation 3)
    ├── components/                # MiniPlayer (AnimatedVisibility global), MediaCard, PlaylistChip
    └── feature/
        ├── library/               # LibraryScreen + LibraryViewModel
        ├── drive/                 # DriveScreen + DriveViewModel
        ├── player/                # PlayerScreen + PlayerViewModel
        ├── playlist/              # PlaylistScreen + PlaylistViewModel
        ├── search/                # SearchScreen + SearchViewModel
        └── settings/              # SettingsScreen + SettingsViewModel
```

---

## Entidades Room — versión 1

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
file_modified_at: Long?   // timestamp de modificación del archivo LOCAL (delta scan)
created_at: Long

// playlists
id: String (UUID, PK)
name: String
created_at: Long
updated_at: Long

// playlist_items (junction many-to-many)
playlist_id: String (FK → playlists.id, CASCADE DELETE)
media_id: String    (FK → media_items.id, CASCADE DELETE)
position: Int
PK compuesta: (playlist_id, media_id)

// cache_entries
media_id: String (FK → media_items.id, PK, CASCADE DELETE)
local_path: String
downloaded_at: Long
expires_at: Long          // downloaded_at + 30 días por defecto
size_bytes: Long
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
    val bufferedPercent: Int = 0,
    val playbackSpeed: Float = 1f,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null
)
enum class RepeatMode { OFF, ONE, ALL }
```

---

## AppStartState — routing inicial

**Sign-In con Google es OBLIGATORIO.** Sin cuenta Google → WelcomeScreen, sin excepción.
Android requiere cuenta Google para activarse — todo usuario con la app ya tiene Gmail.
Credential Manager la detecta automáticamente; en la mayoría de casos es un solo tap.

```kotlin
// domain/model/AppStartState.kt
data class AppStartState(
    val isSignedIn: Boolean,
    val hasAudioPermission: Boolean
) {
    val canStart: Boolean     get() = isSignedIn          // Sign-In es el único gate keeper
    val showLocalTab: Boolean get() = hasAudioPermission
    val showDriveTab: Boolean get() = true                // siempre visible si canStart == true
}
```

| isSignedIn | hasAudioPermission | Destino | Tabs |
|---|---|---|---|
| ❌ | cualquiera | WelcomeScreen | — |
| ✅ | ✅ | LibraryScreen | Local · Drive · Playlists |
| ✅ | ❌ | LibraryScreen | Drive · Playlists + banner |

**WelcomeScreen tiene UNA sola acción:** "Continuar con Google". Sin opción "Usar sin cuenta".

---

## Autenticación Google Drive — FLUJO EN DOS PASOS

⚠️ Credential Manager separa Sign-In y Authorization. Son dos llamadas distintas.

```
PASO 1 — Identidad:
  CredentialManager.getCredential(GetGoogleIdOption)
  → GoogleIdTokenCredential (sabe quién eres, NO tiene acceso a Drive)

PASO 2 — Autorización Drive:
  Identity.getAuthorizationClient(context).authorize(AuthorizationRequest)
  → Scope: DriveScopes.DRIVE_READONLY
  → AuthorizationResult con accessToken para Drive API

Ambos pasos en DriveAuthManager.signIn(): suspend fun secuencial 1 → 2.
```

- `idToken` → TokenManager clave `"google_id_token"`
- `accessToken` → TokenManager clave `"drive_access_token"`
- Refresh: **OkHttp Authenticator** (NO Interceptor) con `synchronized(this)` anti-concurrencia

---

## MediaLibraryService — métodos obligatorios para Android Auto

```kotlin
// MediaFlowPlaybackService extiende MediaLibraryService (NO solo MediaSessionService)
override fun onGetLibraryRoot(session, browser, params): ListenableFuture<LibraryResult<MediaItem>>
override fun onGetChildren(session, browser, parentId, page, pageSize, params): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>>
override fun onSearch(session, browser, query, params): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>>

// Browse tree:
// ROOT → recent (últimos 10) | playlists | library (todos)
// Máx 4 ítems en raíz · títulos ≤ 120 chars · thumbnails ≤ 200x200px
```

---

## Permisos AndroidManifest.xml — completos y correctos

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.READ_MEDIA_AUDIO" />
<uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

<!-- OBLIGATORIO API 30+ para que MediaStore devuelva archivos de otras apps -->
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

<!-- OBLIGATORIO foregroundServiceType para API 34+ -->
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

## Modo Drive-only (permisos locales denegados)

```
PermissionState.GRANTED   → tabs: Local | Drive | Playlists
PermissionState.DENIED    → tabs: Drive | Playlists + banner "Conceder acceso local"
PermissionState.PERMANENT → banner con botón "Ir a Ajustes del sistema"
```

---

## Escaneo biblioteca local — delta scan

Al abrir la app, `ScanLocalLibraryUseCase` ejecuta delta scan O(n):
1. MediaStore → lista (uri, date_modified)
2. Room → lista (file_path, file_modified_at) de ítems LOCAL
3. Diff: nuevos → INSERT · modificados → UPDATE · eliminados → DELETE
4. Archivos eliminados del dispositivo se eliminan silenciosamente de Room

`file_modified_at` = `MediaStore.Audio.Media.DATE_MODIFIED`

---

## Streaming Drive — URL autenticada (NO webContentLink)

```
GET https://www.googleapis.com/drive/v3/files/{fileId}?alt=media
Header: Authorization: Bearer <accessToken>

DriveDataSourceFactory:
DefaultHttpDataSource.Factory()
    .setDefaultRequestProperties(mapOf("Authorization" to "Bearer ${tokenManager.getAccessToken()}"))
```

---

## Caché inteligente — límite configurable

- Límite default: 2GB — configurable en DataStore<Preferences> (clave `cache_limit_bytes`)
- Evicción LRU por `last_played_at` cuando se supera el límite
- Worker verifica: espacio libre > 200MB en filesDir + sum(size_bytes) < límite
- Archivos en: `context.filesDir/cache/drive/<media_id>.<ext>`

---

## DrivePollingSource — con manejo de errores que no mata el Flow

```kotlin
fun observeDriveFiles(): Flow<Result<List<DriveFile>>> = flow {
    while (true) {
        try { emit(Result.Success(driveApi.listAudioFiles())) }
        catch (e: IOException) { emit(Result.Error(e, "Sin conexión")) }
        catch (e: Exception)   { emit(Result.Error(e, "Error Drive")) }
        delay(30_000)
    }
}.flowOn(Dispatchers.IO).distinctUntilChanged()
```

---

## MiniPlayer — Scaffold global (ADR-007)

```kotlin
Scaffold(bottomBar = { BottomNav() }) { padding ->
    Box(Modifier.padding(padding)) {
        NavHost(...)
        AnimatedVisibility(
            visible = playerState.currentItem != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) { MiniPlayer(Modifier.navigationBarsPadding()) }
    }
}
// MiniPlayerHeight = 72.dp (AppSpacing) — usar como contentPadding en LazyColumns
```

---

## PlaylistWithItems — relación Room con @Junction

```kotlin
data class PlaylistWithItems(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id", entityColumn = "id",
        associateBy = Junction(PlaylistItemEntity::class,
            parentColumn = "playlist_id", entityColumn = "media_id")
    )
    val items: List<MediaEntity>
)
// ⚠️ Orden NO garantizado por @Relation → usar query manual con JOIN ORDER BY position
```

---

## Wear OS — DataClient + MessageClient (NO ChannelClient)

- Phone → Wear: `Wearable.getDataClient` sincroniza PlayerState (path `/player_state`)
- Wear → Phone: `Wearable.getMessageClient` envía comandos (path `/media_command`, payload `"PLAY"/"PAUSE"/"SKIP_NEXT"`)
- `ChannelClient` es para archivos grandes — incorrecto para control de media

---

## Seguridad — reglas sin excepción

```
✅ Tokens OAuth → EncryptedSharedPreferences (AES256-GCM)
✅ API keys → local.properties (nunca en código fuente ni git)
✅ OkHttp Authenticator (no Interceptor) para refresh
✅ SHA-1 debug Y release registrados en Google Cloud Console
✅ minifyEnabled = true en release
✅ Network Security Config activo
❌ NUNCA loggear tokens ni rutas sensibles
❌ NUNCA GlobalScope
❌ NUNCA guardar credenciales en Room
❌ NUNCA usar webContentLink de Drive en ExoPlayer
```

---

## Manejo de errores — Result<T> en todas las capas

```kotlin
sealed class Result<out T> {
    data class Success<T>(val data: T) : Result<T>()
    data class Error(val exception: Throwable, val message: String? = null) : Result<Nothing>()
    object Loading : Result<Nothing>()
}
// Repository impl → safeCall{}
// ViewModel → mapea Result a UiState sealed class
// UI → nunca recibe excepciones crudas
```

---

## Convenciones de código

- Mappers: `NombreMapper.kt` en `data/*/mapper/`
- KDoc en toda función pública
- UseCase: `operator fun invoke()` — una responsabilidad
- ViewModel: `_uiState` MutableStateFlow privado, `uiState` StateFlow público
- LazyColumn/LazyRow: `key = { item.id }` SIEMPRE
- No `runBlocking` en producción · No `GlobalScope`
- ViewModel: `viewModelScope` · Repository IO: `withContext(Dispatchers.IO)`

---

## Fases de desarrollo

| Fase | Contenido | DoD |
|---|---|---|
| **1** | Setup + Hilt + Room + Auth Google (2 pasos) | Compila, Sign-In funciona, token Drive obtenido |
| **2** | Biblioteca local (MediaStore + delta scan + permisos) | Lista audios, modo Drive-only sin permisos |
| **3** | Reproductor (Media3 + MediaLibraryService + Auto) | Background OK, Auto en DHU, review Auto enviada |
| **4** | Google Drive (stream autenticado + polling con retry) | Lista y reproduce stream Drive |
| **5** | Playlists + Caché inteligente (límite configurable) | CRUD playlists, favoritos offline |
| **6** | Polish: Wear OS + FTS5 + edge-to-edge + release | App publicable |

**MVP = Fases 1 + 2 + 3 + 4**

---
---
---

# PARTE 2 — SPEC EJECUTABLE

---

## Problema

Usuarios con bibliotecas de audio repartidas entre dispositivo local y Google Drive
deben cambiar entre múltiples apps. No existe solución unificada con reproducción
continua en background y soporte para conducción (Android Auto).

## Usuarios objetivo

- **Primario:** Usuario Android con audios personales en dispositivo y Drive
- **Secundario:** Usuario que conduce y necesita Android Auto

## Alcance MVP (Fases 1–4)

✅ Auth Google (Sign-In + OAuth Drive readonly)
✅ Biblioteca local (MediaStore, audio: MP3/AAC/M4A/FLAC/OGG/WAV/OPUS)
✅ Streaming Drive directo
✅ Polling reactivo Drive (30s)
✅ Reproducción background (MediaLibraryService)
✅ Android Auto
✅ Playlists básicas
✅ Room con metadatos

## Fuera de scope

❌ Video streaming desde Drive · ❌ Escritura en Drive · ❌ Lyrics · ❌ Equalizer
❌ Compartir archivos · ❌ Otros cloud (Dropbox/OneDrive) · ❌ Backend propio · ❌ CarPlay

---

## Requisitos Funcionales

**RF-01 — Auth:** Sign-In Google · scope DRIVE_READONLY · sesión persistente · refresh automático · cerrar sesión en Ajustes

**RF-02 — Biblioteca Local:** Escaneo al inicio · metadatos vía MediaStore · delta scan (no escaneo completo en cada apertura) · formatos: MP3 AAC M4A FLAC OGG WAV OPUS · vistas: todos/artistas/álbumes

**RF-03 — Biblioteca Drive:** Lista tras auth · polling 30s · indicador sin conexión · navegar carpetas

**RF-04 — Reproducción:** Tap para reproducir · play/pause/siguiente/anterior/seek · background · notificación con controles · pausa en llamada entrante · cola de reproducción

**RF-05 — Streaming Drive:** Stream directo sin descarga · OAuth header en request · buffering indicator · error con retry si pierde conexión

**RF-06 — Playlists:** Crear/editar/eliminar · agregar/quitar ítems · reordenar (drag & drop) · reproducir en orden o shuffle

**RF-07 — Caché (V1):** Favorito → descarga auto en WiFi · offline con caché · expira 30 días · gestión en Ajustes · límite configurable

**RF-08 — Android Auto:** App en lanzador Auto · browse tree · controles · búsqueda por voz · UX constraints cumplidas

**RF-09 — Búsqueda (V1):** Unificada local + Drive · por título/artista/álbum · debounce 300ms · FTS5 local

---

## Requisitos No Funcionales

**RNF-01 Performance:** cold start < 2s · reproducción local < 500ms · stream Drive < 3s en 4G · queries < 200ms para 5k ítems

**RNF-02 Seguridad:** tokens en EncryptedSharedPreferences · sin API keys en código · HTTPS only · minifyEnabled release

**RNF-03 Confiabilidad:** background estable · crash restaura última posición · WorkManager garantiza sync caché · Result<T> en todas las capas

**RNF-04 Usabilidad:** usuario nuevo reproduce en < 60s · MiniPlayer siempre visible · dark mode desde día 1 · edge-to-edge · Android 8.0+ (API 26)

**RNF-05 Mantenibilidad:** tests > 80% Domain · > 60% Data · KDoc en funciones públicas · Version Catalog

**RNF-06 Compatibilidad:** API 26–35 · Android Auto (MediaLibraryService) · Wear OS básico · responsive 5"–12"

---

## User Stories

| ID | Como... | Quiero... | Para... | Prioridad | Fase |
|----|---------|-----------|---------|-----------|------|
| US-01 | usuario nuevo | iniciar sesión con Google | acceder a Drive | Alta | 1 |
| US-02 | usuario | ver mis audios locales | encontrar qué escuchar | Alta | 2 |
| US-03 | usuario | reproducir con un tap | escuchar inmediatamente | Alta | 3 |
| US-04 | usuario | música en background | no dejar pantalla encendida | Alta | 3 |
| US-05 | usuario | reproducir audios de Drive | escuchar desde la nube | Alta | 4 |
| US-06 | usuario | Drive se refresque solo | no actualizar manualmente | Media | 4 |
| US-07 | usuario | crear playlists | agrupar lo que escucho | Media | 5 |
| US-08 | usuario | favoritos descargados solos | escuchar sin internet | Media | 5 |
| US-09 | conductor | Android Auto | no tocar el teléfono | Alta | 3 |
| US-10 | usuario | buscar en mi biblioteca | encontrar rápido | Baja | 6 |
| US-11 | usuario | controles en smartwatch | controlar sin teléfono | Baja | 6 |

---

## Criterios de Aceptación clave

**US-01:** botón visible · abre selector Google nativo · navega a Library · sesión persiste al reabrir · cerrar sesión vuelve a Welcome

**US-02:** lista audios con título/artista/duración · estado vacío si no hay archivos · scroll fluido · metadatos en Room (no re-escanea en cada apertura)

**US-03:** tap → reproducción · pantalla player con controles completos · seek funcional

**US-04:** Home → música continúa · notificación con controles · auriculares funcionan

**US-05:** tab Drive con archivos · tap → streaming (no descarga) · buffering visible

**US-09:** app en lanzador Auto · reproducción desde Auto · controles funcionan

---

## Riesgos

| Riesgo | P | I | Mitigación |
|---|---|---|---|
| Cuota Drive API excedida | M | A | Polling 30s + distinctUntilChanged + backoff |
| Token expirado en reproducción | A | M | OkHttp Authenticator silencioso |
| Service eliminado en background | M | A | foregroundServiceType correcto |
| Android Auto review rechazada | A | M | UX constraints desde el inicio |
| READ_MEDIA_AUDIO denegado | M | M | Modo Drive-only funcional |

---

## Out of scope explícito

No hay backend MediaFlow propio · no hay sync bidireccional Drive · no hay social features · no hay compra de música · no hay ecualizador · no hay Shazam · no hay CarPlay

---
---
---

# PARTE 3 — DECISIONES ARQUITECTURALES (ADRs)

---

## ADR-001: Media3 MediaLibraryService (no ForegroundService manual)

**Decisión:** `MediaFlowPlaybackService` extiende `MediaLibraryService` de Media3.

**Por qué:** ForegroundService manual requiere implementar MediaSession, MediaButton receivers y MediaBrowserService manualmente. Deprecado en Android 14+. MediaLibraryService lo hace automáticamente y es el estándar de Google.

**Consecuencias:**
- `PlayerController` @Singleton Hilt envuelve ExoPlayer
- Registrado con `foregroundServiceType="mediaPlayback"` en Manifest
- Un solo ExoPlayer en toda la app; UI controla via MediaController

---

## ADR-002: Google Credential Manager (no Sign-In legacy)

**Decisión:** `androidx.credentials:credentials-play-services-auth:1.3+`

**Por qué:** `play-services-auth` deprecada desde 2023. Credential Manager es la API unificada moderna (Google, passkeys, biometría), alineada con Android 14+.

**Consecuencias:**
- `DriveAuthManager` @Singleton encapsula toda la auth
- Scope: `DriveScopes.DRIVE_READONLY`
- Tokens en EncryptedSharedPreferences AES256-GCM
- Refresh via OkHttp Authenticator (no Interceptor)

---

## ADR-003: Caché inteligente por favoritos (no caché total ni manual)

**Decisión:** Descarga automática solo de ítems marcados como favorito, WiFi-only, límite configurable (default 2GB), expiración 30 días.

**Por qué:** Caché total = almacenamiento descontrolado. Caché manual = fricción. Caché por favoritos = automática pero acotada.

**Consecuencias:**
- Tabla `cache_entries` separada de `media_items`
- `CacheSyncWorker` con `NetworkType.UNMETERED`
- Evicción LRU por `last_played_at` al superar límite
- `ClearExpiredCacheUseCase` como PeriodicWorkRequest semanal

---

## ADR-004: Polling con Flow (no webhooks Drive)

**Decisión:** `flow { while(true) { emit(api.list()); delay(30_000) } }.distinctUntilChanged()`

**Por qué:** Webhooks requieren backend propio para recibirlos. Sin backend, sin webhooks. Polling 30s es suficiente para el caso de uso y está dentro de la cuota Drive (2 req/min vs límite 100 req/100s).

**Consecuencias:**
- `DrivePollingSource` con retry en catch (no mata el Flow)
- `SharingStarted.WhileSubscribed(5_000)` para pausar polling sin suscriptores

---

## ADR-005: Schema Room — decisiones clave

**UUID como PK:** IDs Drive ya son strings. UUID garantiza estabilidad (URI puede cambiar).

**`source` como TEXT + CHECK:** SQLite no tiene ENUM. TEXT es más fácil de migrar.

**`cache_entries` separada:** ciclos de vida distintos a `media_items`.

**`position` en `playlist_items`:** permite reordenar sin recrear filas. PK compuesta evita duplicados.

**WAL mode:** performance en lecturas concurrentes UI + WorkManager.

```sql
CREATE TABLE media_items (
    id TEXT PRIMARY KEY NOT NULL,
    title TEXT NOT NULL, artist TEXT, album TEXT,
    duration_ms INTEGER NOT NULL DEFAULT 0,
    source TEXT NOT NULL CHECK (source IN ('LOCAL', 'DRIVE')),
    file_path TEXT, drive_file_id TEXT,
    mime_type TEXT NOT NULL, size_bytes INTEGER NOT NULL DEFAULT 0,
    is_favorite INTEGER NOT NULL DEFAULT 0,
    last_played_at INTEGER, file_modified_at INTEGER, created_at INTEGER NOT NULL
);
CREATE TABLE playlists (
    id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL,
    created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL
);
CREATE TABLE playlist_items (
    playlist_id TEXT NOT NULL REFERENCES playlists(id) ON DELETE CASCADE,
    media_id TEXT NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    position INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (playlist_id, media_id)
);
CREATE TABLE cache_entries (
    media_id TEXT PRIMARY KEY NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    local_path TEXT NOT NULL, downloaded_at INTEGER NOT NULL,
    expires_at INTEGER NOT NULL, size_bytes INTEGER NOT NULL DEFAULT 0
);
```

**Índices:**
```sql
CREATE INDEX idx_media_source    ON media_items(source);
CREATE INDEX idx_media_favorite  ON media_items(is_favorite);
CREATE INDEX idx_media_played    ON media_items(last_played_at DESC);
CREATE INDEX idx_cache_expires   ON cache_entries(expires_at);
```

---

## ADR-006: Credential Manager — flujo en DOS pasos

**Paso 1 — Identidad:**
```kotlin
val result = CredentialManager.create(context)
    .getCredential(context, GetCredentialRequest(listOf(GetGoogleIdOption(...))))
// → GoogleIdTokenCredential (sin acceso a Drive aún)
```

**Paso 2 — Autorización Drive:**
```kotlin
val authResult = Identity.getAuthorizationClient(context)
    .authorize(AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(DriveScopes.DRIVE_READONLY))).build()).await()
// → accessToken para Drive API
```

`DriveAuthManager.isSignedIn()` verifica que AMBOS tokens estén presentes.
Si expira el accessToken → refresca solo el paso 2, no el Sign-In completo.

---

## ADR-007: MiniPlayer en Scaffold global

MiniPlayer vive fuera del NavHost, en el Scaffold del AppNavGraph.
`AnimatedVisibility` controlado por `PlayerState.currentItem != null`.
`PlayerViewModel` es `@ActivityRetainedScoped`.
Screens con listas: `contentPadding = PaddingValues(bottom = 72.dp)` (MiniPlayerHeight).

---

## ADR-008: Wear OS — DataClient + MessageClient (no ChannelClient)

- Phone → Wear: `DataClient.putDataItem()` path `/player_state` (sincronización de estado)
- Wear → Phone: `MessageClient.sendMessage()` path `/media_command` payload `"PLAY"/"PAUSE"/"SKIP_NEXT"`
- `ChannelClient` es para archivos grandes — latencia alta — incorrecto para control de media
- Latencia DataClient típica: 100–500ms (aceptable para reloj)

---

## ADR-009: Sign-In obligatorio — routing en AppNavGraph

**Sign-In Google es el único gate keeper.**

> **Decisión de negocio:** Android requiere cuenta Google para activarse. Todo usuario
> que instaló la app desde Play Store ya tiene Gmail. Credential Manager la detecta
> automáticamente — fricción prácticamente cero. No implementar flujo sin cuenta.

| isSignedIn | hasAudioPermission | Destino | Tabs |
|---|---|---|---|
| ❌ | cualquiera | WelcomeScreen | — |
| ✅ | ✅ | LibraryScreen | Local · Drive · Playlists |
| ✅ | ❌ | LibraryScreen | Drive · Playlists + banner |

Banner "Conceder acceso local": se descarta permanentemente (DataStore flag `banner_local_dismissed`).
Permiso denegado permanentemente: botón "Ir a Ajustes del sistema".

---
---
---

# PARTE 4 — ROADMAP

---

## Fase 1 — Fundación (1–2 semanas)
**DoD:** app compila · Sign-In funciona · token Drive obtenido · Room DB creada con schema v1

## Fase 2 — Biblioteca Local (1–2 semanas)
**Depende de:** Fase 1
**DoD:** lista audios en pantalla < 2s · metadatos correctos · modo Drive-only si sin permisos

## Fase 3 — Reproductor Core (2–3 semanas)
**Depende de:** Fase 2
**DoD:** background OK · notificación con controles · Auto en DHU emulador · **review Auto enviada a Google (4–8 semanas de espera — iniciar al terminar Fase 3)**

## Fase 4 — Google Drive (2 semanas)
**Depende de:** Fase 1 + Fase 3 *(Fases 3 y 4 pueden hacerse en paralelo con dos personas)*
**DoD:** lista Drive visible · streaming funciona · polling actualiza en < 30s · token refresh silencioso

## Fase 5 — Playlists + Caché (2 semanas)
**Depende de:** Fase 3 + Fase 4
**DoD:** CRUD playlists · drag reorder · favorito → disponible offline < 5min WiFi · gestión caché en Ajustes

## Fase 6 — Polish V1 (2–3 semanas)
**Depende de:** Fase 5
**DoD:** bundleRelease sin errores · búsqueda FTS5 < 200ms · edge-to-edge correcto · Wear OS básico · **V1 no se lanza hasta que review Android Auto esté aprobada**

---

## Dependencias

```
Fase 1 ──────────────────────────────┐
   └── Fase 2 ──────────────────────┐│
          └── Fase 3 ──────────┐    ││
Fase 1 ──────── Fase 4 ────────┤    ││
                                └── Fase 5 ── Fase 6
```

---
---
---

# PARTE 5 — CHECKLIST FASE 1 (EJECUTAR EN ORDEN ESTRICTO)

**Objetivo:** App compila · Sign-In funciona · Room inicializada · estructura lista.
**Orden obligatorio:** A → B → C → D → E → F → G → H → I

---

## BLOQUE A — Proyecto Android

- [ ] **T-001** Crear proyecto en Android Studio
  - Template: Empty Activity (Compose) · Package: `com.mediaflow` · Min SDK 26 · Target 35 · Kotlin DSL
  - DoD: proyecto abre sin errores

- [ ] **T-002** Configurar `libs.versions.toml`
  - Kotlin 2.0+ · Compose BOM 2024.09+ · Hilt 2.52+ · Room 2.6+ · Media3 1.4+ · Coroutines 1.8+ · Credential Manager 1.3+ · WorkManager 2.9+ · Navigation 3 · OkHttp 4.12+ · Jetpack Security 1.1+ · DataStore 1.1+ · MockK · Turbine · Truth
  - DoD: Gradle sync sin conflictos

- [ ] **T-003** Configurar `build.gradle.kts`
  - Compose habilitado · KSP (Hilt + Room) · `buildFeatures.buildConfig = true`
  - Release: `minifyEnabled = true`, `shrinkResources = true`
  - `local.properties` placeholder: `GOOGLE_WEB_CLIENT_ID=`
  - DoD: `./gradlew assembleDebug` pasa

- [ ] **T-004** Crear estructura de paquetes completa
  - Todos los packages según estructura en Parte 1 (vacíos con `.gitkeep`)
  - DoD: estructura visible en Android Studio

- [ ] **T-005** Configurar `.gitignore`
  - Incluir: `local.properties` · `*.jks` · `google-services.json`
  - DoD: `git status` no muestra archivos sensibles

- [ ] **T-006** Configurar `res/xml/network_security_config.xml`
  - Producción: solo HTTPS · Debug: HTTP para emulador si necesario
  - Referenciar en AndroidManifest.xml
  - DoD: sin warning de network security en compilación

---

## BLOQUE B — Hilt

- [ ] **T-010** Crear `MediaFlowApplication` con `@HiltAndroidApp`
  - Registrar en AndroidManifest.xml
  - DoD: app inicia sin `IllegalStateException` de Hilt

- [ ] **T-011** Crear módulos Hilt vacíos
  - `AppModule` · `DatabaseModule` · `NetworkModule` · `AuthModule` · `PlayerModule`
  - DoD: compilan sin errores de DI

---

## BLOQUE C — Room Database

- [ ] **T-020** Crear entidades Room
  - `MediaEntity` — todos los campos del schema ADR-005 incluyendo `file_modified_at`
  - `PlaylistEntity` · `PlaylistItemEntity` (PK compuesta) · `CacheEntry`
  - DoD: entidades compilan con `@Entity`, `@PrimaryKey`, índices

- [ ] **T-021** Crear `Converters.kt`
  - `Source` enum ↔ String · registrar en `@TypeConverters`
  - DoD: sin warning en compilación

- [ ] **T-022** Crear DAOs
  - `MediaDao`: `upsertAll()` · `getAll(): Flow<List<MediaEntity>>` · `getById()` · `deleteById()` · `getFavorites(): Flow<List<MediaEntity>>` · `deleteByIds(ids: List<String>)`
  - `PlaylistDao`: CRUD + `getPlaylistWithItems(): Flow<PlaylistWithItems>`
  - `CacheDao`: `insert()` · `getByMediaId()` · `deleteExpired(before: Long)` · `getTotalSize(): Long` · `getLruEntry()`
  - DoD: DAOs compilan con KSP sin errores

- [ ] **T-023** Crear `AppDatabase`
  - `@Database(version = 1)` · WAL mode · registrar `Converters`
  - DoD: compila, instancia sin crash

- [ ] **T-024** Proveer Room en `DatabaseModule`
  - `@Singleton AppDatabase` · DAOs individuales
  - DoD: Hilt resuelve sin errores

- [ ] **T-025** Test in-memory DB
  - `MediaDaoTest`: insertar · leer con Flow · upsert
  - DoD: tests verdes en `./gradlew test`

---

## BLOQUE D — Autenticación Google

- [ ] **T-060** Crear proyecto en Google Cloud Console
  - https://console.cloud.google.com → Nuevo proyecto "MediaFlow"
  - Habilitar "Google Drive API v3"
  - DoD: API habilitada y visible

- [ ] **T-061** Crear OAuth Client ID tipo Android
  - Credentials → Create → OAuth Client ID → Android
  - Package: `com.mediaflow`
  - SHA-1 debug: `./gradlew signingReport` → SHA1 de "debug"
  - DoD: credential Android creado en consola

- [ ] **T-062** Crear OAuth Client ID tipo Web
  - Credentials → Create → OAuth Client ID → Web application
  - Copiar Web Client ID → `local.properties` como `GOOGLE_WEB_CLIENT_ID=<valor>`
  - DoD: `BuildConfig.GOOGLE_WEB_CLIENT_ID` no vacío en compilación

- [ ] **T-063** Registrar SHA-1 de release y guardar keystore
  - `keytool -genkey -v -keystore mediaflow-release.jks ...`
  - SHA-1: `keytool -list -v -keystore mediaflow-release.jks`
  - Agregar SHA-1 al OAuth Client ID Android (puede tener múltiples)
  - Guardar keystore FUERA del repo · contraseña en gestor de contraseñas
  - DoD: SHA-1 release registrado · keystore seguro

- [ ] **T-030** Copiar `google-services.json` al módulo app
  - Descargar desde Google Cloud Console → Project Settings
  - DoD: archivo presente en `app/`

- [ ] **T-031** Crear `TokenManager.kt`
  - `EncryptedSharedPreferences` con `MasterKey.AES256_GCM`
  - `saveIdToken()` · `saveAccessToken()` · `getAccessToken(): String?` · `isSignedIn(): Boolean` · `clearAll()`
  - DoD: tokens se guardan/recuperan correctamente

- [ ] **T-032** Crear `DriveAuthManager.kt`
  - `@ApplicationContext Context` via Hilt
  - `suspend fun signIn()`: paso 1 (Credential Manager) → paso 2 (Authorization Drive)
  - `suspend fun signOut()`: `clearAll()` en TokenManager
  - `fun isSignedIn(): Boolean`
  - DoD: Sign-In completo en dispositivo físico · ambos tokens guardados

- [ ] **T-033** Registrar en `AuthModule`
  - `@Provides @Singleton DriveAuthManager`
  - DoD: Hilt inyecta sin errores

---

## BLOQUE E — UI Base

- [ ] **T-040** Crear `ui/theme/`
  - `Color.kt`: paleta dark/light (dark como default, colores profundos para reproductor)
  - `Type.kt`: Plus Jakarta Sans (Google Fonts), escala Material 3
  - `Shape.kt`: 4dp small · 12dp medium · 24dp large
  - `Spacing.kt`: `object AppSpacing { val xs=4.dp; val sm=8.dp; val md=16.dp; val lg=24.dp; val xl=32.dp; val miniPlayerHeight=72.dp }`
  - `Theme.kt`: `MediaFlowTheme` unificando todo
  - DoD: Preview de Text sin errores

- [ ] **T-041** Crear `MainActivity`
  - `@AndroidEntryPoint`
  - `enableEdgeToEdge()` ANTES de `setContent`
  - `setContent { MediaFlowTheme { AppNavGraph() } }`
  - DoD: app abre con tema correcto

- [ ] **T-067** Crear `AppStartState` y `GetAppStartStateUseCase`
  - `AppStartState` en `domain/model/` con `canStart`, `showLocalTab`, `showDriveTab`
  - `AudioPermissionChecker` como interfaz en `domain/` (sin imports Android)
  - `AudioPermissionCheckerImpl` en `data/` con `ContextCompat.checkSelfPermission`
  - `GetAppStartStateUseCase` combina `TokenManager` + `AudioPermissionChecker`
  - DoD: UseCase retorna estado correcto en los 3 escenarios · test unitario con fakes

- [ ] **T-042** Crear `AppNavGraph` con Navigation 3
  - Rutas: `Welcome` · `Library` · `Player` · `Drive` · `Playlists` · `Search` · `Settings`
  - `AppViewModel` (@ActivityRetainedScoped) expone `AppStartState` via StateFlow
  - `startDestination`: `Routes.Welcome` si `!isSignedIn` · `Routes.Library` si `isSignedIn`
  - DoD: navegación entre screens vacías sin crash · routing correcto en los 3 escenarios

- [ ] **T-068** Crear `WelcomeScreen`
  - Logo/ilustración placeholder
  - UN solo botón: "Continuar con Google"
  - Llama `DriveAuthManager.signIn()` → si OK navega a Library · si error → Snackbar
  - SIN opción "Usar sin cuenta"
  - DoD: botón funcional en dispositivo físico · error muestra Snackbar

- [ ] **T-044** Crear `LibraryScreen` placeholder
  - Scaffold + TopAppBar "Mi Biblioteca"
  - Texto "Próximamente..." centrado
  - DoD: accesible tras Sign-In

---

## BLOQUE F — AndroidManifest.xml completo

- [ ] **T-064** Agregar `<queries>` al Manifest
  - Bloque con intents `audio/*` y `video/*` (ver Parte 1 sección Permisos)
  - DoD: en API 30+, MediaStore retorna archivos de música

- [ ] **T-065** Declarar `MediaFlowPlaybackService` en Manifest
  - `android:foregroundServiceType="mediaPlayback"`
  - intent-filters: `MediaLibraryService` + `MediaBrowserService`
  - DoD: en API 34+, servicio arranca sin `MissingForegroundServiceTypeException`

- [ ] **T-066** Verificar Manifest en emuladores API 30 y API 34
  - API 30: MediaStore devuelve archivos (no lista vacía)
  - API 34: servicio inicia sin crash
  - DoD: ambos emuladores pasan el flujo Sign-In → LibraryScreen

---

## BLOQUE G — Verificación Final

- [ ] **T-050** Smoke test en dispositivo físico
  - Flujo: abrir → WelcomeScreen → Sign-In → LibraryScreen
  - Cerrar completamente → reabrir → LibraryScreen directo (sesión persistida)
  - DoD: flujo completo sin crash ni ANR

- [ ] **T-051** Verificar Room con Database Inspector
  - Android Studio → App Inspection → Database Inspector
  - Verificar 4 tablas con schema correcto incluyendo columna `file_modified_at`
  - DoD: tablas visibles y correctas

- [ ] **T-052** Build de release
  - `./gradlew :app:assembleRelease`
  - DoD: APK release generado sin errores

---

## NOTAS CRÍTICAS PARA CLAUDE CODE

1. **Orden A → B → C → D → E → F → G.** Room necesita Hilt. Auth necesita Room. UI necesita Auth.

2. **Fase 1 = solo infraestructura.** No implementar lógica de negocio. LibraryScreen es placeholder. PlayerController no existe aún.

3. **`google-services.json` y `local.properties` son secretos.** Crear versiones `.template` con placeholders. Documentar en README cómo obtenerlos.

4. **Error de Hilt:** verificar `ksp` como plugin · `@AndroidEntryPoint` en MainActivity · `@HiltAndroidApp` en Application.

5. **`enableEdgeToEdge()` ANTES de `setContent`.** No después — es costoso de retroactivar.

6. **Dos OAuth Client IDs necesarios:** Android (para que Google reconozca la app) + Web (para Credential Manager). Sin los dos, Sign-In falla con `ApiException: 10`.

7. **`file_modified_at`** debe estar en `MediaEntity` desde v1. Agregarlo después requiere migration.

8. **`MediaFlowPlaybackService` extiende `MediaLibraryService`,** no `MediaSessionService`. Si se extiende la clase equivocada, Android Auto no funciona aunque compile.
