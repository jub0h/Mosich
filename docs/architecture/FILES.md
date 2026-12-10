# FILES.md

## Purpose

This document describes the repository structure and the responsibility of each project-owned file in the inspected archive. All paths are relative to the repository root (`./`). Descriptions are based on the files and directory organization present in this snapshot.

## Scope

- Only project-owned files are documented, including source code, Android resources, build configuration, native libraries and documentation.
- `.git/`, `third-party/` and `third_party/` are excluded, including their contents.
- Bundled native runtime libraries under `app/src/main/jniLibs/` are included because they are stored in the application module.
- Generated build outputs and files not present in the supplied archive are not listed.

## High-level structure

| Location | Responsibility |
|---|---|
| `.github/workflows/` | GitHub Actions workflows for Android and native builds. |
| `app/` | Android application module, Kotlin source, JNI bridge, native runtime libraries and resources. |
| `branding/` | Source vector artwork and raster exports for the Mosich isotype and wordmark. |
| `app/src/main/kotlin/.../core/` | Shared application infrastructure: data repositories, database, preferences, design system, locale, models, permissions, audio-processing contracts and utilities. |
| `app/src/main/kotlin/.../feature/` | Application features: main shell, onboarding, playback, search and library tabs. |
| `app/src/main/jni/` | C/C++ JNI bridge between Kotlin and the embedded libmpv engine. |
| `third-party/` | Vendored upstream sources (mpv, mpv-android helpers and Rubber Band Library) and Android build scripts; excluded from this project-owned file inventory. Top-level folders only: `mpv-0.42.0/`, `mpv-android/`, `rubberband-4.0.0/`. |
| `app/src/main/jniLibs/` | Prebuilt native shared libraries packaged for supported Android ABIs. |
| `app/src/main/res/` | Android drawable, font, launcher, string and theme resources. |
| `gradle/` | Gradle Wrapper files and centralized dependency version catalog. |

## Playback engine status

Mosich's active playback backend is **libmpv**, integrated through the project's JNI bridge. The previous BASS Audio Library playback backend has been migrated out of the active playback path.

The current integration is organized as follows:

- `app/src/main/kotlin/is/xyz/mpv/MPVLib.kt` exposes the Kotlin-facing JNI API and event/log observer interfaces.
- `app/src/main/jni/` implements native mpv lifecycle management, commands, property access/observation, event dispatch and logging.
- `app/src/main/kotlin/com/mosich/player/feature/playback/engine/MpvPlayerAdapter.kt` adapts libmpv to the Media3 `Player` contract.
- `app/src/main/kotlin/com/mosich/player/feature/playback/service/PlaybackService.kt` owns the Media3 media-library service/session and coordinates Android playback-service responsibilities.

The maintainer reports that the completed backend migration was validated with runtime tests on a physical Android device. This is a project-status statement supplied by the maintainer; the ZIP itself is a static source snapshot and does not contain those runtime test results.

**Migration completion does not mean full libmpv feature coverage.** The application currently integrates the functionality exposed by its own Kotlin/JNI adapter and playback flow; it does not claim to expose or implement every capability available in libmpv.

Tempo, independent pitch and vinyl-style processing are implemented at the engine/preference layer:

- `MpvPlayerAdapter` maps tempo to mpv's `speed` property, independent pitch to mpv's `pitch` property (or to Rubber Band filter commands when that engine is selected), and vinyl-style mode to disabling `audio-pitch-correction`.
- `AppPreferences` persists tempo, pitch in semitones, vinyl-mode and the selected `AudioProcessingEngine`.
- `PlaybackService` forwards those persisted values to the engine.
- A first audio-processing UI exists (`AudioProcessingSheet`, `AudioProcessingViewModel`) under `core/playback/`.

The native build workflow also builds vendored **Rubber Band Library 4.0.0** before mpv. mpv 0.42.0 detects Rubber Band through pkg-config and compiles its `af_rubberband.c` wrapper when the dependency is available. Rubber Band is built from the committed `third-party/rubberband-4.0.0/` source, not downloaded at build time. The current native prefix uses static dependencies, so no separate `librubberband.so` entry is expected in `app/src/main/jniLibs/`.

Two processing engines are selectable via `AudioProcessingEngine`:

