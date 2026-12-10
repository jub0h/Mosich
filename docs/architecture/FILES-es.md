# FILES-es.md

## Propósito

Este documento describe la estructura del repositorio y la responsabilidad de cada archivo del proyecto en el archivo inspeccionado. Todas las rutas son relativas a la raíz del repositorio (`./`). Las descripciones se basan en los archivos y la organización de directorios presentes en esta versión.

## Alcance

- Se documentan los archivos propios del proyecto, incluidos código fuente, recursos Android, configuración de compilación, bibliotecas nativas y documentación.
- Se excluyen `.git/`, `third-party/` y `third_party/`, incluidos todos sus contenidos.
- Se incluyen las bibliotecas nativas de ejecución ubicadas en `app/src/main/jniLibs/` porque están almacenadas dentro del módulo de la aplicación.
- No se enumeran salidas de compilación generadas ni archivos que no estén presentes en el archivo ZIP proporcionado.

## Organización general

| Ubicación | Responsabilidad |
|---|---|
| `.github/workflows/` | Flujos de GitHub Actions para las compilaciones Android y nativas. |
| `app/` | Módulo Android: código Kotlin, puente JNI, bibliotecas nativas y recursos. |
| `branding/` | Archivos vectoriales fuente y exportaciones rasterizadas del isotipo y el wordmark de Mosich. |
| `app/src/main/kotlin/.../core/` | Infraestructura compartida: repositorios, base de datos, preferencias, sistema de diseño, idioma, modelos, permisos, contratos de procesamiento de audio y utilidades. |
| `app/src/main/kotlin/.../feature/` | Funciones de la aplicación: shell principal, onboarding, reproducción, búsqueda y pestañas de biblioteca. |
| `app/src/main/jni/` | Puente JNI C/C++ entre Kotlin y el motor libmpv integrado. |
| `third-party/` | Código fuente upstream (mpv, helpers de mpv-android y Rubber Band Library) y scripts de compilación Android incorporados; se excluyen del inventario de archivos propios del proyecto. Carpetas de primer nivel: `mpv-0.42.0/`, `mpv-android/`, `rubberband-4.0.0/`. |
| `app/src/main/jniLibs/` | Bibliotecas compartidas nativas precompiladas y empaquetadas para las ABI Android admitidas. |
| `app/src/main/res/` | Recursos Android de tipo drawable, fuentes, launcher, cadenas y temas. |
| `gradle/` | Archivos de Gradle Wrapper y catálogo centralizado de versiones de dependencias. |

## Estado del motor de reproducción

El backend de reproducción activo de Mosich es **libmpv**, integrado mediante el puente JNI del proyecto. La migración desde BASS Audio Library ya se completó y BASS dejó de formar parte de la ruta activa de reproducción.

La integración actual se organiza de la siguiente manera:

- `app/src/main/kotlin/is/xyz/mpv/MPVLib.kt` expone la API JNI orientada a Kotlin y las interfaces de observación de eventos y registros.
- `app/src/main/jni/` implementa la gestión del ciclo de vida de mpv, comandos, acceso/observación de propiedades, despacho de eventos y registro.
- `app/src/main/kotlin/com/mosich/player/feature/playback/engine/MpvPlayerAdapter.kt` adapta libmpv al contrato `Player` de Media3.
- `app/src/main/kotlin/com/mosich/player/feature/playback/service/PlaybackService.kt` posee el servicio/sesión de biblioteca multimedia de Media3 y coordina las responsabilidades del servicio de reproducción de Android.

El mantenedor indica que la migración del backend se validó con pruebas en un dispositivo Android físico. Esta es una declaración de estado del proyecto; el ZIP es una instantánea estática de código fuente y no contiene esos resultados de prueba en tiempo de ejecución.

**La finalización de la migración no implica cobertura completa de las capacidades de libmpv.** La aplicación integra la funcionalidad expuesta por su propio adaptador Kotlin/JNI y el flujo de reproducción; no pretende exponer ni implementar todas las capacidades disponibles en libmpv.

Tempo, pitch independiente y modo vinilo se implementan en la capa de motor/preferencias:

- `MpvPlayerAdapter` mapea tempo a la propiedad `speed` de mpv, pitch independiente a la propiedad `pitch` (o a comandos del filtro Rubber Band cuando se selecciona ese motor) y el modo vinilo a la desactivación de `audio-pitch-correction`.
- `AppPreferences` persiste tempo, pitch en semitonos, modo vinilo y el `AudioProcessingEngine` seleccionado.
- `PlaybackService` reenvía esos valores persistidos al motor.
- Existe una primera UI de procesamiento de audio (`AudioProcessingSheet`, `AudioProcessingViewModel`) bajo `core/playback/`.

