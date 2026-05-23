# Checklist Fase 2.5 — Radio Internet
**Proyecto:** MediaFlow Player
**Objetivo:** El usuario puede buscar, explorar por género y escuchar emisoras de radio de internet vía RadioBrowser API.
**DoD global:** Búsqueda funciona, stream reproduce en background con notificación, favoritos persisten en Room.
**Depende de:** Fase 1 ✅ (Room + Hilt + Auth) · Fase 3 ✅ (MediaFlowPlaybackService + PlayerController)
**NO depende de:** Fase 2 (biblioteca local) — puede implementarse en paralelo.

---

## Por qué RadioBrowser

- API pública y gratuita: 30.000+ emisoras, sin clave de API.
- Responde a `GET /json/stations/search?name=...` — sin auth.
- `url_resolved` es la URL de stream real (evita redirects en ExoPlayer).
- OkHttp ya está en el proyecto — solo falta un parser JSON.

**URL base:** `https://de1.api.radio-browser.info` (servidor europeo estable).
Para producción: usar `https://all.api.radio-browser.info` (DNS round-robin, OkHttp lo balancea automáticamente).

**Endpoints usados:**
```
GET /json/stations/search?name={q}&limit=30&order=clickcount&hidebroken=true
GET /json/stations/bytag/{tag}?limit=30&order=clickcount&hidebroken=true
GET /json/tags?order=stationcount&limit=50&hidebroken=true   # géneros populares
```

---

## Bloque J — Data Layer (RadioBrowser API)

- [ ] **T-100** Agregar dependencias en `libs.versions.toml` y `build.gradle.kts`

  ```toml
  # libs.versions.toml
  [versions]
  kotlinxSerialization = "1.7.3"
  # okHttp ya existe — usar misma versión para mockwebserver

  [libraries]
  kotlinx-serialization-json = { group = "org.jetbrains.kotlinx", name = "kotlinx-serialization-json", version.ref = "kotlinxSerialization" }
  okhttp-mockwebserver = { group = "com.squareup.okhttp3", name = "mockwebserver", version.ref = "okHttp" }

  [plugins]
  kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
  ```
  - En `build.gradle.kts`: agregar plugin `alias(libs.plugins.kotlin.serialization)` y dependencias.
  - DoD: `./gradlew build` pasa sin conflictos de versión.

- [ ] **T-101** Crear `RadioBrowserDto.kt` en `data/radio/`

  ```kotlin
  // data/radio/RadioBrowserDto.kt
  @Serializable
  data class RadioStationDto(
      @SerialName("stationuuid") val stationUuid: String,
      @SerialName("name") val name: String,
      @SerialName("url_resolved") val urlResolved: String,
      @SerialName("favicon") val favicon: String = "",
      @SerialName("tags") val tags: String = "",        // "jazz,blues" — separado por comas
      @SerialName("country") val country: String = "",
      @SerialName("countrycode") val countryCode: String = "",
      @SerialName("language") val language: String = "",
      @SerialName("codec") val codec: String = "",
      @SerialName("bitrate") val bitrate: Int = 0
  )

  @Serializable
  data class RadioTagDto(
      @SerialName("name") val name: String,
      @SerialName("stationcount") val stationCount: Int
  )
  ```
  - DoD: clases compilan con plugin de serialización activo.

- [ ] **T-102** Crear `RadioStation.kt` en `domain/model/`

  ```kotlin
  data class RadioStation(
      val id: String,              // stationuuid de RadioBrowser
      val name: String,
      val streamUrl: String,       // url_resolved — URL directa sin redirects
      val faviconUrl: String?,
      val tags: List<String>,      // split de la cadena "jazz,blues"
      val country: String,
      val countryCode: String,
      val language: String?,
      val codec: String,           // "MP3", "AAC", etc.
      val bitrate: Int,            // kbps
      val isFavorite: Boolean = false
  )
  ```
  - DoD: clase en `domain/` sin imports de Android.