- `SCALETEMPO2` (default) — mpv's built-in WSOLA scaletempo2 filter (lower CPU cost).
- `RUBBERBAND_R3` — Rubber Band Library R3 (`engine=finer`) via mpv's rubberband audio filter (higher quality, higher cost). Availability is probed at runtime; the adapter falls back to scaletempo2 when unavailable.

An application-level equalizer is not implemented.

## Library indexing policy

`AudioRepository` indexes every file MediaStore classifies as music, without a container/codec allowlist. The only content gate is a minimum duration of 5 seconds, read from the MediaStore `DURATION` column. The previous `SupportedAudioFormats` allowlist and the TwedMediaInfo dependency were removed.

## File inventory

### `.github/workflows/`

- **`.github/workflows/build-native.yml`** — Builds the native mpv/FFmpeg runtime libraries, vendored Rubber Band Library dependency and the `libplayer` JNI bridge for the configured Android ABIs, using vendored sources and Android build scripts.
- **`.github/workflows/build.yml`** — Runs the Android application build workflow and publishes its configured CI artifacts.

### `branding/isotype/`

- **`branding/isotype/mosich-isotype-black.svg`** — Editable vector source for the Mosich standalone isotype (dark/black variant).
- **`branding/isotype/mosich-isotype-black-p.png`** — Raster export of the dark/black Mosich isotype.
- **`branding/isotype/mosich-isotype-light.svg`** — Editable vector source for the Mosich standalone isotype (light variant).
- **`branding/isotype/mosich-isotype-light-p.png`** — Raster export of the light Mosich isotype.

### `branding/wordmark/`

- **`branding/wordmark/mosich-wordmark-dark.svg`** — Editable vector source for the horizontal Mosich wordmark (dark variant).
- **`branding/wordmark/mosich-wordmark-light.svg`** — Editable vector source for the horizontal Mosich wordmark (light variant).

### Repository root

- **`.gitignore`** — Lists files and directories that Git should leave untracked.
- **`LICENSE`** — Contains the project license terms (GPL-3.0).
- **`README.md`** — Introduces Mosich, explains its purpose, features, setup, build requirements and project usage.
- **`build.gradle.kts`** — Root Gradle build script for the project.
- **`gradle.properties`** — Gradle properties for the build environment.
- **`gradlew`** — Gradle Wrapper launcher script for Unix-like systems.
- **`gradlew.bat`** — Gradle Wrapper launcher script for Windows.
- **`settings.gradle.kts`** — Gradle settings script that includes the application module and configures the dependency catalog.

### `app/`

- **`app/build.gradle.kts`** — Application-module Gradle build script (dependencies, native packaging, Compose, Room, Media3, etc.).
- **`app/proguard-rules.pro`** — Contains R8/ProGuard rules applied during optimized Android builds.

### `app/keystore/`

- **`app/keystore/.gitkeep`** — Keeps this otherwise empty directory present in version control.

### `app/src/main/`

- **`app/src/main/AndroidManifest.xml`** — Declares the Android application, components, permissions, launcher configuration and media playback service.

### `app/src/main/jni/`

- **`app/src/main/jni/Android.mk`** — Defines the Android NDK module build configuration for the JNI/native sources.
- **`app/src/main/jni/Application.mk`** — Configures NDK application-wide build settings such as target ABIs and native toolchain options.
- **`app/src/main/jni/event.cpp`** — Runs the native mpv event loop and forwards property changes, mpv events and log messages to the Kotlin-facing `MPVLib` callbacks.
- **`app/src/main/jni/event.h`** — Declares interfaces and types used by the native mpv event handling implementation.
- **`app/src/main/jni/globals.h`** — Declares shared native state and global references used by the JNI bridge.
- **`app/src/main/jni/jni_utils.cpp`** — Implements JNI helper routines used to convert values and interact with the Java/Kotlin runtime.
- **`app/src/main/jni/jni_utils.h`** — Declares JNI helper routines shared by the native bridge source files.
- **`app/src/main/jni/log.cpp`** — Implements native logging helpers and forwards native diagnostics to Android logging.
- **`app/src/main/jni/log.h`** — Declares native logging helpers used by the JNI implementation.
- **`app/src/main/jni/main.cpp`** — Implements the main JNI entry points for creating, initializing, controlling and destroying the embedded mpv instance; it also prepares the Android/FFmpeg JNI environment.
- **`app/src/main/jni/property.cpp`** — Implements JNI accessors for typed mpv properties, string options, property observation and node-valued property retrieval.