El flujo de compilación nativa también construye la **Rubber Band Library 4.0.0** vendored antes de mpv. mpv 0.42.0 detecta Rubber Band mediante pkg-config y compila su wrapper `af_rubberband.c` cuando la dependencia está disponible. Rubber Band se construye desde el código fuente confirmado en `third-party/rubberband-4.0.0/`, no se descarga en tiempo de compilación. El prefijo nativo actual usa dependencias estáticas, por lo que no se espera una entrada separada de `librubberband.so` en `app/src/main/jniLibs/`.

Hay dos motores de procesamiento seleccionables mediante `AudioProcessingEngine`:

- `SCALETEMPO2` (por defecto) — filtro WSOLA scaletempo2 integrado en mpv (menor coste de CPU).
- `RUBBERBAND_R3` — Rubber Band Library R3 (`engine=finer`) a través del filtro de audio rubberband de mpv (mayor calidad, mayor coste). La disponibilidad se comprueba en tiempo de ejecución; el adaptador vuelve a scaletempo2 cuando no está disponible.

No está implementado un ecualizador a nivel de aplicación.

## Política de indexación de la biblioteca

`AudioRepository` indexa todos los archivos que MediaStore clasifica como música, sin lista blanca de contenedores/códecs. El único filtro de contenido es una duración mínima de 5 segundos, leída de la columna `DURATION` de MediaStore. Se eliminaron la lista blanca `SupportedAudioFormats` y la dependencia TwedMediaInfo.

## Inventario de archivos

### `.github/workflows/`

- **`.github/workflows/build-native.yml`** — Compila las bibliotecas nativas de tiempo de ejecución de mpv/FFmpeg, la dependencia Rubber Band Library vendored y el puente JNI `libplayer` para las ABI Android configuradas, usando fuentes y scripts de compilación Android vendored.
- **`.github/workflows/build.yml`** — Ejecuta el flujo de compilación de la aplicación Android y publica los artefactos de CI configurados.

### `branding/isotype/`

- **`branding/isotype/mosich-isotype-black.svg`** — Fuente vectorial editable del isotipo standalone de Mosich (variante oscura/negra).
- **`branding/isotype/mosich-isotype-black-p.png`** — Exportación rasterizada del isotipo oscuro/negro de Mosich.
- **`branding/isotype/mosich-isotype-light.svg`** — Fuente vectorial editable del isotipo standalone de Mosich (variante clara).
- **`branding/isotype/mosich-isotype-light-p.png`** — Exportación rasterizada del isotipo claro de Mosich.

### `branding/wordmark/`

- **`branding/wordmark/mosich-wordmark-dark.svg`** — Fuente vectorial editable del wordmark horizontal de Mosich (variante oscura).
- **`branding/wordmark/mosich-wordmark-light.svg`** — Fuente vectorial editable del wordmark horizontal de Mosich (variante clara).

### Raíz del repositorio

- **`.gitignore`** — Lista de archivos y directorios que Git debe dejar sin seguimiento.
- **`LICENSE`** — Contiene los términos de la licencia del proyecto (GPL-3.0).
- **`README.md`** — Presenta Mosich, explica su propósito, características, requisitos de compilación y uso del proyecto.
- **`build.gradle.kts`** — Script de compilación Gradle de la raíz del proyecto.
- **`gradle.properties`** — Propiedades de Gradle para el entorno de compilación.
- **`gradlew`** — Script de inicio de Gradle Wrapper para sistemas tipo Unix.
- **`gradlew.bat`** — Script de inicio de Gradle Wrapper para Windows.
- **`settings.gradle.kts`** — Script de settings de Gradle que incluye el módulo de la aplicación y configura el catálogo de dependencias.

### `app/`

- **`app/build.gradle.kts`** — Script de compilación Gradle del módulo de la aplicación (dependencias, empaquetado nativo, Compose, Room, Media3, etc.).
- **`app/proguard-rules.pro`** — Contiene reglas R8/ProGuard aplicadas durante las compilaciones Android optimizadas.

### `app/keystore/`

- **`app/keystore/.gitkeep`** — Mantiene este directorio, normalmente vacío, presente en el control de versiones.

### `app/src/main/`

- **`app/src/main/AndroidManifest.xml`** — Declara la aplicación Android, sus componentes, permisos, configuración de inicio y servicio de reproducción multimedia.

### `app/src/main/jni/`

