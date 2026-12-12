# FILES-es.md

## Propósito

Este documento describe la estructura del repositorio y la responsabilidad de cada archivo propio del proyecto en el archivo inspeccionado. Todas las rutas son relativas a la raíz del repositorio (`./`). Las descripciones se basan en los archivos y la organización de directorios presentes en esta captura.

## Alcance

- Solo se documentan archivos propios del proyecto, incluyendo código fuente, recursos de Android, configuración de compilación, bibliotecas nativas y documentación.
- Se excluyen `.git/`, `third-party/` y `third_party/`, incluyendo su contenido.
- Las bibliotecas nativas empaquetadas bajo `app/src/main/jniLibs/` se incluyen porque están almacenadas en el módulo de la aplicación.
- No se enumeran salidas de compilación generadas ni archivos que no estén presentes en el archivo suministrado.

## Estructura de alto nivel

| Ubicación | Responsabilidad |
|---|---|
| `.github/workflows/` | Flujos de trabajo de GitHub Actions para compilaciones de Android y nativas. |
| `app/` | Módulo de la aplicación Android, código fuente Kotlin, puente JNI, bibliotecas nativas de tiempo de ejecución y recursos. |
| `branding/` | Arte vectorial de origen y exportaciones raster del isotipo y el wordmark de Mosich. |
| `app/src/main/kotlin/.../core/` | Infraestructura compartida de la aplicación: repositorios de datos, base de datos, preferencias, sistema de diseño, locale, modelos, permisos, contratos de procesamiento de audio y utilidades. |
| `app/src/main/kotlin/.../feature/` | Funcionalidades de la aplicación: shell principal, onboarding, reproducción, búsqueda y pestañas de biblioteca. |
| `app/src/main/jni/` | Puente JNI en C/C++ entre Kotlin y el motor libmpv embebido. |
| `third-party/` | Fuentes upstream vendored (mpv, helpers de mpv-android y Rubber Band Library) y scripts de compilación Android; excluidos de este inventario de archivos propios del proyecto. Carpetas de primer nivel únicamente: `mpv-0.42.0/`, `mpv-android/`, `rubberband-4.0.0/`. |
| `app/src/main/jniLibs/` | Bibliotecas nativas compartidas precompiladas empaquetadas para los ABI de Android soportados (`arm64-v8a`, `armeabi-v7a`). |
| `app/src/main/res/` | Recursos de Android: drawables, fuentes, launcher, cadenas y temas. |
| `gradle/` | Archivos del Gradle Wrapper y catálogo centralizado de versiones de dependencias. |
| `docs/architecture/` | Inventario de la estructura del repositorio (este documento y su traducción al inglés). |

## Estado del motor de reproducción

El backend de reproducción activo de Mosich es **libmpv**, integrado a través del puente JNI del proyecto. El backend anterior basado en BASS Audio Library ha sido migrado fuera de la ruta de reproducción activa.

La integración actual se organiza así:

- `app/src/main/kotlin/is/xyz/mpv/MPVLib.kt` expone la API JNI orientada a Kotlin y las interfaces de observadores de eventos y logs.
- `app/src/main/jni/` implementa la gestión del ciclo de vida nativo de mpv, comandos, acceso/observación de propiedades, despacho de eventos y registro.
- `app/src/main/kotlin/com/mosich/player/feature/playback/engine/MpvPlayerAdapter.kt` adapta libmpv al contrato `Player` de Media3.
- `app/src/main/kotlin/com/mosich/player/feature/playback/service/PlaybackService.kt` posee el servicio/sesión de media-library de Media3 y coordina las responsabilidades del servicio de reproducción de Android.

El mantenedor reporta que la migración completa del backend fue validada con pruebas de ejecución en un dispositivo Android físico. Esta es una declaración de estado del proyecto suministrada por el mantenedor; el ZIP en sí es una captura estática de código fuente y no contiene esos resultados de prueba en tiempo de ejecución.