### `app/src/main/jniLibs/arm64-v8a/`

- **`app/src/main/jniLibs/arm64-v8a/libavcodec.so`** — Bundled native shared library `libavcodec.so` for the `arm64-v8a` ABI.
- **`app/src/main/jniLibs/arm64-v8a/libavdevice.so`** — Bundled native shared library `libavdevice.so` for the `arm64-v8a` ABI.
- **`app/src/main/jniLibs/arm64-v8a/libavfilter.so`** — Bundled native shared library `libavfilter.so` for the `arm64-v8a` ABI.
- **`app/src/main/jniLibs/arm64-v8a/libavformat.so`** — Bundled native shared library `libavformat.so` for the `arm64-v8a` ABI.
- **`app/src/main/jniLibs/arm64-v8a/libavutil.so`** — Bundled native shared library `libavutil.so` for the `arm64-v8a` ABI.
- **`app/src/main/jniLibs/arm64-v8a/libc++_shared.so`** — Bundled native shared library `libc++_shared.so` for the `arm64-v8a` ABI.
- **`app/src/main/jniLibs/arm64-v8a/libmpv.so`** — Bundled native shared library `libmpv.so` for the `arm64-v8a` ABI (libmpv runtime).
- **`app/src/main/jniLibs/arm64-v8a/libplayer.so`** — Bundled native shared library `libplayer.so` for the `arm64-v8a` ABI (project JNI bridge).
- **`app/src/main/jniLibs/arm64-v8a/libswresample.so`** — Bundled native shared library `libswresample.so` for the `arm64-v8a` ABI.
- **`app/src/main/jniLibs/arm64-v8a/libswscale.so`** — Bundled native shared library `libswscale.so` for the `arm64-v8a` ABI.

### `app/src/main/jniLibs/armeabi-v7a/`

- **`app/src/main/jniLibs/armeabi-v7a/libavcodec.so`** — Bundled native shared library `libavcodec.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libavdevice.so`** — Bundled native shared library `libavdevice.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libavfilter.so`** — Bundled native shared library `libavfilter.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libavformat.so`** — Bundled native shared library `libavformat.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libavutil.so`** — Bundled native shared library `libavutil.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libc++_shared.so`** — Bundled native shared library `libc++_shared.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libmpv.so`** — Bundled native shared library `libmpv.so` for the `armeabi-v7a` ABI (libmpv runtime).
- **`app/src/main/jniLibs/armeabi-v7a/libplayer.so`** — Bundled native shared library `libplayer.so` for the `armeabi-v7a` ABI (project JNI bridge).
- **`app/src/main/jniLibs/armeabi-v7a/libswresample.so`** — Bundled native shared library `libswresample.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libswscale.so`** — Bundled native shared library `libswscale.so` for the `armeabi-v7a` ABI.

### `app/src/main/kotlin/com/mosich/player/`

- **`app/src/main/kotlin/com/mosich/player/MosichApp.kt`** — Application class; initializes dependency injection, locale and global app state.

### `app/src/main/kotlin/com/mosich/player/core/data/remote/`

- **`app/src/main/kotlin/com/mosich/player/core/data/remote/DeezerClient.kt`** — HTTP client used to fetch artist images from Deezer.

### `app/src/main/kotlin/com/mosich/player/core/data/repository/`

- **`app/src/main/kotlin/com/mosich/player/core/data/repository/ArtistImageRepository.kt`** — Resolves and caches remote artist images.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/AudioRepository.kt`** — Indexes local music via MediaStore, applies the duration gate and exposes the library.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/CoverRepository.kt`** — Extracts and caches embedded album artwork.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/PlaybackHistoryRepository.kt`** — Persists and queries playback history and play statistics.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/PlaylistRepository.kt`** — Manages user playlists and their song membership.

### `app/src/main/kotlin/com/mosich/player/core/database/`