- **`app/src/main/jni/Android.mk`** — Define la configuración de compilación del módulo NDK de Android para las fuentes JNI/nativas.
- **`app/src/main/jni/Application.mk`** — Configura opciones globales de compilación NDK, como las ABI objetivo y opciones de la cadena de herramientas nativa.
- **`app/src/main/jni/event.cpp`** — Ejecuta el bucle nativo de eventos de mpv y envía cambios de propiedades, eventos y mensajes de registro a los callbacks de `MPVLib` en Kotlin.
- **`app/src/main/jni/event.h`** — Declara interfaces y tipos utilizados por la implementación nativa de gestión de eventos de mpv.
- **`app/src/main/jni/globals.h`** — Declara el estado nativo compartido y las referencias globales utilizadas por el puente JNI.
- **`app/src/main/jni/jni_utils.cpp`** — Implementa utilidades JNI para convertir valores e interactuar con el entorno de ejecución Java/Kotlin.
- **`app/src/main/jni/jni_utils.h`** — Declara las utilidades JNI compartidas por los archivos fuente del puente nativo.
- **`app/src/main/jni/log.cpp`** — Implementa utilidades de registro nativo y envía diagnósticos a los registros de Android.
- **`app/src/main/jni/log.h`** — Declara las utilidades de registro nativo utilizadas por la implementación JNI.
- **`app/src/main/jni/main.cpp`** — Implementa los puntos de entrada JNI para crear, inicializar, controlar y destruir la instancia integrada de mpv; también prepara el entorno JNI de Android/FFmpeg.
- **`app/src/main/jni/property.cpp`** — Implementa mediante JNI el acceso a propiedades tipadas de mpv, las opciones de texto, la observación de propiedades y la obtención de propiedades de tipo node.

### `app/src/main/jniLibs/arm64-v8a/`

- **`app/src/main/jniLibs/arm64-v8a/libavcodec.so`** — Biblioteca compartida nativa `libavcodec.so` empaquetada para la ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libavdevice.so`** — Biblioteca compartida nativa `libavdevice.so` empaquetada para la ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libavfilter.so`** — Biblioteca compartida nativa `libavfilter.so` empaquetada para la ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libavformat.so`** — Biblioteca compartida nativa `libavformat.so` empaquetada para la ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libavutil.so`** — Biblioteca compartida nativa `libavutil.so` empaquetada para la ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libc++_shared.so`** — Biblioteca compartida nativa `libc++_shared.so` empaquetada para la ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libmpv.so`** — Biblioteca compartida nativa `libmpv.so` empaquetada para la ABI `arm64-v8a` (runtime de libmpv).
- **`app/src/main/jniLibs/arm64-v8a/libplayer.so`** — Biblioteca compartida nativa `libplayer.so` empaquetada para la ABI `arm64-v8a` (puente JNI del proyecto).
- **`app/src/main/jniLibs/arm64-v8a/libswresample.so`** — Biblioteca compartida nativa `libswresample.so` empaquetada para la ABI `arm64-v8a`.
- **`app/src/main/jniLibs/arm64-v8a/libswscale.so`** — Biblioteca compartida nativa `libswscale.so` empaquetada para la ABI `arm64-v8a`.

### `app/src/main/jniLibs/armeabi-v7a/`

- **`app/src/main/jniLibs/armeabi-v7a/libavcodec.so`** — Biblioteca compartida nativa `libavcodec.so` empaquetada para la ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libavdevice.so`** — Biblioteca compartida nativa `libavdevice.so` empaquetada para la ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libavfilter.so`** — Biblioteca compartida nativa `libavfilter.so` empaquetada para la ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libavformat.so`** — Biblioteca compartida nativa `libavformat.so` empaquetada para la ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libavutil.so`** — Biblioteca compartida nativa `libavutil.so` empaquetada para la ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libc++_shared.so`** — Biblioteca compartida nativa `libc++_shared.so` empaquetada para la ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libmpv.so`** — Biblioteca compartida nativa `libmpv.so` empaquetada para la ABI `armeabi-v7a` (runtime de libmpv).
- **`app/src/main/jniLibs/armeabi-v7a/libplayer.so`** — Biblioteca compartida nativa `libplayer.so` empaquetada para la ABI `armeabi-v7a` (puente JNI del proyecto).
- **`app/src/main/jniLibs/armeabi-v7a/libswresample.so`** — Biblioteca compartida nativa `libswresample.so` empaquetada para la ABI `armeabi-v7a`.
- **`app/src/main/jniLibs/armeabi-v7a/libswscale.so`** — Biblioteca compartida nativa `libswscale.so` empaquetada para la ABI `armeabi-v7a`.

### `app/src/main/kotlin/com/mosich/player/`

- **`app/src/main/kotlin/com/mosich/player/MosichApp.kt`** — Clase Application; inicializa la inyección de dependencias, el idioma y el estado global de la aplicación.

