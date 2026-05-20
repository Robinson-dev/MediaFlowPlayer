# Checklist Fase 1 — Fundación
**Proyecto:** MediaFlow Player
**Objetivo:** App compila, Sign-In funciona, Room inicializada, estructura lista para Claude Code.
**DoD global:** `./gradlew build` pasa + Sign-In con cuenta Google real funciona + Room DB creada.

---

## Bloque A — Proyecto Android

- [ ] **T-001** Crear proyecto en Android Studio
  - Template: Empty Activity (Compose)
  - Package: `com.mediaflow`
  - Min SDK: 26 | Target SDK: 35 | Kotlin DSL
  - DoD: proyecto abre sin errores en Android Studio

- [ ] **T-002** Configurar `libs.versions.toml`
  - Incluir: Kotlin 2.0+, Compose BOM 2024.09+, Hilt 2.52+, Room 2.6+,
    Media3 1.4+, Coroutines 1.8+, Credential Manager 1.3+, WorkManager 2.9+,
    Navigation 3, OkHttp 4.12+, Jetpack Security 1.1+, MockK, Turbine, Truth
  - DoD: todas las dependencias resuelven en Gradle sync sin conflictos

- [ ] **T-003** Configurar `build.gradle.kts` (app module)
  - Habilitar Compose, KSP (para Hilt + Room), buildFeatures.buildConfig = true
  - Release: minifyEnabled = true, shrinkResources = true
  - Agregar placeholder en `local.properties`: `GOOGLE_WEB_CLIENT_ID=`
  - DoD: `./gradlew assembleDebug` pasa

- [ ] **T-004** Crear estructura de paquetes completa
  - Crear todos los packages según CLAUDE.md (vacíos con `.gitkeep` o clase placeholder)
  - DoD: estructura visible en Android Studio sin errores de import

- [ ] **T-005** Configurar `.gitignore`
  - Incluir: `local.properties`, `*.jks`, `google-services.json` (solo si tiene secrets)
  - DoD: `git status` no muestra archivos sensibles como untracked

- [ ] **T-006** Configurar `res/xml/network_security_config.xml`
  - Producción: solo HTTPS. Debug: permite HTTP para emulador local si es necesario
  - Referenciar en `AndroidManifest.xml`
  - DoD: compilación no da warning de network security

---

## Bloque B — Hilt (Dependency Injection)

- [ ] **T-010** Agregar `@HiltAndroidApp` a `MediaFlowApplication`
  - Crear `MediaFlowApplication.kt`
  - Registrar en `AndroidManifest.xml`
  - DoD: app inicia sin `IllegalStateException` de Hilt

- [ ] **T-011** Crear módulos Hilt vacíos con estructura
  - `AppModule.kt` — `@Module @InstallIn(SingletonComponent)`
  - `DatabaseModule.kt` — para Room
  - `NetworkModule.kt` — para OkHttp + Drive
  - `AuthModule.kt` — para `DriveAuthManager`
  - `PlayerModule.kt` — para `PlayerController` (placeholder)
  - DoD: módulos compilan, Hilt no reporta errores de DI

---

## Bloque C — Room Database

- [ ] **T-020** Crear entidades Room
  - `MediaEntity.kt` — todos los campos según CLAUDE.md + ADR-005
  - `PlaylistEntity.kt`
  - `PlaylistItemEntity.kt` — PK compuesta
  - `CacheEntry.kt`
  - DoD: entidades compilan con `@Entity`, `@PrimaryKey`, índices correctos

- [ ] **T-021** Crear `Converters.kt`
  - `Source` enum ↔ String
  - `Long?` nullable — no necesita converter (Room lo maneja)
  - Registrar en `@TypeConverters` de `AppDatabase`
  - DoD: `@TypeConverters` no genera warning en compilación

- [ ] **T-022** Crear DAOs básicos
  - `MediaDao.kt`: `upsertAll()`, `getAll(): Flow<List<MediaEntity>>`, `getById()`, `deleteById()`, `getFavorites(): Flow<List<MediaEntity>>`
  - `PlaylistDao.kt`: CRUD básico + `getPlaylistWithItems(): Flow<PlaylistWithItems>`
  - `CacheDao.kt`: `insert()`, `getByMediaId()`, `deleteExpired(before: Long)`, `getAllEntries(): Flow<List<CacheEntry>>`
  - DoD: DAOs compilan con KSP, sin errores de Room

- [ ] **T-023** Crear `AppDatabase.kt`
  - `@Database(entities = [...], version = 1)`
  - WAL mode: `.setJournalMode(WRITE_AHEAD_LOGGING)`
  - DoD: `AppDatabase` compila, instancia se crea sin crash

- [ ] **T-024** Proveer Room en `DatabaseModule`
  - `@Provides @Singleton fun provideDatabase(...)`: `AppDatabase`
  - `@Provides fun provideMediaDao(db)`, idem para Playlist y Cache DAOs
  - DoD: Hilt resuelve todas las dependencias de Room sin errores