**La finalización de la migración no implica cobertura completa de las capacidades de libmpv.** La aplicación integra actualmente la funcionalidad expuesta por su propio adaptador Kotlin/JNI y el flujo de reproducción; no pretende exponer o implementar todas las capacidades disponibles en libmpv.

El tempo, el pitch independiente y el procesamiento estilo vinilo se implementan en la capa de motor/preferencias:

- `MpvPlayerAdapter` mapea el tempo a la propiedad `speed` de mpv, el pitch independiente a la propiedad `pitch` (o a comandos de filtro Rubber Band cuando se selecciona ese motor) y el modo vinilo a la desactivación de `audio-pitch-correction`.
- `AppPreferences` persiste tempo, pitch en semitonos, modo vinilo y el `AudioProcessingEngine` seleccionado.
- `PlaybackService` reenvía esos valores persistidos al motor.
- Existe una primera UI de procesamiento de audio (`AudioProcessingSheet`, `AudioProcessingViewModel`) bajo `core/playback/`.

El flujo de trabajo de compilación nativa también construye la **Rubber Band Library 4.0.0** vendored antes de mpv. mpv 0.42.0 detecta Rubber Band mediante pkg-config y compila su wrapper `af_rubberband.c` cuando la dependencia está disponible. Rubber Band se construye a partir del código fuente comprometido en `third-party/rubberband-4.0.0/`, no se descarga en tiempo de compilación. El prefijo nativo actual usa dependencias estáticas, por lo que no se espera una entrada separada `librubberband.so` en `app/src/main/jniLibs/`.

Dos motores de procesamiento son seleccionables vía `AudioProcessingEngine`:

- `SCALETEMPO2` (predeterminado) — filtro WSOLA scaletempo2 integrado de mpv (menor costo de CPU).
- `RUBBERBAND_R3` — Rubber Band Library R3 (`engine=finer`) a través del filtro de audio rubberband de mpv (mayor calidad, mayor costo). La disponibilidad se sondea en tiempo de ejecución; el adaptador hace fallback a scaletempo2 cuando no está disponible.

No está implementado un ecualizador a nivel de aplicación.

## Política de indexación de la biblioteca

`AudioRepository` indexa todo archivo que MediaStore clasifica como música, sin lista blanca de contenedores/códecs. El único filtro de contenido es una duración mínima de 5 segundos, leída de la columna `DURATION` de MediaStore. La lista blanca anterior `SupportedAudioFormats` y la dependencia TwedMediaInfo fueron eliminadas.

## Inventario de archivos

### `.github/workflows/`

- **`.github/workflows/build-native.yml`** — Compila las bibliotecas nativas de tiempo de ejecución de mpv/FFmpeg, la dependencia vendored Rubber Band Library y el puente JNI `libplayer` para los ABI de Android configurados, usando fuentes vendored y scripts de compilación Android.
- **`.github/workflows/build.yml`** — Ejecuta el flujo de trabajo de compilación de la aplicación Android y publica sus artefactos de CI configurados.

### `branding/isotype/`

- **`branding/isotype/mosich-isotype-black.svg`** — Fuente vectorial editable del isotipo independiente de Mosich (variante oscura/negra).
- **`branding/isotype/mosich-isotype-black-p.png`** — Exportación raster del isotipo oscuro/negro de Mosich.
- **`branding/isotype/mosich-isotype-light.svg`** — Fuente vectorial editable del isotipo independiente de Mosich (variante clara).
- **`branding/isotype/mosich-isotype-light-p.png`** — Exportación raster del isotipo claro de Mosich.

### `branding/wordmark/`

- **`branding/wordmark/mosich-wordmark-dark.svg`** — Fuente vectorial editable del wordmark horizontal de Mosich (variante oscura).
- **`branding/wordmark/mosich-wordmark-light.svg`** — Fuente vectorial editable del wordmark horizontal de Mosich (variante clara).

### Raíz del repositorio