### `app/src/main/kotlin/com/mosich/player/core/data/remote/`

- **`app/src/main/kotlin/com/mosich/player/core/data/remote/DeezerClient.kt`** — Cliente HTTP usado para obtener imágenes de artistas desde Deezer.

### `app/src/main/kotlin/com/mosich/player/core/data/repository/`

- **`app/src/main/kotlin/com/mosich/player/core/data/repository/ArtistImageRepository.kt`** — Resuelve y almacena en caché imágenes remotas de artistas.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/AudioRepository.kt`** — Indexa la música local mediante MediaStore, aplica el filtro de duración y expone la biblioteca.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/CoverRepository.kt`** — Extrae y almacena en caché el arte de álbum embebido.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/PlaybackHistoryRepository.kt`** — Persiste y consulta el historial de reproducción y las estadísticas de reproducción.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/PlaylistRepository.kt`** — Gestiona las listas de reproducción del usuario y su pertenencia de canciones.

### `app/src/main/kotlin/com/mosich/player/core/database/`

- **`app/src/main/kotlin/com/mosich/player/core/database/AppDatabase.kt`** — Definición y versión de la base de datos Room.
- **`app/src/main/kotlin/com/mosich/player/core/database/ArtistDao.kt`** — Objeto de acceso a datos para entidades de artistas.
- **`app/src/main/kotlin/com/mosich/player/core/database/ArtistEntity.kt`** — Entidad Room para artistas.
- **`app/src/main/kotlin/com/mosich/player/core/database/PlayStatsDao.kt`** — Objeto de acceso a datos para estadísticas de reproducción.
- **`app/src/main/kotlin/com/mosich/player/core/database/PlayStatsEntity.kt`** — Entidad Room para estadísticas de reproducción.
- **`app/src/main/kotlin/com/mosich/player/core/database/PlaylistDao.kt`** — Objeto de acceso a datos para listas de reproducción.
- **`app/src/main/kotlin/com/mosich/player/core/database/PlaylistEntity.kt`** — Entidad Room para listas de reproducción.
- **`app/src/main/kotlin/com/mosich/player/core/database/PlaylistSongEntity.kt`** — Entidad Room para la pertenencia canción–lista.
- **`app/src/main/kotlin/com/mosich/player/core/database/SongDao.kt`** — Objeto de acceso a datos para canciones.
- **`app/src/main/kotlin/com/mosich/player/core/database/SongEntity.kt`** — Entidad Room para canciones.

### `app/src/main/kotlin/com/mosich/player/core/datastore/`

- **`app/src/main/kotlin/com/mosich/player/core/datastore/AppPreferences.kt`** — Preferencias respaldadas por DataStore (idioma, tempo, pitch, modo vinilo, motor de procesamiento de audio, etc.).

### `app/src/main/kotlin/com/mosich/player/core/designsystem/`