- [ ] **T-025** Test de base de datos
  - `MediaDaoTest.kt` con `Room.inMemoryDatabaseBuilder`
  - Casos: insertar `MediaEntity`, leer con `Flow`, upsert (actualizar)
  - DoD: tests verdes en `./gradlew test`

---

## Bloque D — Autenticación Google

- [ ] **T-030** Configurar proyecto en Google Cloud Console
  - Crear proyecto o usar existente
  - Habilitar Google Drive API v3
  - Crear OAuth 2.0 credentials (Android + Web application types)
  - Copiar `Web Client ID` a `local.properties`
  - Copiar `google-services.json` al módulo app
  - DoD: credenciales creadas, `google-services.json` en proyecto

- [ ] **T-031** Crear `TokenManager.kt`
  - `EncryptedSharedPreferences` con `MasterKey.AES256_GCM`
  - Métodos: `saveToken(token: String)`, `getToken(): String?`, `clearToken()`
  - DoD: token se guarda y recupera correctamente (test manual con Log temporal)

- [ ] **T-032** Crear `DriveAuthManager.kt`
  - Inyectar `Context` via Hilt (`@ApplicationContext`)
  - `suspend fun signIn(): Result<GoogleIdTokenCredential>`
  - `suspend fun signOut()`
  - `fun isSignedIn(): Boolean`
  - Usar `CredentialManager.create(context)`
  - DoD: Sign-In muestra selector de cuenta Google en dispositivo físico

- [ ] **T-033** Registrar `DriveAuthManager` en `AuthModule`
  - `@Provides @Singleton fun provideDriveAuthManager(...): DriveAuthManager`
  - DoD: Hilt inyecta sin errores

---

## Bloque E — UI Base

- [ ] **T-040** Crear sistema de diseño (`ui/theme/`)
  - `Color.kt`: paleta dark/light (dark como default para reproductor — colores profundos)
  - `Type.kt`: escala tipográfica con Plus Jakarta Sans (Google Fonts)
  - `Shape.kt`: radios consistentes (4dp small, 12dp medium, 24dp large)
  - `Spacing.kt`: `object AppSpacing { val xs = 4.dp; val sm = 8.dp; val md = 16.dp; val lg = 24.dp; val xl = 32.dp }`
  - `Theme.kt`: `MediaFlowTheme` que une todo con `MaterialTheme`
  - DoD: Preview de un `Text` con el tema no muestra errores

- [ ] **T-041** Crear `MainActivity.kt`
  - `@AndroidEntryPoint`
  - `enableEdgeToEdge()` antes de `setContent` (ver SKILL edge-to-edge)
  - `setContent { MediaFlowTheme { AppNavGraph() } }`
  - DoD: app abre con fondo del tema correcto

- [ ] **T-042** Crear `AppNavGraph.kt` con Navigation 3
  - Rutas: `Welcome`, `Library`, `Player`, `Drive`, `Playlists`, `Search`, `Settings`
  - Lógica inicial: si `TokenManager.getToken() != null` → `Library`, si no → `Welcome`
  - DoD: navegación entre screens vacías funciona sin crash

- [ ] **T-043** Crear `WelcomeScreen.kt`
  - Logo/ilustración placeholder (puede ser ícono de Material)
  - Texto: "MediaFlow" + subtítulo breve
  - Botón "Continuar con Google" → llama a `DriveAuthManager.signIn()`
  - Si Sign-In OK → navegar a `Library`
  - Si error → `Snackbar` con mensaje
  - DoD: pantalla visible, botón funcional en dispositivo físico

- [ ] **T-044** Crear `LibraryScreen.kt` (placeholder)
  - Scaffold con TopAppBar "Mi Biblioteca"
  - Texto "Próximamente..." en el centro
  - DoD: pantalla accesible tras Sign-In

---

## Bloque F — Verificación Final Fase 1

- [ ] **T-050** Smoke test completo
  - Instalar en dispositivo físico (no solo emulador)
  - Flujo: abrir app → `WelcomeScreen` → Sign-In → `LibraryScreen` placeholder
  - Cerrar app completamente → reabrir → va directamente a `LibraryScreen` (sesión persistida)
  - Ir a Ajustes (si está) → cerrar sesión → vuelve a `WelcomeScreen`
  - DoD: flujo completo sin crash ni ANR

- [ ] **T-051** Verificar Room con Database Inspector
  - Abrir Android Studio → View → Tool Windows → App Inspection → Database Inspector
  - Verificar que las 4 tablas existen con el schema correcto
  - DoD: tablas visibles y estructura correcta en inspector

- [ ] **T-052** Build de release
  - `./gradlew :app:assembleRelease`
  - DoD: APK release generado sin errores (puede haber warnings de ProGuard — documentar)

---

## Notas para Claude Code

1. **Orden estricto:** respetar el orden de bloques A → B → C → D → E → F.
   Room necesita Hilt. Auth necesita Room (para TokenManager). UI necesita Auth.

2. **No implementar lógica de negocio en Fase 1.** Solo infraestructura.
   `LibraryScreen` es un placeholder. `PlayerController` no existe aún.

3. **El `google-services.json` y `local.properties` son secretos.** No generarlos
   con valores reales — crear versiones `.template` con placeholders y documentar
   dónde el desarrollador los consigue.