- **`.gitignore`** — Lista archivos y directorios que Git debe dejar sin seguimiento.
- **`LICENSE`** — Contiene los términos de licencia del proyecto (GPL-3.0).
- **`README.md`** — Presenta Mosich, explica su propósito, características, configuración, requisitos de compilación y uso del proyecto.
- **`build.gradle.kts`** — Script de compilación Gradle raíz del proyecto.
- **`gradle.properties`** — Propiedades de Gradle para el entorno de compilación.
- **`gradlew`** — Script lanzador del Gradle Wrapper para sistemas tipo Unix.
- **`gradlew.bat`** — Script lanzador del Gradle Wrapper para Windows.
- **`settings.gradle.kts`** — Script de configuración de Gradle que incluye el módulo de la aplicación y configura el catálogo de dependencias.

### `app/`

- **`app/build.gradle.kts`** — Script de compilación Gradle del módulo de aplicación (dependencias, empaquetado nativo, Compose, Room, Media3, Hilt, etc.).
- **`app/proguard-rules.pro`** — Contiene reglas R8/ProGuard aplicadas durante compilaciones Android optimizadas.

### `app/src/main/`

- **`app/src/main/AndroidManifest.xml`** — Declara la aplicación Android, componentes, permisos, configuración del launcher y el servicio de reproducción de medios.

### `app/src/main/jni/`

- **`app/src/main/jni/Android.mk`** — Define la configuración de compilación del módulo NDK de Android para las fuentes JNI/nativas.
- **`app/src/main/jni/Application.mk`** — Configura ajustes de compilación a nivel de aplicación del NDK como ABI objetivo y opciones de la toolchain nativa.
- **`app/src/main/jni/event.cpp`** — Ejecuta el bucle de eventos nativo de mpv y reenvía cambios de propiedades, eventos de mpv y mensajes de log a los callbacks de `MPVLib` orientados a Kotlin.
- **`app/src/main/jni/event.h`** — Declara interfaces y tipos usados por la implementación de manejo de eventos nativos de mpv.
- **`app/src/main/jni/globals.h`** — Declara estado nativo compartido y referencias globales usadas por el puente JNI.
- **`app/src/main/jni/jni_utils.cpp`** — Implementa rutinas auxiliares JNI usadas para convertir valores e interactuar con el runtime de Java/Kotlin.
- **`app/src/main/jni/jni_utils.h`** — Declara rutinas auxiliares JNI compartidas por los archivos fuente del puente nativo.
- **`app/src/main/jni/log.cpp`** — Implementa ayudantes de logging nativo y reenvía diagnósticos nativos al logging de Android.
- **`app/src/main/jni/log.h`** — Declara ayudantes de logging nativo usados por la implementación JNI.
- **`app/src/main/jni/main.cpp`** — Implementa los puntos de entrada JNI principales para crear, inicializar, controlar y destruir la instancia embebida de mpv; también prepara el entorno JNI de Android/FFmpeg.
- **`app/src/main/jni/property.cpp`** — Implementa accesores JNI para propiedades tipadas de mpv, opciones de cadena, observación de propiedades y recuperación de propiedades con valor de nodo.

### `app/src/main/jniLibs/arm64-v8a/`