- [ ] **T-103** Crear `RadioRepository.kt` en `domain/repository/`

  ```kotlin
  interface RadioRepository {
      suspend fun searchStations(query: String, limit: Int = 30): Result<List<RadioStation>>
      suspend fun getStationsByTag(tag: String, limit: Int = 30): Result<List<RadioStation>>
      suspend fun getPopularTags(limit: Int = 50): Result<List<String>>
      fun getFavoriteStations(): Flow<List<RadioStation>>
      suspend fun toggleFavorite(station: RadioStation)
  }
  ```
  - DoD: interfaz en `domain/`, sin imports de Android.

- [ ] **T-104** Crear `RadioBrowserApiClient.kt` en `data/radio/`
  - Constructor recibe `OkHttpClient` (inyectado por Hilt desde `NetworkModule`).
  - `suspend fun searchStations(query: String, limit: Int): List<RadioStationDto>` — GET con `name=query&limit=&order=clickcount&hidebroken=true`.
  - `suspend fun getByTag(tag: String, limit: Int): List<RadioStationDto>` — GET `/json/stations/bytag/{tag}`.
  - `suspend fun getPopularTags(limit: Int): List<RadioTagDto>` — GET `/json/tags`.
  - Parseo: `Json.decodeFromString<List<RadioStationDto>>(responseBody)`.
  - Error: `IOException` de red → propagar; HTTP !2xx → `throw HttpException(code, body)`.
  - DoD: llama a RadioBrowser en test manual y retorna emisoras reales.

- [ ] **T-105** Crear `RadioStationMapper.kt` en `data/radio/`

  ```kotlin
  fun RadioStationDto.toDomain(isFavorite: Boolean = false) = RadioStation(
      id = stationUuid,
      name = name.trim(),
      streamUrl = urlResolved,
      faviconUrl = favicon.takeIf { it.isNotBlank() },
      tags = tags.split(",").map { it.trim() }.filter { it.isNotBlank() },
      country = country,
      countryCode = countryCode,
      language = language.takeIf { it.isNotBlank() },
      codec = codec.uppercase(),
      bitrate = bitrate,
      isFavorite = isFavorite
  )
  ```
  - DoD: función de mapeo unitariamente testeable.

- [ ] **T-106** Crear `RadioRepositoryImpl.kt` en `data/repository/`
  - Implementa `RadioRepository`.
  - `searchStations` / `getStationsByTag` / `getPopularTags` → llaman a `RadioBrowserApiClient`, mapean DTO → domain, envuelven en `Result.Success` / `Result.Error`.
  - `getFavoriteStations()` → `radioStationDao.getAllFavorites().map { list -> list.map { it.toDomain() } }`.
  - `toggleFavorite()` → si existe en Room: `radioStationDao.delete(station.id)`, si no: `radioStationDao.insert(station.toEntity())`.
  - DoD: compilación OK + test unitario (ver T-125).

- [ ] **T-107** Crear `RadioModule.kt` en `core/di/`

  ```kotlin
  @Module @InstallIn(SingletonComponent::class)
  abstract class RadioModule {
      @Binds @Singleton
      abstract fun bindRadioRepository(impl: RadioRepositoryImpl): RadioRepository

      companion object {
          @Provides @Singleton
          fun provideRadioBrowserApiClient(okHttpClient: OkHttpClient): RadioBrowserApiClient =
              RadioBrowserApiClient(okHttpClient)
      }
  }
  ```
  - DoD: Hilt resuelve `RadioRepository` sin error de DI.

---

## Bloque K — Room v1→v2 (tabla radio_stations)