- **`app/src/main/kotlin/com/mosich/player/core/database/AppDatabase.kt`** — Room database definition and version.
- **`app/src/main/kotlin/com/mosich/player/core/database/ArtistDao.kt`** — Data-access object for artist entities.
- **`app/src/main/kotlin/com/mosich/player/core/database/ArtistEntity.kt`** — Room entity for artists.
- **`app/src/main/kotlin/com/mosich/player/core/database/PlayStatsDao.kt`** — Data-access object for play statistics.
- **`app/src/main/kotlin/com/mosich/player/core/database/PlayStatsEntity.kt`** — Room entity for play statistics.
- **`app/src/main/kotlin/com/mosich/player/core/database/PlaylistDao.kt`** — Data-access object for playlists.
- **`app/src/main/kotlin/com/mosich/player/core/database/PlaylistEntity.kt`** — Room entity for playlists.
- **`app/src/main/kotlin/com/mosich/player/core/database/PlaylistSongEntity.kt`** — Room entity for playlist–song membership.
- **`app/src/main/kotlin/com/mosich/player/core/database/SongDao.kt`** — Data-access object for songs.
- **`app/src/main/kotlin/com/mosich/player/core/database/SongEntity.kt`** — Room entity for songs.

### `app/src/main/kotlin/com/mosich/player/core/datastore/`

- **`app/src/main/kotlin/com/mosich/player/core/datastore/AppPreferences.kt`** — DataStore-backed preferences (locale, tempo, pitch, vinyl mode, audio-processing engine, etc.).

### `app/src/main/kotlin/com/mosich/player/core/designsystem/`

- **`app/src/main/kotlin/com/mosich/player/core/designsystem/EdgeToEdge.kt`** — Edge-to-edge window configuration helpers.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/components/PlaylistRow.kt`** — Shared playlist row composable.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/components/TrackRow.kt`** — Shared track row composable.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/AppHost.kt`** — Application host composable that wraps activity content, providing layout direction (RTL/LTR), language-aware typography, system bar configuration (always dark palette) and the Mosich theme.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Color.kt`** — Color tokens.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/MosichColors.kt`** — Mosich-specific color palette.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Theme.kt`** — Material 3 theme definition (always dark scheme mapped from MosichColors).
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Type.kt`** — Typography definitions (IBM Plex Sans / Arabic).

### `app/src/main/kotlin/com/mosich/player/core/locale/`

- **`app/src/main/kotlin/com/mosich/player/core/locale/LocaleEntryPoint.kt`** — Entry point for locale-related dependency injection.
- **`app/src/main/kotlin/com/mosich/player/core/locale/LocaleManager.kt`** — Manages application locale (Spanish, English, Arabic with RTL support).

### `app/src/main/kotlin/com/mosich/player/core/model/`

- **`app/src/main/kotlin/com/mosich/player/core/model/Album.kt`** — Domain model for albums.
- **`app/src/main/kotlin/com/mosich/player/core/model/Playlist.kt`** — Domain model for playlists.
- **`app/src/main/kotlin/com/mosich/player/core/model/Song.kt`** — Domain model for songs.

### `app/src/main/kotlin/com/mosich/player/core/permissions/`

- **`app/src/main/kotlin/com/mosich/player/core/permissions/PermissionHandler.kt`** — Handles runtime permission requests (audio, notifications).

### `app/src/main/kotlin/com/mosich/player/core/playback/`

- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingEngine.kt`** — Enum of selectable tempo/pitch engines (`SCALETEMPO2`, `RUBBERBAND_R3`) with stable storage keys.
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingSheet.kt`** — Bottom-sheet UI for audio-processing controls.
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingStatus.kt`** — Status model for the audio-processing layer.
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingViewModel.kt`** — ViewModel that drives the audio-processing sheet and persists user choices.

### `app/src/main/kotlin/com/mosich/player/core/util/`

- **`app/src/main/kotlin/com/mosich/player/core/util/FileDescriptorHelper.kt`** — Helpers for obtaining file descriptors from content URIs for native playback.

### `app/src/main/kotlin/com/mosich/player/di/`

- **`app/src/main/kotlin/com/mosich/player/di/DatabaseModule.kt`** — Hilt/Dagger module that provides the Room database and DAOs.

### `app/src/main/kotlin/com/mosich/player/feature/main/`

- **`app/src/main/kotlin/com/mosich/player/feature/main/MainActivity.kt`** — Main activity that hosts the Compose navigation shell.
- **`app/src/main/kotlin/com/mosich/player/feature/main/MainScreen.kt`** — Root Compose screen with bottom navigation and content slots.
- **`app/src/main/kotlin/com/mosich/player/feature/main/NavTab.kt`** — Enumeration of the bottom-navigation tabs.
- **`app/src/main/kotlin/com/mosich/player/feature/main/components/BottomNavigationPanel.kt`** — Bottom navigation bar composable.

### `app/src/main/kotlin/com/mosich/player/feature/onboarding/`

- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/LoadingScreen.kt`** — Loading screen shown while the library is indexed.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/LoadingViewModel.kt`** — ViewModel for the loading/indexing phase.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/OnboardingActivity.kt`** — Activity that hosts the onboarding flow.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/SetupScreen.kt`** — Setup screen (permissions, initial preferences).
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/SetupViewModel.kt`** — ViewModel for the setup screen.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/WelcomeScreen.kt`** — Welcome screen of the onboarding flow.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/CapsuleButton.kt`** — Capsule-style button used in onboarding.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/OnboardingBackdrop.kt`** — Backdrop visual for onboarding screens.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/SetupCard.kt`** — Card component used on the setup screen.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/TypewriterText.kt`** — Typewriter-style text animation composable.
- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/state/OnboardingPhase.kt`** — Enumeration of onboarding phases.