- **`app/src/main/jniLibs/arm64-v8a/libavcodec.so`** — Biblioteca nativa compartida empaquetada `libavcodec.so` para el ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libavdevice.so`** — Biblioteca nativa compartida empaquetada `libavdevice.so` para el ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libavfilter.so`** — Biblioteca nativa compartida empaquetada `libavfilter.so` para el ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libavformat.so`** — Biblioteca nativa compartida empaquetada `libavformat.so` para el ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libavutil.so`** — Biblioteca nativa compartida empaquetada `libavutil.so` para el ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libc++_shared.so`** — Biblioteca nativa compartida empaquetada `libc++_shared.so` para el ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libmpv.so`** — Biblioteca nativa compartida empaquetada `libmpv.so` para el ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libplayer.so`** — Biblioteca nativa compartida empaquetada `libplayer.so` (puente JNI del proyecto) para el ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libswresample.so`** — Biblioteca nativa compartida empaquetada `libswresample.so` para el ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libswscale.so`** — Biblioteca nativa compartida empaquetada `libswscale.so` para el ABI `arm64-v8a`.

### `app/src/main/jniLibs/armeabi-v7a/`

- **`app/src/main/jniLibs/armeabi-v7a/libavcodec.so`** — Biblioteca nativa compartida empaquetada `libavcodec.so` para el ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libavdevice.so`** — Biblioteca nativa compartida empaquetada `libavdevice.so` para el ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libavfilter.so`** — Biblioteca nativa compartida empaquetada `libavfilter.so` para el ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libavformat.so`** — Biblioteca nativa compartida empaquetada `libavformat.so` para el ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libavutil.so`** — Biblioteca nativa compartida empaquetada `libavutil.so` para el ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libc++_shared.so`** — Biblioteca nativa compartida empaquetada `libc++_shared.so` para el ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libmpv.so`** — Biblioteca nativa compartida empaquetada `libmpv.so` para el ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libplayer.so`** — Biblioteca nativa compartida empaquetada `libplayer.so` (puente JNI del proyecto) para el ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libswresample.so`** — Biblioteca nativa compartida empaquetada `libswresample.so` para el ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libswscale.so`** — Biblioteca nativa compartida empaquetada `libswscale.so` para el ABI `armeabi-v7a`.

### `app/src/main/kotlin/com/mosich/player/`

- **`app/src/main/kotlin/com/mosich/player/MosichApp.kt`** — Clase Application: punto de entrada de Hilt, arranque de locale e inicialización de alcance de aplicación.

### `app/src/main/kotlin/com/mosich/player/core/data/remote/`

- **`app/src/main/kotlin/com/mosich/player/core/data/remote/DeezerClient.kt`** — Cliente HTTP ligero para consultas a la API pública de Deezer usado en la resolución de imágenes de artistas.

### `app/src/main/kotlin/com/mosich/player/core/data/repository/`

- **`app/src/main/kotlin/com/mosich/player/core/data/repository/ArtistImageRepository.kt`** — Resuelve y almacena en caché imágenes de artistas (carátulas locales y fallback remoto de Deezer).
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/AudioRepository.kt`** — Indexa la biblioteca de música del dispositivo desde MediaStore, observa cambios de contenido y expone Flows reactivos de canciones; aplica el filtro de duración mínima de 5 segundos.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/CoverRepository.kt`** — Carga y almacena en caché artwork embebido/de álbum para pistas y álbumes.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/PlaybackHistoryRepository.kt`** — Registra eventos de reproducción y expone estadísticas agregadas, artistas/pistas top y canciones recientes como Flows reactivos. Trata las estadísticas de reproducción como datos de usuario preservados entre versiones.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/PlaylistRepository.kt`** — Gestiona playlists de usuario (CRUD, membresía, orden) a través de `PlaylistDao`/`SongDao` y expone un Flow reactivo de modelos de dominio `Playlist`. Trata las playlists como datos de usuario.

### `app/src/main/kotlin/com/mosich/player/core/database/`

- **`app/src/main/kotlin/com/mosich/player/core/database/AppDatabase.kt`** — Definición de la base de datos Room (versión 1 baseline). Documenta la política de esquema en dos etapas: los cambios de esquema previos al lanzamiento se pliegan en la versión 1; los cambios posteriores al lanzamiento deben enviar Migrations reales para preservar los datos de usuario.

### `app/src/main/kotlin/com/mosich/player/core/database/dao/`

- **`app/src/main/kotlin/com/mosich/player/core/database/dao/ArtistDao.kt`** — Objeto de acceso a datos para entidades de artistas.
- **`app/src/main/kotlin/com/mosich/player/core/database/dao/PlayStatsDao.kt`** — Objeto de acceso a datos para estadísticas de reproducción y consultas agregadas.
- **`app/src/main/kotlin/com/mosich/player/core/database/dao/PlaylistDao.kt`** — Objeto de acceso a datos para playlists y membresía playlist–canción.
- **`app/src/main/kotlin/com/mosich/player/core/database/dao/SongDao.kt`** — Objeto de acceso a datos para entidades de canciones.

