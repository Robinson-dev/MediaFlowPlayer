# Roadmap — MediaFlow Player
**Versión:** 1.0 | **Fecha:** Mayo 2026

---

## Visión del roadmap

```
MVP (Fases 1–4)     →  App funcional: reproducción local + Drive + Auto
V1 completa (5–6)   →  App publicable: caché, Wear OS, búsqueda, polish
V2 (por definir)    →  Con datos de usuarios reales
```

Cada fase termina con algo **instalable y demostrable**. Sin fases parciales.

---

## Fase 1 — Fundación
**Duración estimada:** 1–2 semanas
**Objetivo:** El proyecto existe, compila, y tiene los cimientos irreversibles listos.

### Entregable demostrable
App instalable que muestra la pantalla de bienvenida, permite Sign-In con Google,
y persiste la sesión. La base de datos Room está creada con el schema v1.

### Tareas

#### Bloque: Proyecto
- [ ] Crear proyecto Android en Android Studio (Kotlin DSL, Compose template)
- [ ] Configurar `libs.versions.toml` con todas las dependencias del stack
- [ ] Configurar AGP 9 (ver SKILL agp-9-upgrade)
- [ ] Configurar `local.properties` con placeholders de keys (documentar en README)
- [ ] Agregar `.gitignore` correcto para Android (incluir `local.properties`)
- [ ] Crear estructura de paquetes completa (vacía pero con packages)

#### Bloque: Hilt
- [ ] Agregar plugin Hilt + dependencias en `build.gradle.kts`
- [ ] Crear `@HiltAndroidApp` en `MediaFlowApplication`
- [ ] Crear `AppModule`, `DatabaseModule`, `NetworkModule` (vacíos inicialmente)

#### Bloque: Room
- [ ] Crear entidades: `MediaEntity`, `PlaylistEntity`, `PlaylistItemEntity`, `CacheEntry`
- [ ] Crear `Converters.kt` (`Source` enum, timestamps)
- [ ] Crear DAOs: `MediaDao`, `PlaylistDao`, `CacheDao` (operaciones básicas)
- [ ] Crear `AppDatabase` con WAL mode, versión 1
- [ ] Proveer `AppDatabase` y DAOs en `DatabaseModule`
- [ ] Test: inserción y lectura básica en in-memory DB

#### Bloque: Autenticación Google
- [ ] Configurar proyecto en Google Cloud Console (OAuth 2.0, Drive API habilitada)
- [ ] Agregar `google-services.json` al proyecto
- [ ] Implementar `DriveAuthManager` con Credential Manager
- [ ] Implementar `TokenManager` (EncryptedSharedPreferences)
- [ ] `AuthModule` Hilt para proveer `DriveAuthManager`
- [ ] Test manual: Sign-In funciona, token se guarda encriptado

#### Bloque: UI base
- [ ] Crear `ui/theme/` completo: `Color.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt`, `Theme.kt`
- [ ] Crear `WelcomeScreen` con botón "Continuar con Google"
- [ ] Crear `AppNavGraph` con Navigation 3 (ver SKILL navigation-3)
- [ ] Routing: si hay sesión activa → `LibraryScreen` (vacía), si no → `WelcomeScreen`

#### DoD de la Fase
- [ ] `./gradlew build` pasa sin warnings críticos
- [ ] App instala en dispositivo físico o emulador API 26+
- [ ] Sign-In con cuenta Google real funciona
- [ ] Al reabrir la app, la sesión persiste (no pide login de nuevo)
- [ ] Room DB creada correctamente (verificar con Database Inspector en AS)

---

## Fase 2 — Biblioteca Local
**Duración estimada:** 1–2 semanas
**Depende de:** Fase 1 completa
**Objetivo:** El usuario puede ver y reproducir sus archivos de audio locales.

### Entregable demostrable
App muestra la lista de audios del dispositivo con metadatos.
Tap en un ítem inicia reproducción (aunque sea básica, sin background todavía).

### Tareas

#### Bloque: MediaStore
- [ ] Implementar `LocalMediaDataSource` (consulta MediaStore para audio)
- [ ] Implementar mapeo `Cursor → MediaEntity` con todos los campos
- [ ] Manejar permisos `READ_MEDIA_AUDIO` (API 33+) y `READ_EXTERNAL_STORAGE` (<33)
- [ ] Pantalla de onboarding de permisos con explicación clara
- [ ] `ScanLocalLibraryUseCase` que persiste resultados en Room
- [ ] Test: `LocalMediaDataSource` con MediaStore mockeado