### `app/src/main/kotlin/com/mosich/player/feature/playback/`

- **`app/src/main/kotlin/com/mosich/player/feature/playback/PlaybackController.kt`** — High-level controller that coordinates playback actions with the service and UI.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/SongMediaItems.kt`** — Helpers that convert domain songs into Media3 `MediaItem`s.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/engine/MpvPlayerAdapter.kt`** — Adapter that implements the Media3 `Player` contract on top of libmpv (including tempo, pitch, vinyl mode and engine selection).
- **`app/src/main/kotlin/com/mosich/player/feature/playback/service/PlaybackService.kt`** — Media3 media-library service/session that owns background playback.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/ui/MiniPlayer.kt`** — Compact mini-player composable shown above the bottom navigation.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/ui/NowPlayingScreen.kt`** — Full now-playing screen.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/ui/PlayerViewModel.kt`** — ViewModel that exposes playback state and commands to the UI.

### `app/src/main/kotlin/com/mosich/player/feature/search/`

- **`app/src/main/kotlin/com/mosich/player/feature/search/SearchScreen.kt`** — Search screen composable.
- **`app/src/main/kotlin/com/mosich/player/feature/search/SearchViewModel.kt`** — ViewModel that powers search queries against the local library.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/albums/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumDetailScreen.kt`** — Album detail screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumsScreen.kt`** — Albums list screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumsViewModel.kt`** — ViewModel for the albums tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumCard.kt`** — Album card composable.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumDetailTopBar.kt`** — Top bar for the album detail screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumDetailTrackRow.kt`** — Track row used inside album detail.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumHeroCard.kt`** — Hero card for album detail.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/artists/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/ArtistsScreen.kt`** — Artists list screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/ArtistsViewModel.kt`** — ViewModel for the artists tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/components/ArtistCircle.kt`** — Circular artist avatar composable.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/home/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/HomeScreen.kt`** — Home tab screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/HomeViewModel.kt`** — ViewModel for the home tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeAlbumCard.kt`** — Album card used on the home screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeArtistCard.kt`** — Artist card used on the home screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeBrandHeader.kt`** — Branded header with isotype/wordmark and animated title for the home screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroBlurBands.kt`** — Blur and band effects used by the home hero carousel.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroCarousel.kt`** — Horizontal pager carousel that displays the home hero cards.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroPage.kt`** — Individual page composable inside the home hero carousel.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroScrollEfect.kt`** — Scroll-linked zoom, follow and visual effects for the home hero.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroWipe.kt`** — Wipe/transition effects for the home hero carousel.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeRecentTrackRow.kt`** — Recent-track row used on the home screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeSectionHeader.kt`** — Section header used on the home screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeTrackCard.kt`** — Track card used on the home screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/PlaylistCard.kt`** — Playlist card used on the home screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/ResumeCard.kt`** — “Resume listening” card.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/ShuffleAllButton.kt`** — Shuffle-all-library button.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/StatsPanel.kt`** — Playback-statistics panel.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/model/HeroHeroItem.kt`** — Immutable model for a single card in the home hero carousel (supports tracks and future editorial content).

### `app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/PlaylistScreen.kt`** — Playlists tab screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/PlaylistViewModel.kt`** — ViewModel for the playlists tab.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/TracksScreen.kt`** — Tracks tab screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/TracksViewModel.kt`** — ViewModel for the tracks tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/components/TracksHeader.kt`** — Header composable for the tracks tab (title, count, blur effects).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/components/TracksSortMenu.kt`** — Sort menu composable for the tracks tab (options for sorting by title, artist, album, duration, etc., with ascending/descending indicators).