- **`app/src/main/kotlin/com/mosich/player/core/designsystem/EdgeToEdge.kt`** — Ayudantes de configuración de ventana edge-to-edge.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/components/PlaylistRow.kt`** — Composable compartido de fila de lista de reproducción.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/components/TrackRow.kt`** — Composable compartido de fila de pista.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/AppHost.kt`** — Composable anfitrión de la aplicación que envuelve el contenido de las actividades, proporcionando dirección de diseño (RTL/LTR), tipografía según el idioma, configuración de barras del sistema (paleta siempre oscura) y el tema de Mosich.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Color.kt`** — Tokens de color.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/MosichColors.kt`** — Paleta de colores específica de Mosich.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Theme.kt`** — Definición del tema Material 3 (esquema siempre oscuro mapeado desde MosichColors).
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Type.kt`** — Definiciones de tipografía (IBM Plex Sans / Arabic).

### `app/src/main/kotlin/com/mosich/player/core/locale/`

- **`app/src/main/kotlin/com/mosich/player/core/locale/LocaleEntryPoint.kt`** — Punto de entrada para la inyección de dependencias relacionada con el idioma.
- **`app/src/main/kotlin/com/mosich/player/core/locale/LocaleManager.kt`** — Gestiona el idioma de la aplicación (español, inglés, árabe con soporte RTL).

### `app/src/main/kotlin/com/mosich/player/core/model/`

- **`app/src/main/kotlin/com/mosich/player/core/model/Album.kt`** — Modelo de dominio para álbumes.
- **`app/src/main/kotlin/com/mosich/player/core/model/Playlist.kt`** — Modelo de dominio para listas de reproducción.
- **`app/src/main/kotlin/com/mosich/player/core/model/Song.kt`** — Modelo de dominio para canciones.

### `app/src/main/kotlin/com/mosich/player/core/permissions/`

- **`app/src/main/kotlin/com/mosich/player/core/permissions/PermissionHandler.kt`** — Gestiona las solicitudes de permisos en tiempo de ejecución (audio, notificaciones).

### `app/src/main/kotlin/com/mosich/player/core/playback/`

- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingEngine.kt`** — Enum de motores de tempo/pitch seleccionables (`SCALETEMPO2`, `RUBBERBAND_R3`) con claves de almacenamiento estables.
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingSheet.kt`** — UI de bottom-sheet para los controles de procesamiento de audio.
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingStatus.kt`** — Modelo de estado de la capa de procesamiento de audio.
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingViewModel.kt`** — ViewModel que impulsa la hoja de procesamiento de audio y persiste las elecciones del usuario.

### `app/src/main/kotlin/com/mosich/player/core/util/`

- **`app/src/main/kotlin/com/mosich/player/core/util/FileDescriptorHelper.kt`** — Ayudantes para obtener descriptores de archivo a partir de content URIs para la reproducción nativa.

### `app/src/main/kotlin/com/mosich/player/di/`

- **`app/src/main/kotlin/com/mosich/player/di/DatabaseModule.kt`** — Módulo Hilt/Dagger que proporciona la base de datos Room y los DAOs.

### `app/src/main/kotlin/com/mosich/player/feature/main/`

- **`app/src/main/kotlin/com/mosich/player/feature/main/MainActivity.kt`** — Activity principal que aloja el shell de navegación Compose.
- **`app/src/main/kotlin/com/mosich/player/feature/main/MainScreen.kt`** — Pantalla raíz Compose con navegación inferior y slots de contenido.
- **`app/src/main/kotlin/com/mosich/player/feature/main/NavTab.kt`** — Enumeración de las pestañas de la navegación inferior.
- **`app/src/main/kotlin/com/mosich/player/feature/main/components/BottomNavigationPanel.kt`** — Composable de la barra de navegación inferior.

### `app/src/main/kotlin/com/mosich/player/feature/onboarding/`

- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/LoadingScreen.kt`** — Pantalla de carga mostrada mientras se indexa la biblioteca.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/LoadingViewModel.kt`** — ViewModel de la fase de carga/indexación.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/OnboardingActivity.kt`** — Activity que aloja el flujo de onboarding.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/SetupScreen.kt`** — Pantalla de configuración (permisos, preferencias iniciales).
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/SetupViewModel.kt`** — ViewModel de la pantalla de configuración.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/WelcomeScreen.kt`** — Pantalla de bienvenida del flujo de onboarding.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/CapsuleButton.kt`** — Botón estilo cápsula usado en el onboarding.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/OnboardingBackdrop.kt`** — Fondo visual de las pantallas de onboarding.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/SetupCard.kt`** — Componente de tarjeta usado en la pantalla de configuración.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/TypewriterText.kt`** — Composable de texto con animación tipo máquina de escribir.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/state/OnboardingPhase.kt`** — Enumeración de las fases del onboarding.

### `app/src/main/kotlin/com/mosich/player/feature/playback/`