#### Bloque: Repository + UseCases
- [ ] Implementar `MediaRepositoryImpl`
- [ ] `GetLocalMediaUseCase` → `Flow<List<MediaItem>>`
- [ ] Mappers: `MediaEntity ↔ MediaItem` (domain model)
- [ ] Test unitario: `GetLocalMediaUseCase` con fake repository

#### Bloque: ViewModel + UI
- [ ] `LibraryViewModel` con `StateFlow<LibraryUiState>`
- [ ] `LibraryScreen`: `LazyColumn` con `key = { it.id }`, tabs (Todos / Artistas / Álbumes)
- [ ] `MediaCard` componente compartido (título, artista, duración, ícono de fuente)
- [ ] Estado vacío con ilustración si no hay archivos
- [ ] Estado de carga mientras escanea
- [ ] Test ViewModel: estado Success con lista, estado Empty

#### DoD de la Fase
- [ ] Lista de audios del dispositivo visible en pantalla en < 2s
- [ ] Metadatos correctos (título, artista, duración)
- [ ] Scroll fluido con 500+ ítems (verificar con Profiler)
- [ ] Permisos solicitados correctamente en Android 13+

---

## Fase 2.5 — Radio Internet
**Duración estimada:** 1 semana
**Depende de:** Fase 1 ✅ (Room + Hilt) · Fase 3 ✅ (MediaFlowPlaybackService + PlayerController)
**NO depende de:** Fase 2 — puede implementarse en paralelo o después de Fase 3.
**Objetivo:** El usuario puede buscar y escuchar emisoras de radio de internet vía RadioBrowser API (gratuita, 30.000+ emisoras).

### Entregable demostrable
Tab "Radio" en LibraryScreen. Búsqueda por nombre y browse por género.
Tap en emisora → stream reproduce en background. Favoritos persisten en Room.
Emisoras favoritas accesibles desde Android Auto.

### Tareas

Ver checklist detallado: `claude-docs/checklist-fase-2.5-radio.md` (T-100 a T-127)

#### Bloque J — Data (RadioBrowser API)
- [ ] T-100 Agregar `kotlinx.serialization` + `okhttp-mockwebserver` a libs.versions.toml
- [ ] T-101 `RadioBrowserDto.kt` — clases `@Serializable` para JSON response
- [ ] T-102 `RadioStation.kt` — domain model (sin Android)
- [ ] T-103 `RadioRepository.kt` — interfaz domain (search, byTag, favorites CRUD)
- [ ] T-104 `RadioBrowserApiClient.kt` — OkHttp calls a de1.api.radio-browser.info
- [ ] T-105 `RadioStationMapper.kt` — DTO → domain (maneja campos vacíos vs null)
- [ ] T-106 `RadioRepositoryImpl.kt` — implementación data layer
- [ ] T-107 `RadioModule.kt` — Hilt bindings + `@RadioApi` OkHttpClient separado

#### Bloque K — Room v1→v2
- [ ] T-110 `RadioStationEntity.kt` + mappers entity ↔ domain
- [ ] T-111 `RadioStationDao.kt` — insert, delete, getAllFavorites: Flow, isFavorite
- [ ] T-112 `Migration_1_2.kt` — CREATE TABLE radio_stations (no destructivo)
- [ ] T-113 `AppDatabase` v2 — agregar entidad + migration + nuevo DAO
- [ ] T-114 `DatabaseModule` — proveer `RadioStationDao`

#### Bloque L — UseCases
- [ ] T-115 `SearchRadioStationsUseCase` — query vacío → lista vacía sin llamada de red
- [ ] T-116 `GetRadioByGenreUseCase`
- [ ] T-117 `GetFavoriteRadiosUseCase` → `Flow<List<RadioStation>>` desde Room
- [ ] T-118 `ToggleRadioFavoriteUseCase` — guarda/borra en Room (idempotente)
- [ ] T-119 `PlayRadioUseCase` — crea `MediaItem` con `url_resolved` + metadata