### `app/src/main/kotlin/is/xyz/mpv/`

- **`app/src/main/kotlin/is/xyz/mpv/MPVLib.kt`** — Kotlin-facing JNI API for libmpv (lifecycle, commands, properties, observers).

### `app/src/main/res/drawable-night/`

- **`app/src/main/res/drawable-night/ic_mosich_splash.xml`** — Night-mode splash isotype drawable.

### `app/src/main/res/drawable/`

- **`app/src/main/res/drawable/ic_album_filled.xml`** — Filled album icon.
- **`app/src/main/res/drawable/ic_album_outline.xml`** — Outline album icon.
- **`app/src/main/res/drawable/ic_app_logo.xml`** — Application logo drawable.
- **`app/src/main/res/drawable/ic_arrow_back_ios.xml`** — Back-arrow icon.
- **`app/src/main/res/drawable/ic_arrow_forward_ios.xml`** — Forward-arrow icon.
- **`app/src/main/res/drawable/ic_arrow_downward.xml`** — Downward arrow icon (used for sort direction).
- **`app/src/main/res/drawable/ic_arrow_upward.xml`** — Upward arrow icon (used for sort direction).
- **`app/src/main/res/drawable/ic_artist_filled.xml`** — Filled artist icon.
- **`app/src/main/res/drawable/ic_artist_outline.xml`** — Outline artist icon.
- **`app/src/main/res/drawable/ic_battery_full.xml`** — Battery icon.
- **`app/src/main/res/drawable/ic_block_outline.xml`** — Block/outline icon.
- **`app/src/main/res/drawable/ic_bluetooth.xml`** — Bluetooth icon.
- **`app/src/main/res/drawable/ic_brightness3_filled.xml`** — Brightness/night icon.
- **`app/src/main/res/drawable/ic_cancel_filled.xml`** — Cancel/close icon.
- **`app/src/main/res/drawable/ic_check.xml`** — Check icon.
- **`app/src/main/res/drawable/ic_check_circle_filled.xml`** — Filled check-circle icon.
- **`app/src/main/res/drawable/ic_chevron_left.xml`** — Chevron-left icon.
- **`app/src/main/res/drawable/ic_chevron_right.xml`** — Chevron-right icon.
- **`app/src/main/res/drawable/ic_circle_filled.xml`** — Filled circle icon.
- **`app/src/main/res/drawable/ic_code.xml`** — Code icon.
- **`app/src/main/res/drawable/ic_dark_mode_filled.xml`** — Dark-mode icon.
- **`app/src/main/res/drawable/ic_earbud2_filled.xml`** — Earbud icon.
- **`app/src/main/res/drawable/ic_edit_audio.xml`** — Edit-audio / processing icon.
- **`app/src/main/res/drawable/ic_equalizer.xml`** — Equalizer icon.
- **`app/src/main/res/drawable/ic_favorite_filled.xml`** — Filled favorite icon.
- **`app/src/main/res/drawable/ic_favorite_outline.xml`** — Outline favorite icon.
- **`app/src/main/res/drawable/ic_folder_filled.xml`** — Folder icon.
- **`app/src/main/res/drawable/ic_headphones_filled.xml`** — Headphones icon.
- **`app/src/main/res/drawable/ic_home_filled.xml`** — Filled home icon.
- **`app/src/main/res/drawable/ic_home_outline.xml`** — Outline home icon.
- **`app/src/main/res/drawable/ic_info_filled.xml`** — Info icon.
- **`app/src/main/res/drawable/ic_language.xml`** — Language icon.
- **`app/src/main/res/drawable/ic_launcher_background.xml`** — Launcher background layer.
- **`app/src/main/res/drawable/ic_launcher_foreground.xml`** — Launcher foreground layer.
- **`app/src/main/res/drawable/ic_light_mode_filled.xml`** — Light-mode icon.
- **`app/src/main/res/drawable/ic_lyrics_filled.xml`** — Filled lyrics icon.
- **`app/src/main/res/drawable/ic_lyrics_outline.xml`** — Outline lyrics icon.
- **`app/src/main/res/drawable/ic_menu.xml`** — Menu icon.
- **`app/src/main/res/drawable/ic_mode_night_filled.xml`** — Night-mode icon.
- **`app/src/main/res/drawable/ic_more_horiz.xml`** — Horizontal more icon.
- **`app/src/main/res/drawable/ic_more_vert.xml`** — Vertical more icon.
- **`app/src/main/res/drawable/ic_mosich_isotype.xml`** — Mosich isotype vector drawable.
- **`app/src/main/res/drawable/ic_mosich_splash.xml`** — Splash isotype drawable.
- **`app/src/main/res/drawable/ic_music_note2.xml`** — Music-note icon variant.
- **`app/src/main/res/drawable/ic_music_note_filled.xml`** — Filled music-note icon.
- **`app/src/main/res/drawable/ic_music_note_outline.xml`** — Outline music-note icon.
- **`app/src/main/res/drawable/ic_notifications_filled.xml`** — Notifications icon.
- **`app/src/main/res/drawable/ic_pause_circle_filled.xml`** — Pause-circle icon.
- **`app/src/main/res/drawable/ic_pause_filled.xml`** — Pause icon.
- **`app/src/main/res/drawable/ic_play_arrow_filled.xml`** — Play-arrow icon.
- **`app/src/main/res/drawable/ic_play_circle_filled.xml`** — Play-circle icon.
- **`app/src/main/res/drawable/ic_playlist_play.xml`** — Playlist-play icon.
- **`app/src/main/res/drawable/ic_queue_music.xml`** — Queue-music icon.
- **`app/src/main/res/drawable/ic_radio_button_checked.xml`** — Checked radio-button icon.
- **`app/src/main/res/drawable/ic_radio_button_unchecked.xml`** — Unchecked radio-button icon.
- **`app/src/main/res/drawable/ic_repeat.xml`** — Repeat icon.
- **`app/src/main/res/drawable/ic_repeat_one.xml`** — Repeat-one icon.
- **`app/src/main/res/drawable/ic_search.xml`** — Search icon.
- **`app/src/main/res/drawable/ic_security.xml`** — Security icon.
- **`app/src/main/res/drawable/ic_settings_filled.xml`** — Settings icon.
- **`app/src/main/res/drawable/ic_shuffle.xml`** — Shuffle icon.
- **`app/src/main/res/drawable/ic_sort.xml`** — Sort icon.
- **`app/src/main/res/drawable/ic_sort_arrow.xml`** — Sort-arrow icon.
- **`app/src/main/res/drawable/ic_skip_next_filled.xml`** — Skip-next icon.
- **`app/src/main/res/drawable/ic_skip_previous_filled.xml`** — Skip-previous icon.
- **`app/src/main/res/drawable/ic_timer_filled.xml`** — Timer icon.
- **`app/src/main/res/drawable/media3_notification_small_icon.xml`** — Small icon used by Media3 notifications.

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

