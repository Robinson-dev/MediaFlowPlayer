# MediaFlowPlayer

Reproductor Android de medios locales y radio online, con arquitectura por capas, cache de video y servicio de reproduccion basado en Media3.

## Caracteristicas

- Escaneo de biblioteca local.
- Reproduccion de audio/video con Media3 ExoPlayer.
- Servicio de reproduccion con MediaLibraryService.
- Pantalla de reproductor, biblioteca, radio, bienvenida y configuracion.
- Radios chilenas preconfiguradas e integracion con API de radio.
- Cache de video con WorkManager.
- Room para biblioteca, cache, playlists y favoritos.
- DataStore para preferencias.
- Pruebas de DAOs, repositorios, workers, casos de uso y ViewModels.

## Stack

- Kotlin
- Jetpack Compose y Material 3
- Hilt
- Room
- Media3
- WorkManager
- DataStore
- Ktor/OkHttp
- Navigation 3

## Ejecutar

1. Abrir en Android Studio.
2. Copiar o ajustar valores locales desde `local.properties.template` si aplica.
3. Compilar:

```powershell
.\gradlew :app:assembleDebug
```

4. Ejecutar pruebas:

```powershell
.\gradlew test
```

## Estado

Proyecto avanzado en desarrollo, con reproduccion multimedia, persistencia local, cache y pruebas automatizadas.
