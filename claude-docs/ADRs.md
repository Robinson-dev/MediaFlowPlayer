# ADRs — Architecture Decision Records
# MediaFlow Player

---

## ADR-001: Media3 MediaSessionService vs ForegroundService manual

**Estado:** Aceptado
**Fecha:** Mayo 2026

### Contexto
MediaFlow necesita reproducción de audio en background con soporte para Android Auto
y Wear OS. Hay dos caminos: ForegroundService manual con ExoPlayer, o
MediaSessionService de Media3.

### Opciones consideradas

**Opción A: ForegroundService manual + ExoPlayer standalone**
- Pros: control total, familiar para devs Android legacy
- Contras: requiere implementar manualmente la MediaSession, los MediaButton receivers,
  la integración con Android Auto (MediaBrowserService), y el manejo del lifecycle.
  Mucho boilerplate propenso a errores. Deprecated en Android 14+.

**Opción B: MediaSessionService de Media3 (elegida)**
- Pros: MediaSession integrada automáticamente, soporte Android Auto out-of-the-box
  via MediaLibraryService, manejo correcto del lifecycle, compatible con Wear OS,
  notificaciones de reproducción sin código extra. Es el estándar actual de Google.
- Contras: curva de aprendizaje inicial, requiere entender el modelo Media3.

**Opción C: Biblioteca de terceros (ExoPlayer + MediaController custom)**
- Pros: ninguno que no tenga Media3
- Contras: dependencia externa innecesaria; Media3 es ExoPlayer bajo el capó.

### Decisión
**Media3 MediaSessionService** (Opción B).

### Consecuencias
- `PlayerController` como `@Singleton` Hilt que envuelve `ExoPlayer`
- `MediaFlowPlaybackService` extiende `MediaLibraryService` (para Auto)
- Registrado en `AndroidManifest.xml` con `foregroundServiceType="mediaPlayback"`
- Para Wear OS: relay de controles via `ChannelClient` desde una companion app mínima
- Un solo ExoPlayer compartido por toda la app; la UI lo controla via `MediaController`

---

## ADR-002: Google Credential Manager vs Google Sign-In legacy

**Estado:** Aceptado
**Fecha:** Mayo 2026

### Contexto
La app necesita autenticación con Google para acceder a Drive API. Existen dos APIs:
la librería `play-services-auth` legacy y la nueva `Credential Manager` API.

### Opciones consideradas

**Opción A: `play-services-auth` (GoogleSignIn legacy)**
- Pros: amplia documentación histórica, familiar
- Contras: deprecada desde 2023, no recibe nuevas features, UI desactualizada,
  no compatible con Android 14+ passkeys/biometría unificada.

**Opción B: Credential Manager API (elegida)**
- Pros: API moderna y unificada (soporta Google, passkeys, contraseñas),
  UI nativa actualizada, mantenida activamente por Google, alineada con
  las guidelines de seguridad de Android 14+.
- Contras: requiere `androidx.credentials:credentials-play-services-auth`.

### Decisión
**Credential Manager API** (Opción B).

### Consecuencias
- Dependencia: `androidx.credentials:credentials-play-services-auth:1.3+`
- `DriveAuthManager` encapsula toda la lógica de autenticación (`@Singleton`)
- Scope solicitado: `DriveScopes.DRIVE_READONLY` (mínimo necesario)
- Token OAuth almacenado en `EncryptedSharedPreferences` con `MasterKey.AES256_GCM`
- Refresh automático via OkHttp `Authenticator` (no `Interceptor`) para evitar
  requests duplicados cuando el token expira
- En tests: `DriveAuthManager` se mockea via interfaz `AuthProvider`

---

## ADR-003: Estrategia de caché Drive

**Estado:** Aceptado
**Fecha:** Mayo 2026

### Contexto
Los archivos de Drive se reproducen por streaming. El usuario quiere escuchar
sus favoritos sin internet. Necesitamos definir cuándo, cómo y cuánto cachear.

### Opciones consideradas

**Opción A: Caché manual completa (descargar todo Drive)**
- Pros: experiencia offline total
- Contras: uso de almacenamiento descontrolado, batería, datos móviles. Inaceptable.