- **`app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`** — Adaptive launcher icon definition.
- **`app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`** — Adaptive round launcher icon definition.

### `app/src/main/res/values/`

- **`app/src/main/res/values/strings.xml`** — Default (Spanish) string resources.
- **`app/src/main/res/values/themes.xml`** — Default theme resources.

### `app/src/main/res/values-ar/`

- **`app/src/main/res/values-ar/strings.xml`** — Arabic string resources (RTL).

### `app/src/main/res/values-en/`

- **`app/src/main/res/values-en/strings.xml`** — English string resources.

### `app/src/main/res/values-v29/`

- **`app/src/main/res/values-v29/themes.xml`** — Theme resources for API 29+.

### `docs/architecture/`

- **`docs/architecture/FILES.md`** — This English repository structure inventory.
- **`docs/architecture/FILES-es.md`** — Spanish translation of this repository structure inventory.

### `gradle/`

- **`gradle/libs.versions.toml`** — Centralized dependency version catalog.
- **`gradle/wrapper/gradle-wrapper.jar`** — Gradle Wrapper binary.
- **`gradle/wrapper/gradle-wrapper.properties`** — Gradle Wrapper configuration (distribution URL and version).

### `third-party/` (top-level folders only)

Contents of `third-party/` are intentionally excluded from this inventory. The folder currently contains:

- `mpv-0.42.0/`
- `mpv-android/`
- `rubberband-4.0.0/`