- [ ] **T-110** Crear `RadioStationEntity.kt` en `data/local/entity/`

  ```kotlin
  @Entity(tableName = "radio_stations")
  data class RadioStationEntity(
      @PrimaryKey val id: String,          // = stationuuid de RadioBrowser
      val name: String,
      val streamUrl: String,
      val faviconUrl: String?,
      val tags: String,                    // CSV: "jazz,blues" — Converters no necesario
      val country: String,
      val countryCode: String,
      val language: String?,
      val codec: String,
      val bitrate: Int,
      val addedAt: Long = System.currentTimeMillis()
  )
  ```
  - Extensión `RadioStationEntity.toDomain()` → `RadioStation(isFavorite = true)`.
  - Extensión `RadioStation.toEntity()` → `RadioStationEntity(...)`.
  - DoD: entidad compila con `@Entity`.

- [ ] **T-111** Crear `RadioStationDao.kt` en `data/local/dao/`

  ```kotlin
  @Dao
  interface RadioStationDao {
      @Insert(onConflict = OnConflictStrategy.REPLACE)
      suspend fun insert(station: RadioStationEntity)

      @Query("DELETE FROM radio_stations WHERE id = :id")
      suspend fun delete(id: String)

      @Query("SELECT * FROM radio_stations ORDER BY addedAt DESC")
      fun getAllFavorites(): Flow<List<RadioStationEntity>>

      @Query("SELECT EXISTS(SELECT 1 FROM radio_stations WHERE id = :id)")
      suspend fun isFavorite(id: String): Boolean
  }
  ```
  - DoD: DAO compila con KSP sin errores de Room.

- [ ] **T-112** Crear `Migration_1_2.kt` en `data/local/database/`

  ```kotlin
  val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("""
              CREATE TABLE IF NOT EXISTS radio_stations (
                  id TEXT NOT NULL PRIMARY KEY,
                  name TEXT NOT NULL,
                  streamUrl TEXT NOT NULL,
                  faviconUrl TEXT,
                  tags TEXT NOT NULL,
                  country TEXT NOT NULL,
                  countryCode TEXT NOT NULL,
                  language TEXT,
                  codec TEXT NOT NULL,
                  bitrate INTEGER NOT NULL,
                  addedAt INTEGER NOT NULL
              )
          """.trimIndent())
      }
  }
  ```
  - ⚠️ NO usar `fallbackToDestructiveMigration()` — la migración es no-destructiva.
  - DoD: migración corre sin `IllegalStateException` al actualizar la app.

- [ ] **T-113** Actualizar `AppDatabase.kt` a versión 2
  - Agregar `RadioStationEntity::class` al array `entities`.
  - Cambiar `version = 1` → `version = 2`.
  - Agregar `addMigrations(MIGRATION_1_2)` en el builder.
  - Agregar `abstract fun radioStationDao(): RadioStationDao`.
  - DoD: `./gradlew build` pasa; Room no lanza error de schema mismatch.

- [ ] **T-114** Actualizar `DatabaseModule.kt`
  - Agregar `@Provides fun provideRadioStationDao(db: AppDatabase): RadioStationDao = db.radioStationDao()`.
  - DoD: Hilt inyecta `RadioStationDao` sin errores.

---

## Bloque L — Domain UseCases

- [ ] **T-115** Crear `SearchRadioStationsUseCase.kt` en `domain/usecase/radio/`

  ```kotlin
  class SearchRadioStationsUseCase @Inject constructor(
      private val repository: RadioRepository
  ) {
      suspend operator fun invoke(query: String): Result<List<RadioStation>> {
          if (query.isBlank()) return Result.Success(emptyList())
          return repository.searchStations(query.trim())
      }
  }
  ```
  - DoD: UseCase retorna lista vacía para query en blanco (sin llamada de red).

- [ ] **T-116** Crear `GetRadioByGenreUseCase.kt` en `domain/usecase/radio/`
  - `suspend operator fun invoke(genre: String): Result<List<RadioStation>>` → `repository.getStationsByTag(genre)`.
  - DoD: compila, test unitario con fake repository.

- [ ] **T-117** Crear `GetFavoriteRadiosUseCase.kt` en `domain/usecase/radio/`
  - `operator fun invoke(): Flow<List<RadioStation>>` → `repository.getFavoriteStations()`.
  - DoD: Flow emite lista actualizada en tiempo real tras toggle.