### `app/src/main/kotlin/com/mosich/player/core/database/entity/`

- **`app/src/main/kotlin/com/mosich/player/core/database/entity/ArtistEntity.kt`** — Entidad Room para artistas.
- **`app/src/main/kotlin/com/mosich/player/core/database/entity/PlayStatsEntity.kt`** — Entidad Room para estadísticas de reproducción por pista.
- **`app/src/main/kotlin/com/mosich/player/core/database/entity/PlaylistEntity.kt`** — Entidad Room para playlists de usuario.
- **`app/src/main/kotlin/com/mosich/player/core/database/entity/PlaylistSongEntity.kt`** — Entidad Room para membresía y orden playlist–canción.
- **`app/src/main/kotlin/com/mosich/player/core/database/entity/SongEntity.kt`** — Entidad Room para canciones indexadas (metadatos de MediaStore y etiquetas locales).

### `app/src/main/kotlin/com/mosich/player/core/datastore/`

- **`app/src/main/kotlin/com/mosich/player/core/datastore/AppPreferences.kt`** — Preferencias respaldadas por DataStore (locale, tempo, pitch, modo vinilo, motor de procesamiento de audio, criterio de orden de pistas, finalización de onboarding, etc.).

### `app/src/main/kotlin/com/mosich/player/core/designsystem/`

- **`app/src/main/kotlin/com/mosich/player/core/designsystem/EdgeToEdge.kt`** — Ayudantes de configuración de ventana edge-to-edge.

### `app/src/main/kotlin/com/mosich/player/core/designsystem/components/`

- **`app/src/main/kotlin/com/mosich/player/core/designsystem/components/PlaylistRow.kt`** — Composable compartido de fila de playlist.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/components/TrackRow.kt`** — Composable compartido de fila de pista.

### `app/src/main/kotlin/com/mosich/player/core/designsystem/theme/`

- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/AppHost.kt`** — Composable anfitrión de la aplicación que envuelve el contenido de la actividad, proporcionando dirección de layout (RTL/LTR), tipografía consciente del idioma, configuración de barras del sistema (paleta siempre oscura) y el tema de Mosich.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Color.kt`** — Tokens de color.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/MosichColors.kt`** — Paleta de colores específica de Mosich.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Theme.kt`** — Definición del tema Material 3 (esquema siempre oscuro mapeado desde MosichColors).
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Type.kt`** — Definiciones de tipografía (IBM Plex Sans / Arabic).

### `app/src/main/kotlin/com/mosich/player/core/locale/`

- **`app/src/main/kotlin/com/mosich/player/core/locale/LocaleEntryPoint.kt`** — Punto de entrada temprano de aplicación de locale usado antes de que el grafo completo de la aplicación esté disponible.
- **`app/src/main/kotlin/com/mosich/player/core/locale/LocaleManager.kt`** — Gestiona el locale activo de la aplicación y la dirección de layout.

### `app/src/main/kotlin/com/mosich/player/core/model/`

- **`app/src/main/kotlin/com/mosich/player/core/model/Album.kt`** — Modelo de dominio para un álbum.
- **`app/src/main/kotlin/com/mosich/player/core/model/Playlist.kt`** — Modelo de dominio para una playlist de usuario (incluyendo membresía ordenada).
- **`app/src/main/kotlin/com/mosich/player/core/model/Song.kt`** — Modelo de dominio para una pista de la biblioteca.
- **`app/src/main/kotlin/com/mosich/player/core/model/TrackSort.kt`** — Criterios de orden (`SortCriterion`) y dirección usados por la lista de pistas; se persisten a través de preferencias sin acoplar core a la capa de feature.

### `app/src/main/kotlin/com/mosich/player/core/permissions/`

- **`app/src/main/kotlin/com/mosich/player/core/permissions/PermissionHandler.kt`** — Ayudantes para solicitar y observar permisos de medios/almacenamiento requeridos por la indexación de la biblioteca.