**Opción B: Caché manual explícita (el usuario descarga lo que quiere)**
- Pros: control total del usuario
- Contras: fricción; el usuario tiene que recordar descargar antes de salir de casa.

**Opción C: Caché inteligente por favoritos (elegida)**
- Pros: automática pero acotada. Solo descarga lo que el usuario marcó como favorito.
  Respeta WiFi-only. Expira en 30 días. El usuario tiene visibilidad y control en Ajustes.
- Contras: requiere WorkManager + lógica de expiración.

### Decisión
**Caché inteligente por favoritos** (Opción C).

### Consecuencias
- Tabla `cache_entries` separada de `media_items` (ciclos de vida distintos)
- `CacheSyncWorker` (CoroutineWorker) encolado por WorkManager al marcar favorito
- Constraint: `NetworkType.UNMETERED` (solo WiFi)
- Archivos guardados en `context.filesDir/cache/drive/<media_id>.<ext>`
- `expires_at = downloadedAt + 30 días` (configurable en el futuro)
- `ClearExpiredCacheUseCase` corre como `PeriodicWorkRequest` semanal
- Al reproducir ítem Drive: `CacheDataSource` tiene prioridad sobre stream remoto
- El usuario puede ver uso de caché en `SettingsScreen` y limpiar manualmente

---

## ADR-004: Polling vs Push Notifications para cambios en Drive

**Estado:** Aceptado
**Fecha:** Mayo 2026

### Contexto
La app necesita detectar cuando el usuario agrega o elimina archivos de audio en Drive
para reflejar esos cambios en la biblioteca de Drive de la app.

### Opciones consideradas

**Opción A: Drive Push Notifications (Webhooks)**
- Pros: cambios en tiempo real (~segundos de latencia)
- Contras: requiere un servidor backend propio para recibir los webhooks de Google.
  Añade infraestructura, costo y complejidad operacional innecesarios para este proyecto.
  Los webhooks de Drive expiran y necesitan renovación periódica.

**Opción B: Polling periódico con Flow (elegida)**
- Pros: sin servidor backend, implementación simple con `flow { while(true) { emit(); delay() } }`,
  latencia de 30 segundos es aceptable para el caso de uso.
- Contras: 2 requests innecesarios por minuto si Drive no cambió.
  Mitigado con `distinctUntilChanged()` para no recomponer la UI sin cambios.

**Opción C: Manual (el usuario refresca con pull-to-refresh)**
- Pros: sin requests automáticos
- Contras: mala UX; el usuario tiene que recordar refrescar. No cumple RF-06.

### Decisión
**Polling periódico con Flow** (Opción B).

### Consecuencias
- `DrivePollingSource.kt` implementa `Flow<List<DriveFile>>` con `delay(30_000)`
- `distinctUntilChanged()` evita emisiones duplicadas si Drive no cambió
- `flowOn(Dispatchers.IO)` garantiza que el polling no corra en el main thread
- `SharingStarted.WhileSubscribed(5_000)` en el ViewModel evita polling cuando
  no hay suscriptores activos (app en background con UI no visible)
- Pull-to-refresh manual disponible como complemento (fuerza refresh inmediato)
- Cuota Drive API: 100 requests/100s por usuario — 2 req/min está muy dentro del límite

---

## ADR-005: Schema de base de datos Room

**Estado:** Aceptado
**Fecha:** Mayo 2026

### Contexto
Necesitamos persistir: metadatos de medios (local + Drive), playlists, relaciones
playlist-ítem, y entradas de caché. Hay decisiones de diseño que impactan la
escalabilidad y la corrección del sync.

### Decisiones tomadas

**5.1 — UUID como PK en todas las entidades**
- Razón: los ítems de Drive ya tienen IDs de tipo string (file ID de Drive).
  Los locales también necesitan IDs estables (la URI puede cambiar).
  UUID garantiza unicidad sin autoincrement y es compatible con un futuro backend.
- Consecuencia: `@PrimaryKey val id: String` en todas las entidades. No `autoGenerate`.

**5.2 — `source` como TEXT + CHECK constraint en lugar de enum nativo**
- Razón: SQLite no tiene tipo ENUM. TEXT con CHECK es más fácil de migrar
  (agregar `YOUTUBE` en el futuro no requiere migración destructiva de tipo).