- [ ] **T-118** Crear `ToggleRadioFavoriteUseCase.kt` en `domain/usecase/radio/`
  - `suspend operator fun invoke(station: RadioStation)` → `repository.toggleFavorite(station)`.
  - DoD: llamar dos veces con la misma emisora → primero guarda, luego borra (idempotencia).

- [ ] **T-119** Crear `PlayRadioUseCase.kt` en `domain/usecase/radio/`

  ```kotlin
  class PlayRadioUseCase @Inject constructor(
      private val playerController: PlayerController
  ) {
      operator fun invoke(station: RadioStation) {
          val mediaItem = MediaItem.Builder()
              .setMediaId("radio:${station.id}")
              .setUri(station.streamUrl)
              .setMediaMetadata(
                  MediaMetadata.Builder()
                      .setTitle(station.name)
                      .setSubtitle("${station.codec} · ${station.bitrate} kbps")
                      .setArtworkUri(station.faviconUrl?.let { Uri.parse(it) })
                      .build()
              )
              .build()
          playerController.play(mediaItem)
      }
  }
  ```
  - ⚠️ Radio es stream infinito — `durationMs` será `Long.MIN_VALUE` en `PlayerState`. La UI debe manejar duración desconocida (ocultar SeekBar o deshabilitar).
  - DoD: stream reproduce en background, notificación muestra nombre de la emisora.

---

## Bloque M — UI

- [ ] **T-120** Crear `RadioStationCard.kt` en `ui/components/`

  ```
  [Logo/Favicon 48dp]  Nombre emisora          [♡ favorito]
                       País · CODEC · kbps
  ```
  - Favicon: `AsyncImage` de Coil (agregar dependencia Coil si no está, o placeholder de ícono).
  - Placeholder: ícono `Icons.Default.Radio` de Material Icons Extended (ya está en el proyecto).
  - Bitrate: ocultar si `bitrate == 0`.
  - DoD: Preview funciona con datos mock.

  > **Nota:** Si Coil no está en el proyecto aún, agregar a `libs.versions.toml`:
  > ```toml
  > coil = "2.7.0"
  > coil-compose = { group = "io.coil-kt", name = "coil-compose", version.ref = "coil" }
  > ```

- [ ] **T-121** Crear `RadioScreen.kt` en `ui/feature/radio/`
  - 3 tabs: **Buscar** · **Género** · **Favoritos**.
  - **Tab Buscar:** `SearchBar` de Material 3 con debounce 500ms → llama `RadioViewModel.search()`. `LazyColumn` con `RadioStationCard`. Estado vacío: "Busca una emisora por nombre". Estado error: mensaje + botón Reintentar.
  - **Tab Género:** `FlowRow` con chips de géneros populares (cargados al entrar a la tab). Al seleccionar un chip: `LazyColumn` con resultados.
  - **Tab Favoritos:** `LazyColumn` con `RadioStationCard`. Estado vacío: "Toca ♡ para guardar emisoras". Sin conexión: esta tab funciona offline.
  - Tap en card: `RadioViewModel.play(station)`.
  - Long-press en card: `RadioViewModel.toggleFavorite(station)` con feedback `Snackbar`.
  - DoD: las 3 tabs navegan sin crash. Stream inicia al tocar una emisora.