### `app/src/main/kotlin/com/mosich/player/core/playback/`

- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingEngine.kt`** — Enum de motores de procesamiento de audio seleccionables (`SCALETEMPO2`, `RUBBERBAND_R3`).
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingSheet.kt`** — UI de bottom-sheet para tempo, pitch, modo vinilo y selección de motor.
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingStatus.kt`** — Estado en tiempo de ejecución del motor de procesamiento seleccionado (disponibilidad / fallback).
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingViewModel.kt`** — ViewModel que vincula preferencias y estado del motor a la UI de procesamiento de audio.

### `app/src/main/kotlin/com/mosich/player/core/util/`

- **`app/src/main/kotlin/com/mosich/player/core/util/FileDescriptorHelper.kt`** — Ayudantes para obtener descriptores de archivo / URIs de contenido adecuados para la ruta de reproducción nativa.

### `app/src/main/kotlin/com/mosich/player/di/`

- **`app/src/main/kotlin/com/mosich/player/di/DatabaseModule.kt`** — Módulo Hilt que provee la instancia de `AppDatabase` de Room (todo lo demás usa inyección por constructor).

### `app/src/main/kotlin/com/mosich/player/feature/main/`

- **`app/src/main/kotlin/com/mosich/player/feature/main/MainActivity.kt`** — Activity principal que hospeda el shell de navegación Compose después del onboarding.
- **`app/src/main/kotlin/com/mosich/player/feature/main/MainScreen.kt`** — Composable raíz del shell principal con pestañas (inicio, pistas, álbumes, artistas, playlists) más el mini-player.
- **`app/src/main/kotlin/com/mosich/player/feature/main/NavTab.kt`** — Enumeración de las pestañas principales de la navegación inferior.

### `app/src/main/kotlin/com/mosich/player/feature/main/components/`

- **`app/src/main/kotlin/com/mosich/player/feature/main/components/BottomNavigationPanel.kt`** — Composable del panel de navegación inferior.

### `app/src/main/kotlin/com/mosich/player/feature/onboarding/`

- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/LoadingScreen.kt`** — Pantalla de carga / escaneo de biblioteca mostrada durante la indexación del primer uso.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/LoadingViewModel.kt`** — ViewModel que controla la UI de progreso de carga / indexación.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/OnboardingActivity.kt`** — Activity que hospeda el flujo de bienvenida / configuración / carga antes del shell principal.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/SetupScreen.kt`** — Pantalla de configuración para permisos y preferencias iniciales.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/SetupViewModel.kt`** — ViewModel de la pantalla de configuración.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/WelcomeScreen.kt`** — Pantalla de bienvenida / branding del flujo de onboarding.

### `app/src/main/kotlin/com/mosich/player/feature/onboarding/components/`

- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/CapsuleButton.kt`** — Botón primario en forma de cápsula usado en onboarding.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/OnboardingBackdrop.kt`** — Fondo decorativo para las pantallas de onboarding.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/SetupCard.kt`** — Componente de tarjeta usado en la pantalla de configuración.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/TypewriterText.kt`** — Composable de texto animado estilo máquina de escribir.

### `app/src/main/kotlin/com/mosich/player/feature/onboarding/state/`

- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/state/OnboardingPhase.kt`** — Representación sealed / enum de las fases del onboarding.

### `app/src/main/kotlin/com/mosich/player/feature/playback/`

- **`app/src/main/kotlin/com/mosich/player/feature/playback/PlaybackController.kt`** — Controlador de reproducción de alto nivel usado por la capa de UI para emitir comandos de play/pause/seek/cola.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/SongMediaItems.kt`** — Ayudantes que mapean modelos de dominio `Song` a `MediaItem`s de Media3.

### `app/src/main/kotlin/com/mosich/player/feature/playback/engine/`