- **`app/src/main/kotlin/com/mosich/player/feature/playback/PlaybackController.kt`** — Controlador de alto nivel que coordina las acciones de reproducción con el servicio y la UI.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/SongMediaItems.kt`** — Ayudantes que convierten canciones de dominio en `MediaItem`s de Media3.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/engine/MpvPlayerAdapter.kt`** — Adaptador que implementa el contrato `Player` de Media3 sobre libmpv (incluyendo tempo, pitch, modo vinilo y selección de motor).
- **`app/src/main/kotlin/com/mosich/player/feature/playback/service/PlaybackService.kt`** — Servicio/sesión de biblioteca multimedia de Media3 que posee la reproducción en segundo plano.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/ui/MiniPlayer.kt`** — Composable de mini-reproductor compacto mostrado encima de la navegación inferior.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/ui/NowPlayingScreen.kt`** — Pantalla completa de “ahora suena”.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/ui/PlayerViewModel.kt`** — ViewModel que expone el estado de reproducción y los comandos a la UI.

### `app/src/main/kotlin/com/mosich/player/feature/search/`

- **`app/src/main/kotlin/com/mosich/player/feature/search/SearchScreen.kt`** — Composable de la pantalla de búsqueda.
- **`app/src/main/kotlin/com/mosich/player/feature/search/SearchViewModel.kt`** — ViewModel que impulsa las consultas de búsqueda contra la biblioteca local.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/albums/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumDetailScreen.kt`** — Pantalla de detalle de álbum.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumsScreen.kt`** — Pantalla de lista de álbumes.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumsViewModel.kt`** — ViewModel de la pestaña de álbumes.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumCard.kt`** — Composable de tarjeta de álbum.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumDetailTopBar.kt`** — Barra superior de la pantalla de detalle de álbum.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumDetailTrackRow.kt`** — Fila de pista usada dentro del detalle de álbum.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumHeroCard.kt`** — Tarjeta hero del detalle de álbum.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/artists/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/ArtistsScreen.kt`** — Pantalla de lista de artistas.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/ArtistsViewModel.kt`** — ViewModel de la pestaña de artistas.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/components/ArtistCircle.kt`** — Composable de avatar circular de artista.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/home/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/HomeScreen.kt`** — Pantalla de la pestaña de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/HomeViewModel.kt`** — ViewModel de la pestaña de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeAlbumCard.kt`** — Tarjeta de álbum usada en la pantalla de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeArtistCard.kt`** — Tarjeta de artista usada en la pantalla de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeBrandHeader.kt`** — Cabecera con isotipo/wordmark y título animado para la pantalla de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroBlurBands.kt`** — Efectos de desenfoque y bandas usados por el carrusel hero de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroCarousel.kt`** — Carrusel con pager horizontal que muestra las tarjetas hero de la pantalla de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroPage.kt`** — Composable de página individual dentro del carrusel hero de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroScrollEfect.kt`** — Efectos de zoom, seguimiento y visuales vinculados al scroll del hero de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroWipe.kt`** — Efectos de barrido/transición para el carrusel hero de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeRecentTrackRow.kt`** — Fila de pista reciente usada en la pantalla de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeSectionHeader.kt`** — Cabecera de sección usada en la pantalla de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeTrackCard.kt`** — Tarjeta de pista usada en la pantalla de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/PlaylistCard.kt`** — Tarjeta de lista de reproducción usada en la pantalla de inicio.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/ResumeCard.kt`** — Tarjeta de “continuar escuchando”.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/ShuffleAllButton.kt`** — Botón de reproducción aleatoria de toda la biblioteca.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/StatsPanel.kt`** — Panel de estadísticas de reproducción.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/model/HeroHeroItem.kt`** — Modelo inmutable para una tarjeta individual del carrusel hero de inicio (soporta pistas y contenido editorial futuro).

### `app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/PlaylistScreen.kt`** — Pantalla de la pestaña de listas de reproducción.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/PlaylistViewModel.kt`** — ViewModel de la pestaña de listas de reproducción.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/TracksScreen.kt`** — Pantalla de la pestaña de pistas.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/TracksViewModel.kt`** — ViewModel de la pestaña de pistas.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/components/TracksHeader.kt`** — Composable de cabecera para la pestaña de pistas (título, contador, efectos de desenfoque).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/components/TracksSortMenu.kt`** — Composable de menú de ordenamiento para la pestaña de pistas (opciones para ordenar por título, artista, álbum, duración, etc., con indicadores ascendente/descendente).

### `app/src/main/kotlin/is/xyz/mpv/`

- **`app/src/main/kotlin/is/xyz/mpv/MPVLib.kt`** — API JNI orientada a Kotlin para libmpv (ciclo de vida, comandos, propiedades, observadores).

### `app/src/main/res/drawable-night/`

- **`app/src/main/res/drawable-night/ic_mosich_splash.xml`** — Drawable del isotipo de splash en modo nocturno.

### `app/src/main/res/drawable/`