- [ ] **T-122** Crear `RadioViewModel.kt` en `ui/feature/radio/`

  ```kotlin
  data class RadioUiState(
      val isLoading: Boolean = false,
      val searchResults: List<RadioStation> = emptyList(),
      val genreResults: List<RadioStation> = emptyList(),
      val popularGenres: List<String> = emptyList(),
      val selectedGenre: String? = null,
      val error: String? = null
  )

  @HiltViewModel
  class RadioViewModel @Inject constructor(
      private val searchUseCase: SearchRadioStationsUseCase,
      private val byGenreUseCase: GetRadioByGenreUseCase,
      private val favoritesUseCase: GetFavoriteRadiosUseCase,
      private val toggleFavoriteUseCase: ToggleRadioFavoriteUseCase,
      private val playUseCase: PlayRadioUseCase
  ) : ViewModel() {
      private val _uiState = MutableStateFlow(RadioUiState())
      val uiState: StateFlow<RadioUiState> = _uiState.asStateFlow()

      val favorites: StateFlow<List<RadioStation>> = favoritesUseCase()
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

      fun search(query: String) { /* lanzar en viewModelScope */ }
      fun loadByGenre(genre: String) { /* lanzar en viewModelScope */ }
      fun toggleFavorite(station: RadioStation) { /* lanzar en viewModelScope */ }
      fun play(station: RadioStation) { playUseCase(station) }
  }
  ```
  - DoD: ViewModel resuelto por Hilt, `uiState` actualiza la UI reactivamente.

- [ ] **T-123** Integrar `RadioScreen` en navegación

  **AppNavGraph.kt:**
  - Agregar `RadioRoute` a `Routes.kt` (`data object RadioRoute`).
  - Agregar `NavDisplay` entry para `RadioRoute → RadioScreen`.

  **LibraryScreen.kt:**
  - Agregar tab "Radio" junto a Local / Drive / Playlists.
  - El tab Radio es visible siempre (no depende de permisos de audio ni de Drive sign-in).
  - `AppStartState` no necesita cambio: Radio es una fuente independiente.
  - DoD: tab Radio aparece en LibraryScreen y navega a RadioScreen sin crash.

- [ ] **T-124** Android Auto: nodo "Radio" en browse tree
  - En `MediaFlowPlaybackService.onGetChildren()`, para `parentId == "root"`: agregar nodo "Radio" junto a "recent", "playlists", "library".
  - ⚠️ Máximo 4 nodos en root (constraint Auto UX) — se satura exactamente con: recent · library · playlists · radio.
  - Para `parentId == "radio"`: llamar `radioRepository.getFavoriteStations()` (solo favoritos en Auto — búsqueda de texto no está permitida en Auto mientras se conduce).
  - Nodo "radio" en root: `MediaItem` con `MediaMetadata.Builder().setTitle("Radio").setIsBrowsable(true).setIsPlayable(false)`.
  - DoD: DHU emulador muestra nodo "Radio" → abre lista de favoritos → tap en emisora reproduce el stream.

---

## Bloque N — Tests y verificación DoD

- [ ] **T-125** Test: `RadioRepositoryImpl` con `MockWebServer`

  Archivo: `RadioRepositoryImplTest.kt` (androidTest o test con Robolectric)
  ```kotlin
  // Fixture: respuesta JSON válida de RadioBrowser con 2 emisoras
  // Casos:
  // 1. searchStations("jazz") → lista de 2 RadioStation con campos correctos
  // 2. tags correctamente parseados: "jazz,blues" → listOf("jazz", "blues")
  // 3. favicon vacío → faviconUrl = null
  // 4. error de red (MockWebServer.shutdown()) → Result.Error
  ```
  - DoD: 4 casos verdes.

- [ ] **T-126** Test: `RadioViewModel` con estados

  Archivo: `RadioViewModelTest.kt` (unit test)
  ```kotlin
  // Usar fake RadioRepository (no mock — implementación fake en test)
  // Casos:
  // 1. search("jazz") → uiState.isLoading = true → searchResults llenos → isLoading = false
  // 2. search("") → searchResults permanece vacío, sin llamada de red
  // 3. search con error de red → uiState.error != null
  // 4. toggleFavorite → favorites Flow emite lista actualizada
  ```
  - DoD: 4 casos verdes. Usar `Turbine` para testear StateFlow/Flow.