- Implementación: `TypeConverter` en Room mapea el enum Kotlin `Source` ↔ String en DB.
- Valores: `CHECK (source IN ('LOCAL', 'DRIVE'))`

**5.3 — `cache_entries` como tabla separada de `media_items`**
- Razón: una media puede existir sin caché, y el caché puede expirar sin afectar
  la media. Son entidades con ciclos de vida distintos.
  Alternativa rechazada: columnas `cached_path` y `expires_at` directamente en
  `media_items` — contamina la entidad con responsabilidad de infraestructura.

**5.4 — `playlist_items` con columna `position` para orden**
- Razón: permite reordenar sin recrear filas. El orden se gestiona actualizando
  los valores de `position` en una `@Transaction`.
- PK compuesta `(playlist_id, media_id)` evita duplicados en la misma playlist.

**5.5 — WAL mode habilitado**
- Razón: mejora performance en lecturas concurrentes (UI leyendo mientras WorkManager escribe).
- Implementación: `.setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)`

**5.6 — Índices**
```sql
-- Queries frecuentes que necesitan índice:
INDEX idx_media_source ON media_items(source)           -- filtrar LOCAL vs DRIVE
INDEX idx_media_favorite ON media_items(is_favorite)    -- para sync de favoritos
INDEX idx_media_last_played ON media_items(last_played_at DESC) -- recientes
INDEX idx_cache_expires ON cache_entries(expires_at)    -- limpieza de expirados
```

### Schema completo versión 1

```sql
CREATE TABLE media_items (
    id TEXT PRIMARY KEY NOT NULL,
    title TEXT NOT NULL,
    artist TEXT,
    album TEXT,
    duration_ms INTEGER NOT NULL DEFAULT 0,
    source TEXT NOT NULL CHECK (source IN ('LOCAL', 'DRIVE')),
    file_path TEXT,
    drive_file_id TEXT,
    mime_type TEXT NOT NULL,
    size_bytes INTEGER NOT NULL DEFAULT 0,
    is_favorite INTEGER NOT NULL DEFAULT 0,
    last_played_at INTEGER,
    created_at INTEGER NOT NULL
);

CREATE TABLE playlists (
    id TEXT PRIMARY KEY NOT NULL,
    name TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE TABLE playlist_items (
    playlist_id TEXT NOT NULL REFERENCES playlists(id) ON DELETE CASCADE,
    media_id TEXT NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    position INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (playlist_id, media_id)
);

CREATE TABLE cache_entries (
    media_id TEXT PRIMARY KEY NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    local_path TEXT NOT NULL,
    downloaded_at INTEGER NOT NULL,
    expires_at INTEGER NOT NULL,
    size_bytes INTEGER NOT NULL DEFAULT 0
);
```

### Consecuencias
- `AppDatabase` versión 1; las migraciones serán secuenciales (1→2, 2→3, nunca saltar)
- `Converters.kt` maneja: `Source` enum ↔ String, `Long?` nullable timestamps
- `@Transaction` obligatorio en operaciones que tocan `playlist_items` + `playlists`
- FTS5 virtual table se agrega en Fase 6 (migration 1→2) para búsqueda de texto

---

## ADR-006: Google Credential Manager — flujo de autenticación en dos pasos

**Estado:** Aceptado
**Fecha:** Mayo 2026

### Contexto
La nueva API de Credential Manager separa la identidad del usuario (quién eres) de la
autorización de la app (qué puede hacer). No es un solo flujo como la API legacy.

### Decisión
Implementar `DriveAuthManager.signIn()` como dos llamadas secuenciales:

**Paso 1 — Identidad:**
```kotlin
val credentialManager = CredentialManager.create(context)
val request = GetCredentialRequest(listOf(GetGoogleIdOption(...)))
val result = credentialManager.getCredential(context, request)
// → GoogleIdTokenCredential: idToken, displayName, email
```

**Paso 2 — Autorización Drive:**
```kotlin
val authRequest = AuthorizationRequest.builder()
    .setRequestedScopes(listOf(Scope(DriveScopes.DRIVE_READONLY)))
    .build()
val authResult = Identity.getAuthorizationClient(context).authorize(authRequest).await()
// → AuthorizationResult: accessToken para Drive API
```