#### Bloque M — UI
- [ ] T-120 `RadioStationCard` componente (favicon, nombre, país, codec, bitrate, ♡)
- [ ] T-121 `RadioScreen` — 3 tabs: Buscar · Género · Favoritos
- [ ] T-122 `RadioViewModel` — StateFlow<RadioUiState> + Flow favoritos
- [ ] T-123 Integrar en AppNavGraph + tab Radio en LibraryScreen
- [ ] T-124 Android Auto: nodo "Radio" en browse tree → lista favoritos

#### Bloque N — Tests + DoD
- [ ] T-125 `RadioRepositoryImplTest` con MockWebServer (4 casos)
- [ ] T-126 `RadioViewModelTest` con fake repository + Turbine (4 casos)
- [ ] T-127 DoD: stream en background, favoritos persisten, migration no rompe datos, Auto funciona

### DoD de la Fase
- [ ] Búsqueda "jazz" retorna emisoras en < 2s
- [ ] Stream reproduce en background (prueba: presionar Home, música continúa)
- [ ] Favorito guardado persiste tras kill + reabrir app
- [ ] Sin conexión: Tab Favoritos funciona offline, Buscar/Género muestran error claro
- [ ] Room migration 1→2: instalar sobre v1 existente no pierde datos de `media_items`
- [ ] DHU Android Auto: nodo Radio → favoritos → reproducción funcional
- [ ] `PlayerScreen`: SeekBar oculta/deshabilitada para streams (duración infinita)

---

## Fase 3 — Reproductor Core
**Duración estimada:** 2–3 semanas
**Depende de:** Fase 2 completa
**Objetivo:** Reproducción completa con background y Android Auto.

### Entregable demostrable
Reproducción de audio local con notificación, controles completos,
y la app aparece en Android Auto.

### Tareas

#### Bloque: Media3 Service
- [ ] Implementar `MediaFlowPlaybackService` (extiende `MediaLibraryService`)
- [ ] Registrar en `AndroidManifest.xml` con `foregroundServiceType="mediaPlayback"`
- [ ] Configurar `MediaSession` con metadata correcta
- [ ] `PlayerController` (`@Singleton`) como wrapper del `MediaController` de Media3
- [ ] `PlayerModule` Hilt para proveer `PlayerController`

#### Bloque: Reproducción
- [ ] `PlayMediaUseCase` — carga ítem en ExoPlayer y ejecuta play
- [ ] `GetPlayerStateUseCase` — expone `Flow<PlayerState>`
- [ ] `PlayerState` domain model (isPlaying, currentItem, progress, duration)
- [ ] Cola de reproducción: al tocar ítem, carga lista actual como queue
- [ ] Test: `PlayMediaUseCase` con ExoPlayer falso

#### Bloque: UI del reproductor
- [ ] `PlayerScreen`: carátula, título, artista, seek bar, controles, shuffle/repeat
- [ ] `MiniPlayer` componente: visible en todas las pantallas cuando hay reproducción
- [ ] Integrar `MiniPlayer` en el scaffold base de `AppNavGraph`
- [ ] `PlayerViewModel` conectado a `PlayerController`
- [ ] Animación: transición de `MiniPlayer` a `PlayerScreen` (shared element si es viable)

#### Bloque: Android Auto
- [ ] Implementar `MediaLibrarySession.Callback` para browse tree
- [ ] Browse tree: recientes, playlists, todos los ítems
- [ ] Búsqueda por voz (integración con `onSearch` de MediaLibrarySession)
- [ ] Test en emulador de Android Auto (Desktop Head Unit)

#### DoD de la Fase
- [ ] Audio reproduce correctamente desde `LibraryScreen`
- [ ] Al presionar Home, música continúa (verificar con Profiler / Battery Historian)
- [ ] Notificación con controles funciona
- [ ] Auriculares: play/pause y siguiente funcionan
- [ ] App aparece en Desktop Head Unit (emulador Auto)
- [ ] Sin ANR ni crash en 30 minutos de reproducción continua

---

## Fase 4 — Google Drive
**Duración estimada:** 2 semanas
**Depende de:** Fase 1 (auth), Fase 3 (reproductor)
**Objetivo:** El usuario puede listar y reproducir sus audios de Drive.

### Entregable demostrable
Sección Drive en la app muestra los archivos de audio del usuario.
Tap en un archivo de Drive inicia streaming. La lista se actualiza sola cada 30s.

### Tareas