- [ ] **T-127** Verificación DoD completa

  - [ ] Búsqueda "jazz" retorna emisoras en < 2s (conexión normal).
  - [ ] Stream reproduce en background — al presionar Home, música continúa.
  - [ ] Notificación muestra nombre de la emisora y controles play/pause.
  - [ ] `MiniPlayer` muestra nombre de emisora (sin duración — stream infinito).
  - [ ] `PlayerScreen`: SeekBar oculta o deshabilitada cuando `durationMs == Long.MIN_VALUE`.
  - [ ] Favorito ♡ guardado → persiste tras kill + reabrir app (Room v2).
  - [ ] Sin conexión: Tab Favoritos funciona; Tabs Buscar/Género muestran error claro.
  - [ ] Room migration 1→2: instalar sobre versión 1 existente no pierde datos de media_items.
  - [ ] DHU Android Auto: nodo "Radio" visible en root, favoritos reproducen stream.
  - [ ] `./gradlew test` verde en `RadioRepositoryImplTest` y `RadioViewModelTest`.

---

## Notas técnicas para Claude Code

### 1. Coil para favicons (si no está en el proyecto)
```kotlin
// En build.gradle.kts
implementation(libs.coil.compose)
```
Usar solo para favicons de radio. La app no necesita Coil para Media3 artwork (Media3 lo maneja solo).

### 2. Stream infinito — manejo en PlayerScreen
```kotlin
// PlayerViewModel / PlayerScreen
val isLiveStream = playerState.durationMs == Long.MIN_VALUE || playerState.durationMs <= 0

// En PlayerScreen:
if (!isLiveStream) {
    Slider(value = progress, ...)
} else {
    Text("EN VIVO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
}
```

### 3. OkHttp compartido con Drive
El `OkHttpClient` de `NetworkModule` se usa para Drive con `OAuthAuthenticator`. Para RadioBrowser se debe crear una instancia separada **sin** el `Authenticator` (Radio no usa OAuth). En `RadioModule`:
```kotlin
@Provides @Singleton @RadioApi
fun provideRadioOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .addInterceptor(HttpLoggingInterceptor().apply { level = Level.BASIC })
    .build()
```
Usar qualifier `@RadioApi` para distinguirlo del cliente Drive.

### 4. `url_resolved` vs `url`
Usar **siempre** `url_resolved`. El campo `url` puede ser una redirección (PLS/M3U playlist). `url_resolved` es la URL de stream real que ExoPlayer puede consumir directamente.

### 5. Nulos en RadioBrowser
Algunos campos de RadioBrowser llegan como string vacío `""` en lugar de `null` en JSON. El mapper debe manejar esto:
```kotlin
faviconUrl = favicon.takeIf { it.isNotBlank() }
```

### 6. Migration testing
```kotlin
// En androidTest: verificar que migration 1→2 no rompe datos existentes
@Test
fun migration1to2_preservesExistingData() {
    // Crear DB en versión 1, insertar MediaEntity
    // Ejecutar migration
    // Verificar que MediaEntity sigue existiendo
    // Verificar que tabla radio_stations existe y está vacía
}
```

---

## Paquetes nuevos creados en esta fase

```
data/
  radio/                         # NUEVO
    RadioBrowserApiClient.kt
    RadioBrowserDto.kt
    RadioStationMapper.kt
  local/
    entity/
      RadioStationEntity.kt      # NUEVO
    dao/
      RadioStationDao.kt         # NUEVO
    database/
      Migration_1_2.kt           # NUEVO

domain/
  model/
    RadioStation.kt              # NUEVO
  repository/
    RadioRepository.kt           # NUEVO
  usecase/
    radio/                       # NUEVO
      SearchRadioStationsUseCase.kt
      GetRadioByGenreUseCase.kt
      GetFavoriteRadiosUseCase.kt
      ToggleRadioFavoriteUseCase.kt
      PlayRadioUseCase.kt

ui/
  feature/
    radio/                       # NUEVO
      RadioScreen.kt
      RadioViewModel.kt
  components/
    RadioStationCard.kt          # NUEVO
```