### Almacenamiento de tokens
- `idToken` → `TokenManager` con clave `"google_id_token"`
- `accessToken` Drive → `TokenManager` con clave `"drive_access_token"`
- Refresh: `OkHttp Authenticator` con `synchronized(this)` para evitar refresh concurrente

### Consecuencias
- `DriveAuthManager` tiene dos métodos: `signIn()` y `refreshDriveToken()`
- `isSignedIn()` verifica ambos tokens presentes
- Si el `accessToken` expira (error 401), solo se refresca el paso 2, no el Sign-In completo
- SHA-1 del keystore de debug Y release deben estar registrados en Google Cloud Console

---

## ADR-007: MiniPlayer — posición en la jerarquía de Compose

**Estado:** Aceptado
**Fecha:** Mayo 2026

### Contexto
El MiniPlayer debe ser visible en todas las pantallas mientras hay reproducción activa,
sin duplicar código en cada Screen. Hay tres opciones de implementación en Compose.

### Opciones consideradas

**Opción A: MiniPlayer en cada Screen individualmente**
- Contras: duplicación, estado difícil de sincronizar, animaciones inconsistentes.

**Opción B: MiniPlayer en el NavHost como overlay**
- Contras: Navigation 3 no tiene soporte nativo para overlays globales.

**Opción C: MiniPlayer en el Scaffold global del AppNavGraph (elegida)**
- Pros: un solo lugar, estado compartido via `PlayerViewModel` (@Singleton), `AnimatedVisibility`
  controla visibilidad reactivamente. Screens solo necesitan `contentPadding` correcto.

### Decisión
```kotlin
// AppNavGraph.kt
Scaffold(bottomBar = { BottomNav() }) { padding ->
    Box(Modifier.padding(padding)) {
        NavHost(...)
        AnimatedVisibility(
            visible = playerState.currentItem != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            MiniPlayer(Modifier.navigationBarsPadding())
        }
    }
}
```

### Consecuencias
- `PlayerViewModel` es `@ActivityRetainedScoped` en Hilt (sobrevive a recreación de Activity)
- Las Screens con LazyColumn usan `contentPadding = PaddingValues(bottom = MiniPlayerHeight)`
  donde `MiniPlayerHeight = 72.dp` (constante en `AppSpacing`)
- `MiniPlayer` al hacer tap navega a `PlayerScreen`

---

## ADR-008: Wear OS — DataClient vs ChannelClient para control de media

**Estado:** Aceptado
**Fecha:** Mayo 2026

### Contexto
La companion app de Wear OS necesita mostrar el estado de reproducción actual
(título, artista, isPlaying) y enviar comandos al teléfono (play, pause, skip).

### Opciones consideradas

**Opción A: ChannelClient**
- Diseñado para transferencia de archivos/streams grandes. Overhead innecesario para
  mensajes de control de < 1KB. Latencia mayor. Incorrecto para este caso de uso.

**Opción B: DataClient + MessageClient (elegida)**
- `DataClient`: sincronización de estado Phone → Wear (PlayerState serializado como JSON).
  Reactivo: Wear recibe actualizaciones automáticamente cuando el state cambia en Phone.
- `MessageClient`: comandos Wear → Phone (PLAY, PAUSE, SKIP_NEXT). Fire-and-forget, baja latencia.

### Implementación
```kotlin
// Phone side — enviar estado cuando PlayerState cambia
val dataMap = DataMap().apply {
    putString("title", playerState.currentItem?.title ?: "")
    putBoolean("isPlaying", playerState.isPlaying)
    putLong("positionMs", playerState.positionMs)
}
Wearable.getDataClient(context).putDataItem(
    PutDataMapRequest.create("/player_state").apply { dataMap.copyToDataMap(this.dataMap) }.asPutDataRequest()
)

// Wear side — recibir estado
Wearable.getDataClient(context).addListener { dataEvents ->
    dataEvents.forEach { event ->
        if (event.dataItem.uri.path == "/player_state") {
            val map = DataMapItem.fromDataItem(event.dataItem).dataMap
            // actualizar UI del reloj
        }
    }
}
```