- **`app/src/main/kotlin/com/mosich/player/feature/playback/engine/MpvPlayerAdapter.kt`** — Adapta la superficie JNI de libmpv al contrato `Player` de Media3 (tempo, pitch, modo vinilo, selección de motor Rubber Band).

### `app/src/main/kotlin/com/mosich/player/feature/playback/service/`

- **`app/src/main/kotlin/com/mosich/player/feature/playback/service/PlaybackService.kt`** — Servicio / sesión de media-library de Media3 que posee el player, maneja botones de medios, notificaciones y la coordinación con `AppPreferences`.

### `app/src/main/kotlin/com/mosich/player/feature/playback/ui/`

- **`app/src/main/kotlin/com/mosich/player/feature/playback/ui/MiniPlayer.kt`** — Barra compacta de mini-player mostrada sobre la navegación inferior.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/ui/NowPlayingScreen.kt`** — UI de pantalla completa de reproducción actual.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/ui/NowPlayingTransitionController.kt`** — Coordina la transición entre el mini-player y la pantalla completa de reproducción actual.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/ui/PlayerViewModel.kt`** — ViewModel que respalda la UI de reproducción actual y del mini-player.

### `app/src/main/kotlin/com/mosich/player/feature/search/`

- **`app/src/main/kotlin/com/mosich/player/feature/search/SearchScreen.kt`** — UI de búsqueda sobre la biblioteca local.
- **`app/src/main/kotlin/com/mosich/player/feature/search/SearchViewModel.kt`** — ViewModel para la búsqueda en la biblioteca local.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/albums/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumDetailScreen.kt`** — Pantalla de detalle de álbum (artwork, lista de pistas, acciones de reproducción).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumsScreen.kt`** — Grid/lista de la pestaña de álbumes.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumsViewModel.kt`** — ViewModel de la pestaña de álbumes y del detalle de álbum.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumCard.kt`** — Composable de tarjeta de álbum para la grilla de álbumes.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumDetailTopBar.kt`** — Barra superior de la pantalla de detalle de álbum.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumDetailTrackRow.kt`** — Fila de pista usada dentro del detalle de álbum.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumHeroCard.kt`** — Tarjeta hero grande para el artwork del álbum en la pantalla de detalle.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/artists/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/ArtistsScreen.kt`** — Pestaña de artistas.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/ArtistsViewModel.kt`** — ViewModel de la pestaña de artistas.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/artists/components/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/components/ArtistCircle.kt`** — Composable de avatar / mosaico circular de artista.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/home/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/HomeScreen.kt`** — Pestaña de inicio (carrusel hero, recientes, estadísticas, reanudar, mezclar todo).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/HomeViewModel.kt`** — ViewModel de la pestaña de inicio.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeAlbumCard.kt`** — Tarjeta de álbum usada en la pestaña de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeArtistCard.kt`** — Tarjeta de artista usada en la pestaña de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeBrandHeader.kt`** — Encabezado de marca en la pestaña de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroBlurBands.kt`** — Capas decorativas de bandas de desenfoque para el hero de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroCarousel.kt`** — Composable del carrusel hero.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroPage.kt`** — Página individual del carrusel hero de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroScrollEfect.kt`** — Efecto visual impulsado por el scroll para el hero de inicio (ortografía del nombre de archivo tal como está comprometido).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroWipe.kt`** — Efecto de transición wipe para el hero de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeRecentTrackRow.kt`** — Fila de pista reciente en la pestaña de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeSectionHeader.kt`** — Encabezado de sección usado en las secciones de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeTrackCard.kt`** — Tarjeta de pista usada en la pestaña de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/PlaylistCard.kt`** — Tarjeta de playlist usada en la pestaña de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/ResumeCard.kt`** — Tarjeta de “reanudar escucha”.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/ShuffleAllButton.kt`** — Control de mezclar todo en la pestaña de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/StatsPanel.kt`** — Panel de estadísticas de escucha.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/home/model/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/model/HeroHeroItem.kt`** — Modelo de un ítem mostrado en el carrusel hero de inicio.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/PlaylistScreen.kt`** — UI de la pestaña de playlists y detalle de playlist.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/PlaylistViewModel.kt`** — ViewModel para el listado y detalle de playlists.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/TracksScreen.kt`** — Pestaña de pistas (lista de biblioteca ordenable).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/TracksViewModel.kt`** — ViewModel de la pestaña de pistas (ordenación, filtrado, acciones de reproducción).

### `app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/components/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/components/TracksHeader.kt`** — Encabezado de la lista de pistas (conteo, disparador de orden).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/components/TracksSortMenu.kt`** — Menú / popover de ordenación de la lista de pistas.