#### Bloque: Drive API
- [ ] Implementar `DriveApiClient` (Drive API v3, listado por mimeType audio/*)
- [ ] `OkHttp` con `Authenticator` que refresca token cuando recibe 401
- [ ] Mapeo `Drive File → DriveFile (domain)` con campos relevantes
- [ ] `DrivePollingSource` con Flow + delay(30s) + distinctUntilChanged
- [ ] `DriveModule` Hilt para proveer cliente y polling source
- [ ] Test: `DriveApiClient` con MockWebServer

#### Bloque: Repository + UseCases
- [ ] `DriveRepositoryImpl`
- [ ] `GetDriveMediaUseCase` → `Flow<List<MediaItem>>`
- [ ] `ObserveDriveChangesUseCase` que expone el Flow del polling
- [ ] `DriveStreamUseCase` — obtiene URL de stream autenticada para ExoPlayer
- [ ] Test unitario con repositorio falso

#### Bloque: ExoPlayer + Drive stream
- [ ] `DriveDataSourceFactory` — `DefaultHttpDataSource.Factory` con header OAuth
- [ ] Integrar en `PlayerController` para detectar ítems Drive y usar factory correcta
- [ ] Manejo de error de stream (sin conexión, 403, timeout) → `PlayerState.Error`

#### Bloque: UI
- [ ] `DriveScreen`: lista de archivos Drive con indicador de fuente
- [ ] `DriveViewModel`: polling activo mientras pantalla visible, pausado en background
- [ ] Indicador de estado: cargando / conectado / sin conexión / error
- [ ] Pull-to-refresh manual para forzar actualización inmediata
- [ ] Indicador de buffering en `MiniPlayer` y `PlayerScreen` durante stream

#### DoD de la Fase
- [ ] Lista de audios Drive visible tras Sign-In
- [ ] Tap en ítem Drive reproduce por streaming sin descarga
- [ ] Nuevo archivo en Drive aparece en < 30s sin acción del usuario
- [ ] Sin conexión: se muestra estado de error claro, reproducción local sigue funcionando
- [ ] Token expirado: se renueva silenciosamente sin interrumpir stream

---

## Fase 5 — Playlists + Caché inteligente
**Duración estimada:** 2 semanas
**Depende de:** Fase 3 + Fase 4
**Objetivo:** Playlists funcionales y favoritos de Drive disponibles offline.

### Entregable demostrable
El usuario puede crear una playlist con audios locales y de Drive, y escuchar
sus favoritos de Drive sin internet.

### Tareas

#### Bloque: Playlists
- [ ] `PlaylistRepositoryImpl` con operaciones CRUD
- [ ] UseCases: `GetPlaylistsUseCase`, `CreatePlaylistUseCase`, `AddToPlaylistUseCase`, `ReorderPlaylistUseCase`, `DeleteFromPlaylistUseCase`
- [ ] `PlaylistScreen` con `LazyColumn` y `DragDropState` para reordenar
- [ ] Bottom sheet "Agregar a playlist" accesible desde long-press en cualquier ítem
- [ ] Reproducción de playlist: carga los ítems como queue en ExoPlayer
- [ ] Test: operaciones CRUD de playlist con in-memory DB

#### Bloque: Caché inteligente
- [ ] `CacheSyncWorker` (CoroutineWorker) con constraint WiFi
- [ ] `CacheDataSource` que verifica `cache_entries` antes de stream
- [ ] `SyncFavoritesUseCase` que encola `CacheSyncWorker` al marcar favorito
- [ ] `ClearExpiredCacheUseCase` + `PeriodicWorkRequest` semanal
- [ ] Indicador visual en `MediaCard` cuando ítem está disponible offline
- [ ] Test: `CacheSyncWorker` con `TestListenableWorkerBuilder`

#### Bloque: Settings
- [ ] `SettingsScreen`: cuenta conectada, espacio de caché usado, limpiar caché, cerrar sesión
- [ ] `SettingsViewModel`

#### DoD de la Fase
- [ ] CRUD de playlists completo y funcional
- [ ] Reordenar playlist con drag funciona
- [ ] Favorito marcado → archivo disponible offline en < 5 min (WiFi)
- [ ] Sin internet: favorito cacheado reproduce sin errores
- [ ] Limpieza de caché en Ajustes libera espacio real (verificar con `adb shell du`)

---

## Fase 6 — Polish y V1 publicable
**Duración estimada:** 2–3 semanas
**Depende de:** Fase 5 completa
**Objetivo:** App lista para publicar en Play Store.

### Entregable demostrable
App completa, con edge-to-edge, búsqueda funcional, Wear OS básico,
y pasando el checklist de release.

### Tareas

#### Bloque: Búsqueda FTS5
- [ ] Migration Room 1→2: agregar tabla virtual FTS5 para `media_items`
- [ ] `SearchScreen` + `SearchViewModel` con debounce 300ms
- [ ] Búsqueda unificada: local (FTS5) + Drive (filter en memoria del último polling)

#### Bloque: Edge-to-edge
- [ ] Aplicar SKILL edge-to-edge en todas las Activities
- [ ] Verificar: IME en SearchScreen, NavigationBar, StatusBar, listas con contentPadding

#### Bloque: Wear OS
- [ ] Módulo `:wear` (companion app mínima)
- [ ] Controles: play/pause, siguiente, anterior via `ChannelClient`
- [ ] Mostrar título actual en pantalla Wear

#### Bloque: Release checklist
- [ ] R8 analyzer (ver SKILL r8-analyzer)
- [ ] ProGuard rules correctas para Drive API, Media3, Hilt, Room
- [ ] `minifyEnabled = true` en release build type
- [ ] Network Security Config (`res/xml/network_security_config.xml`)
- [ ] Tests: cobertura > 80% Domain, > 60% Data
- [ ] Sin crashlytics de Crashlytics en 30 minutos de smoke test
- [ ] Capturas de pantalla para Play Store
- [ ] `README.md` actualizado con instrucciones de setup

#### DoD de la Fase
- [ ] `./gradlew :app:bundleRelease` sin errores
- [ ] APK release instalable y funcional
- [ ] Edge-to-edge correcto en todos los formularios y listas
- [ ] Búsqueda devuelve resultados relevantes en < 200ms
- [ ] Sin crash en 1 hora de uso continuo (audio + Drive + playlists)

---

## V2 — Por definir con datos reales

Se planificará después de que V1 esté en producción con usuarios reales.
Ideas candidatas (no comprometidas):
- Video streaming desde Drive
- Otros proveedores cloud (Dropbox)
- Equalizer
- Letras sincronizadas
- Backup de playlists en Drive

---

## Dependencias entre fases

```
Fase 1 ─────────────────────────────────────────────────────┐
   └── Fase 2 (Biblioteca local) ──────────────────────────┐│
          └── Fase 3 (Reproductor) ──────────────┐         ││
                  └── Fase 2.5 (Radio) ──────────┤         ││
Fase 1 ────────────────────────── Fase 4 (Drive)─┤         ││
                                                  └── Fase 5 ── Fase 6
```

- **Fase 2.5 depende de Fase 3** (necesita `PlayerController` para reproducir streams).
- Fase 3 y Fase 4 pueden desarrollarse en paralelo si hay dos personas.
- En solitario: completar Fase 3 → Fase 2.5 → Fase 4 → Fase 5 → Fase 6.
- Fase 2.5 NO depende de Fase 2 (no usa MediaStore ni archivos locales).

---

## Parche post-audit — DoD actualizado Fase 3 (H-04 + H-12)

### Fase 3 — DoD adicional

- [ ] `MediaFlowPlaybackService` extiende `MediaLibraryService` (NO solo `MediaSessionService`)
- [ ] `onGetLibraryRoot()`, `onGetChildren()` y `onSearch()` implementados con browse tree correcto
- [ ] Probado en Desktop Head Unit (DHU) emulador: root → playlists → ítems → reproducción
- [ ] Títulos de ítems en Auto: máximo 120 caracteres (truncar si es necesario)
- [ ] Thumbnails en Auto: máximo 200x200px
- [ ] **Review de Android Auto:** enviar la app a Google para revisión al finalizar Fase 3
  - Proceso: https://developer.android.com/training/cars/apps/submit-app
  - Tiempo estimado: 4–8 semanas
  - Planificar: el lanzamiento V1 no puede ocurrir hasta que la review esté aprobada
  - La review puede rechazar si se violan las UX constraints (máx 4 ítems en raíz, etc.)

### Impacto en cronograma
La review de Android Auto de 4–8 semanas debe iniciarse al terminar Fase 3.
Fases 4–6 pueden continuar en paralelo mientras la review está en curso.
V1 publicable (Fase 6) no se puede lanzar hasta que la review esté aprobada.