### Consecuencias
- El módulo `:wear` tiene su propio `WearPlayerViewModel` que escucha `DataClient`
- Los comandos van por `MessageClient` al path `/media_command` con payload `"PLAY"`, `"PAUSE"`, `"SKIP_NEXT"`
- El teléfono registra un `MessageClient.OnMessageReceivedListener` en `MediaFlowPlaybackService`
- Latencia típica DataClient: 100–500ms (aceptable para UI de reloj)

---

## ADR-009: Matriz de estados de inicio — routing en AppNavGraph

**Estado:** Aceptado — revisado Mayo 2026
**Fecha:** Mayo 2026

### Contexto
Sign-In con Google es **obligatorio** para usar la app. Sin Sign-In no hay acceso,
independientemente de si el usuario tiene archivos locales o no.
Los permisos de almacenamiento local son opcionales: si se niegan, la app funciona
en modo Drive-only. Si se conceden, la app muestra biblioteca local + Drive.

### Decisión

**Dos estados de inicio posibles (Sign-In es gate keeper):**

| `isSignedIn` | `hasAudioPermission` | Destino | Tabs visibles |
|---|---|---|---|
| ❌ | cualquiera | `WelcomeScreen` | — Sign-In requerido |
| ✅ | ✅ | `LibraryScreen` | Local · Drive · Playlists |
| ✅ | ❌ | `LibraryScreen` | Drive · Playlists (+ banner "Conceder acceso local") |

**Sign-In es la única puerta de entrada a la app.**
Sin cuenta Google → `WelcomeScreen` siempre, sin excepción.

> **Decisión de negocio confirmada:** MediaFlow es una app Drive-first, no un reproductor
> genérico. El Sign-In obligatorio es intencional y tiene fricción prácticamente cero:
> Android requiere cuenta Google para activarse — cualquier usuario que haya instalado
> la app desde Play Store ya tiene una cuenta Google. Credential Manager la detecta
> automáticamente; en la mayoría de los casos es un solo tap sin escribir nada.
> No implementar flujo alternativo sin cuenta aunque parezca una mejora de UX — cambia el producto.

### Implementación

```kotlin
// domain/model/AppStartState.kt
data class AppStartState(
    val isSignedIn: Boolean,
    val hasAudioPermission: Boolean
) {
    val canStart: Boolean get() = isSignedIn || hasAudioPermission
    val showLocalTab: Boolean get() = hasAudioPermission
    val showDriveTab: Boolean get() = isSignedIn
}

// ui/navigation/AppNavGraph.kt
val startDestination = if (startState.canStart) Routes.Library else Routes.Welcome

// LibraryScreen recibe AppStartState y renderiza tabs condicionalmente
// El banner "Conceder acceso local" aparece cuando !hasAudioPermission && isSignedIn
// El banner "Conectar Google Drive" aparece cuando !isSignedIn && hasAudioPermission
```

### Banner contextual en LibraryScreen

```
Caso: Sign-In ✅, permisos ❌  (único banner posible — Sign-In ya fue superado)
→ Banner superior: "Tus archivos locales no son accesibles.
   [Conceder permiso] [No, gracias]"
   Al tocar "No, gracias": banner se oculta permanentemente (DataStore flag)
   Si permiso denegado permanentemente: botón "Ir a Ajustes del sistema"
```

No existe banner "Conectar Google Drive" — el Sign-In es obligatorio antes de entrar.

### Consecuencias
- `AppStartState` vive en `domain/model/` — es lógica de negocio, no de UI
- `GetAppStartStateUseCase` evalúa: si `!isSignedIn` → `canStart = false`, punto
- `AppNavGraph` consume `AppStartState` via `AppViewModel` (`@ActivityRetainedScoped`)
- `LibraryViewModel` recibe `AppStartState` para mostrar/ocultar tab Local
- Un solo flag en `DataStore<Preferences>`: `banner_local_dismissed`
- El permiso `PERMANENT_DENIAL` (shouldShowRationale = false) muestra botón
  "Ir a Ajustes del sistema" en lugar de la solicitud normal
- `WelcomeScreen` tiene **una sola acción**: "Continuar con Google" (sin opción "Usar sin cuenta")