### `app/src/main/kotlin/is/xyz/mpv/`

- **`app/src/main/kotlin/is/xyz/mpv/MPVLib.kt`** — API JNI orientada a Kotlin para libmpv (comandos, propiedades, observadores de eventos y logs).

### `app/src/main/res/drawable/`

Drawables vectoriales usados en toda la UI (iconos de navegación, controles de reproducción, marcas de branding, indicadores de estado del sistema y affordances de lista). Entradas notables incluyen `ic_mosich_isotype.xml`, `ic_mosich_splash.xml`, `ic_app_logo.xml`, `ic_launcher_foreground.xml`, `ic_launcher_background.xml` y el conjunto completo de iconos de control filled/outline.

### `app/src/main/res/drawable-night/`

- **`app/src/main/res/drawable-night/ic_mosich_splash.xml`** — Drawable de isotipo de splash con calificación night.

### `app/src/main/res/font/`

Familias tipográficas IBM Plex Sans (latín) e IBM Plex Sans Arabic usadas por el sistema de diseño:

- `ibmplexsans_regular.otf`, `ibmplexsans_regular_italic.otf`
- `ibmplexsans_medium.otf`, `ibmplexsans_medium_italic.otf`
- `ibmplexsans_semibold.otf`, `ibmplexsans_semibold_italic.otf`
- `ibmplexsans_bold.otf`, `ibmplexsans_bold_italic.otf`
- `ibmplexsans_text.otf`, `ibmplexsans_text_italic.otf`
- `ibmplexsansarabic_regular.otf`, `ibmplexsansarabic_medium.otf`, `ibmplexsansarabic_semibold.otf`, `ibmplexsansarabic_bold.otf`, `ibmplexsansarabic_text.otf`

### `app/src/main/res/mipmap-anydpi-v26/`

- **`app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`** — Definición del icono adaptativo del launcher.
- **`app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`** — Definición del icono adaptativo redondo del launcher.

### `app/src/main/res/values/`

- **`app/src/main/res/values/strings.xml`** — Recursos de cadenas por defecto.
- **`app/src/main/res/values/themes.xml`** — Recursos de tema de la aplicación.

### `app/src/main/res/values-ar/`

- **`app/src/main/res/values-ar/strings.xml`** — Recursos de cadenas en árabe (RTL).

### `app/src/main/res/values-en/`

- **`app/src/main/res/values-en/strings.xml`** — Recursos de cadenas en inglés.

### `app/src/main/res/values-v29/`

- **`app/src/main/res/values-v29/themes.xml`** — Recursos de tema para API 29+.

### `docs/architecture/`

- **`docs/architecture/FILES.md`** — Este inventario en inglés de la estructura del repositorio.
- **`docs/architecture/FILES-es.md`** — Traducción al español de este inventario de la estructura del repositorio.

### `gradle/`

- **`gradle/libs.versions.toml`** — Catálogo centralizado de versiones de dependencias.
- **`gradle/wrapper/gradle-wrapper.jar`** — Binario del Gradle Wrapper.
- **`gradle/wrapper/gradle-wrapper.properties`** — Configuración del Gradle Wrapper (URL de distribución y versión).

### `third-party/` (carpetas de primer nivel únicamente)

El contenido de `third-party/` se excluye intencionalmente de este inventario. La carpeta contiene actualmente:

- `mpv-0.42.0/`
- `mpv-android/`
- `rubberband-4.0.0/`