- **`app/src/main/res/drawable/ic_album_filled.xml`** — Icono de álbum relleno.
- **`app/src/main/res/drawable/ic_album_outline.xml`** — Icono de álbum en contorno.
- **`app/src/main/res/drawable/ic_app_logo.xml`** — Drawable del logo de la aplicación.
- **`app/src/main/res/drawable/ic_arrow_back_ios.xml`** — Icono de flecha atrás.
- **`app/src/main/res/drawable/ic_arrow_forward_ios.xml`** — Icono de flecha adelante.
- **`app/src/main/res/drawable/ic_arrow_downward.xml`** — Icono de flecha hacia abajo (usado para dirección de ordenamiento).
- **`app/src/main/res/drawable/ic_arrow_upward.xml`** — Icono de flecha hacia arriba (usado para dirección de ordenamiento).
- **`app/src/main/res/drawable/ic_artist_filled.xml`** — Icono de artista relleno.
- **`app/src/main/res/drawable/ic_artist_outline.xml`** — Icono de artista en contorno.
- **`app/src/main/res/drawable/ic_battery_full.xml`** — Icono de batería.
- **`app/src/main/res/drawable/ic_block_outline.xml`** — Icono de bloqueo/contorno.
- **`app/src/main/res/drawable/ic_bluetooth.xml`** — Icono de Bluetooth.
- **`app/src/main/res/drawable/ic_brightness3_filled.xml`** — Icono de brillo/noche.
- **`app/src/main/res/drawable/ic_cancel_filled.xml`** — Icono de cancelar/cerrar.
- **`app/src/main/res/drawable/ic_check.xml`** — Icono de verificación.
- **`app/src/main/res/drawable/ic_check_circle_filled.xml`** — Icono de círculo de verificación relleno.
- **`app/src/main/res/drawable/ic_chevron_left.xml`** — Icono de chevron izquierdo.
- **`app/src/main/res/drawable/ic_chevron_right.xml`** — Icono de chevron derecho.
- **`app/src/main/res/drawable/ic_circle_filled.xml`** — Icono de círculo relleno.
- **`app/src/main/res/drawable/ic_code.xml`** — Icono de código.
- **`app/src/main/res/drawable/ic_dark_mode_filled.xml`** — Icono de modo oscuro.
- **`app/src/main/res/drawable/ic_earbud2_filled.xml`** — Icono de auricular.
- **`app/src/main/res/drawable/ic_edit_audio.xml`** — Icono de edición/procesamiento de audio.
- **`app/src/main/res/drawable/ic_equalizer.xml`** — Icono de ecualizador.
- **`app/src/main/res/drawable/ic_favorite_filled.xml`** — Icono de favorito relleno.
- **`app/src/main/res/drawable/ic_favorite_outline.xml`** — Icono de favorito en contorno.
- **`app/src/main/res/drawable/ic_folder_filled.xml`** — Icono de carpeta.
- **`app/src/main/res/drawable/ic_headphones_filled.xml`** — Icono de auriculares.
- **`app/src/main/res/drawable/ic_home_filled.xml`** — Icono de inicio relleno.
- **`app/src/main/res/drawable/ic_home_outline.xml`** — Icono de inicio en contorno.
- **`app/src/main/res/drawable/ic_info_filled.xml`** — Icono de información.
- **`app/src/main/res/drawable/ic_language.xml`** — Icono de idioma.
- **`app/src/main/res/drawable/ic_launcher_background.xml`** — Capa de fondo del launcher.
- **`app/src/main/res/drawable/ic_launcher_foreground.xml`** — Capa de primer plano del launcher.
- **`app/src/main/res/drawable/ic_light_mode_filled.xml`** — Icono de modo claro.
- **`app/src/main/res/drawable/ic_lyrics_filled.xml`** — Icono de letras relleno.
- **`app/src/main/res/drawable/ic_lyrics_outline.xml`** — Icono de letras en contorno.
- **`app/src/main/res/drawable/ic_menu.xml`** — Icono de menú.
- **`app/src/main/res/drawable/ic_mode_night_filled.xml`** — Icono de modo nocturno.
- **`app/src/main/res/drawable/ic_more_horiz.xml`** — Icono de más horizontal.
- **`app/src/main/res/drawable/ic_more_vert.xml`** — Icono de más vertical.
- **`app/src/main/res/drawable/ic_mosich_isotype.xml`** — Drawable vectorial del isotipo de Mosich.
- **`app/src/main/res/drawable/ic_mosich_splash.xml`** — Drawable del isotipo de splash.
- **`app/src/main/res/drawable/ic_music_note2.xml`** — Variante de icono de nota musical.
- **`app/src/main/res/drawable/ic_music_note_filled.xml`** — Icono de nota musical relleno.
- **`app/src/main/res/drawable/ic_music_note_outline.xml`** — Icono de nota musical en contorno.
- **`app/src/main/res/drawable/ic_notifications_filled.xml`** — Icono de notificaciones.
- **`app/src/main/res/drawable/ic_pause_circle_filled.xml`** — Icono de pausa en círculo.
- **`app/src/main/res/drawable/ic_pause_filled.xml`** — Icono de pausa.
- **`app/src/main/res/drawable/ic_play_arrow_filled.xml`** — Icono de reproducción.
- **`app/src/main/res/drawable/ic_play_circle_filled.xml`** — Icono de reproducción en círculo.
- **`app/src/main/res/drawable/ic_playlist_play.xml`** — Icono de reproducción de lista.
- **`app/src/main/res/drawable/ic_queue_music.xml`** — Icono de cola de música.
- **`app/src/main/res/drawable/ic_radio_button_checked.xml`** — Icono de botón de radio seleccionado.
- **`app/src/main/res/drawable/ic_radio_button_unchecked.xml`** — Icono de botón de radio no seleccionado.
- **`app/src/main/res/drawable/ic_repeat.xml`** — Icono de repetición.
- **`app/src/main/res/drawable/ic_repeat_one.xml`** — Icono de repetición de una pista.
- **`app/src/main/res/drawable/ic_search.xml`** — Icono de búsqueda.
- **`app/src/main/res/drawable/ic_security.xml`** — Icono de seguridad.
- **`app/src/main/res/drawable/ic_settings_filled.xml`** — Icono de ajustes.
- **`app/src/main/res/drawable/ic_shuffle.xml`** — Icono de aleatorio.
- **`app/src/main/res/drawable/ic_sort.xml`** — Icono de ordenar.
- **`app/src/main/res/drawable/ic_sort_arrow.xml`** — Icono de flecha de ordenamiento.
- **`app/src/main/res/drawable/ic_skip_next_filled.xml`** — Icono de siguiente.
- **`app/src/main/res/drawable/ic_skip_previous_filled.xml`** — Icono de anterior.
- **`app/src/main/res/drawable/ic_timer_filled.xml`** — Icono de temporizador.
- **`app/src/main/res/drawable/media3_notification_small_icon.xml`** — Icono pequeño usado por las notificaciones de Media3.