4. **Si hay error de Hilt en compilación:** verificar que `ksp` está aplicado como plugin
   y que `@AndroidEntryPoint` está en `MainActivity` y `@HiltAndroidApp` en `Application`.

5. **Edge-to-edge desde el inicio:** `enableEdgeToEdge()` en `MainActivity.onCreate()`
   antes de `setContent`. No agregarlo después — es costoso de retroactivar.

---

## Parches post-audit — huecos críticos H-01 a H-06

### Bloque G — Google Cloud Console (H-01 + H-02)

- [ ] **T-060** Crear proyecto en Google Cloud Console
  - Ir a https://console.cloud.google.com → Nuevo proyecto → Nombre: "MediaFlow"
  - Habilitar API: "Google Drive API v3"
  - DoD: API habilitada y visible en "APIs habilitadas"

- [ ] **T-061** Crear OAuth Client ID tipo Android (para Sign-In)
  - Credentials → Create Credentials → OAuth Client ID → Android
  - Package name: `com.mediaflow`
  - SHA-1 debug: obtener con `./gradlew signingReport` → tomar el SHA1 de "debug"
  - Guardar el Client ID resultante (no se usa directamente en código, pero debe existir)
  - DoD: credential de tipo Android creado en la consola

- [ ] **T-062** Crear OAuth Client ID tipo Web (para Credential Manager)
  - Credentials → Create Credentials → OAuth Client ID → Web application
  - Copiar el Web Client ID generado
  - Pegar en `local.properties` como `GOOGLE_WEB_CLIENT_ID=<valor>`
  - DoD: `BuildConfig.GOOGLE_WEB_CLIENT_ID` no está vacío en tiempo de compilación

- [ ] **T-063** Registrar SHA-1 de release
  - Generar keystore de release: `keytool -genkey -v -keystore mediaflow-release.jks ...`
  - Obtener SHA-1: `keytool -list -v -keystore mediaflow-release.jks`
  - Agregar SHA-1 al OAuth Client ID Android en la consola (puede tener múltiples)
  - Guardar `mediaflow-release.jks` en lugar SEGURO fuera del repositorio
  - Documentar la contraseña del keystore en gestor de contraseñas (no en el repo)
  - DoD: SHA-1 de release registrado en consola, keystore guardado de forma segura

### Bloque H — Manifest crítico (H-05 + H-06)

- [ ] **T-064** Agregar `<queries>` al AndroidManifest.xml
  - Agregar el bloque `<queries>` con intents de audio/* y video/*
  - Ver ejemplo completo en sección "Permisos Android" de CLAUDE.md
  - DoD: en Android 11+ (API 30+), `LocalMediaDataSource` retorna archivos de música

- [ ] **T-065** Declarar `MediaFlowPlaybackService` en Manifest con `foregroundServiceType`
  - Agregar `<service>` con `android:foregroundServiceType="mediaPlayback"`
  - Agregar `intent-filter` con `MediaLibraryService` y `MediaBrowserService`
  - Ver ejemplo completo en sección "Permisos Android" de CLAUDE.md
  - DoD: en Android 14+ (API 34), el servicio arranca sin `MissingForegroundServiceTypeException`

- [ ] **T-066** Verificar Manifest en emulador API 30 y API 34
  - Smoke test en dos emuladores: API 30 (H-05) y API 34 (H-06)
  - En API 30: `LocalMediaDataSource` debe devolver archivos (no lista vacía)
  - En API 34: `MediaFlowPlaybackService` debe iniciar sin crash
  - DoD: ambos emuladores pasan sin crash en el flujo de Sign-In → LibraryScreen

### Bloque I — AppStartState y WelcomeScreen actualizada (ADR-009)

- [ ] **T-067** Crear `AppStartState` y `GetAppStartStateUseCase`
  - `AppStartState` en `domain/model/` con propiedades: `canStart`, `showLocalTab`, `showDriveTab`
  - `AudioPermissionChecker` como interfaz en `domain/` (implementación en `data/` con Android)
  - `GetAppStartStateUseCase` combina `TokenManager` + `AudioPermissionChecker`
  - DoD: UseCase retorna el estado correcto en los 4 escenarios (test unitario con fakes)

- [ ] **T-068** `WelcomeScreen` con una sola acción
  - Una sola acción: botón "Continuar con Google" → Sign-In → navegar a LibraryScreen
  - Sin opción "Usar sin cuenta" — Sign-In es obligatorio
  - Si Sign-In falla: Snackbar con mensaje de error, permanece en WelcomeScreen
  - DoD: Sign-In exitoso navega a LibraryScreen; cancelación/error permanece en Welcome

- [ ] **T-069** `AppNavGraph` con routing basado en `AppStartState`
  - `AppViewModel` (@ActivityRetainedScoped) expone `AppStartState` via `StateFlow`
  - `startDestination`: `Routes.Welcome` si `!isSignedIn`, `Routes.Library` si `isSignedIn`
  - DoD: sin Sign-In → WelcomeScreen; con Sign-In → LibraryScreen (con o sin permisos de audio)