### `app/src/main/res/font/`

- **`app/src/main/res/font/ibmplexsans_bold.otf`** — IBM Plex Sans Bold.
- **`app/src/main/res/font/ibmplexsans_bold_italic.otf`** — IBM Plex Sans Bold Italic.
- **`app/src/main/res/font/ibmplexsans_medium.otf`** — IBM Plex Sans Medium.
- **`app/src/main/res/font/ibmplexsans_medium_italic.otf`** — IBM Plex Sans Medium Italic.
- **`app/src/main/res/font/ibmplexsans_regular.otf`** — IBM Plex Sans Regular.
- **`app/src/main/res/font/ibmplexsans_regular_italic.otf`** — IBM Plex Sans Regular Italic.
- **`app/src/main/res/font/ibmplexsans_semibold.otf`** — IBM Plex Sans SemiBold.
- **`app/src/main/res/font/ibmplexsans_semibold_italic.otf`** — IBM Plex Sans SemiBold Italic.
- **`app/src/main/res/font/ibmplexsans_text.otf`** — IBM Plex Sans Text.
- **`app/src/main/res/font/ibmplexsans_text_italic.otf`** — IBM Plex Sans Text Italic.
- **`app/src/main/res/font/ibmplexsansarabic_bold.otf`** — IBM Plex Sans Arabic Bold.
- **`app/src/main/res/font/ibmplexsansarabic_medium.otf`** — IBM Plex Sans Arabic Medium.
- **`app/src/main/res/font/ibmplexsansarabic_regular.otf`** — IBM Plex Sans Arabic Regular.
- **`app/src/main/res/font/ibmplexsansarabic_semibold.otf`** — IBM Plex Sans Arabic SemiBold.
- **`app/src/main/res/font/ibmplexsansarabic_text.otf`** — IBM Plex Sans Arabic Text.

### `app/src/main/res/mipmap-anydpi-v26/`

- **`app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`** — Definición del icono adaptativo del launcher.
- **`app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`** — Definición del icono redondo adaptativo del launcher.

### `app/src/main/res/values/`

- **`app/src/main/res/values/strings.xml`** — Recursos de cadenas por defecto (español).
- **`app/src/main/res/values/themes.xml`** — Recursos de tema por defecto.

### `app/src/main/res/values-ar/`

- **`app/src/main/res/values-ar/strings.xml`** — Recursos de cadenas en árabe (RTL).

### `app/src/main/res/values-en/`

- **`app/src/main/res/values-en/strings.xml`** — Recursos de cadenas en inglés.

### `app/src/main/res/values-v29/`

- **`app/src/main/res/values-v29/themes.xml`** — Recursos de tema para API 29+.

### `docs/architecture/`

- **`docs/architecture/FILES.md`** — Este inventario de estructura del repositorio en inglés.
- **`docs/architecture/FILES-es.md`** — Traducción al español de este inventario de estructura del repositorio.

### `gradle/`

- **`gradle/libs.versions.toml`** — Catálogo centralizado de versiones de dependencias.
- **`gradle/wrapper/gradle-wrapper.jar`** — Binario de Gradle Wrapper.
- **`gradle/wrapper/gradle-wrapper.properties`** — Configuración de Gradle Wrapper (URL de distribución y versión).

### `third-party/` (solo carpetas de primer nivel)

El contenido de `third-party/` se excluye deliberadamente de este inventario. La carpeta contiene actualmente:

- `mpv-0.42.0/`
- `mpv-android/`
- `rubberband-4.0.0/`
