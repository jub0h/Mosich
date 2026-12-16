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
| `app/src/main/jniLibs/` | Prebuilt native shared libraries packaged for supported Android ABIs (`arm64-v8a`, `armeabi-v7a`). |
| `app/src/main/res/` | Android drawable, font, launcher, string and theme resources. |
| `gradle/` | Gradle Wrapper files and centralized dependency version catalog. |
| `docs/architecture/` | Repository structure inventory (this document and its Spanish translation). |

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

- **`app/build.gradle.kts`** — Application-module Gradle build script (dependencies, native packaging, Compose, Room, Media3, Hilt, etc.).
- **`app/proguard-rules.pro`** — Contains R8/ProGuard rules applied during optimized Android builds.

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
- **`app/src/main/jniLibs/arm64-v8a/libmpv.so`** — Bundled native shared library `libmpv.so` for the `arm64-v8a` ABI.
- **`app/src/main/jniLibs/arm64-v8a/libplayer.so`** — Bundled native shared library `libplayer.so` (project JNI bridge) for the `arm64-v8a` ABI.
- **`app/src/main/jniLibs/arm64-v8a/libswresample.so`** — Bundled native shared library `libswresample.so` for the `arm64-v8a` ABI.
- **`app/src/main/jniLibs/arm64-v8a/libswscale.so`** — Bundled native shared library `libswscale.so` for the `arm64-v8a` ABI.

### `app/src/main/jniLibs/armeabi-v7a/`

- **`app/src/main/jniLibs/armeabi-v7a/libavcodec.so`** — Bundled native shared library `libavcodec.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libavdevice.so`** — Bundled native shared library `libavdevice.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libavfilter.so`** — Bundled native shared library `libavfilter.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libavformat.so`** — Bundled native shared library `libavformat.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libavutil.so`** — Bundled native shared library `libavutil.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libc++_shared.so`** — Bundled native shared library `libc++_shared.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libmpv.so`** — Bundled native shared library `libmpv.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libplayer.so`** — Bundled native shared library `libplayer.so` (project JNI bridge) for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libswresample.so`** — Bundled native shared library `libswresample.so` for the `armeabi-v7a` ABI.
- **`app/src/main/jniLibs/armeabi-v7a/libswscale.so`** — Bundled native shared library `libswscale.so` for the `armeabi-v7a` ABI.

### `app/src/main/kotlin/com/mosich/player/`

- **`app/src/main/kotlin/com/mosich/player/MosichApp.kt`** — Application class: Hilt entry point, locale bootstrap and application-scoped initialization.

### `app/src/main/kotlin/com/mosich/player/core/data/remote/`

- **`app/src/main/kotlin/com/mosich/player/core/data/remote/DeezerClient.kt`** — Lightweight HTTP client for Deezer public API lookups used by artist image resolution.

### `app/src/main/kotlin/com/mosich/player/core/data/repository/`

- **`app/src/main/kotlin/com/mosich/player/core/data/repository/ArtistImageRepository.kt`** — Resolves and caches artist images (local covers and remote Deezer fallback).
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/AudioRepository.kt`** — Indexes the device music library from MediaStore, observes content changes and exposes reactive song Flows; applies the 5-second minimum duration gate.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/CoverRepository.kt`** — Loads and caches embedded/album artwork for tracks and albums.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/PlaybackHistoryRepository.kt`** — Records playback events and exposes aggregate statistics, top artists/tracks and recent songs as reactive Flows. Treats play statistics as user data preserved across versions.
- **`app/src/main/kotlin/com/mosich/player/core/data/repository/PlaylistRepository.kt`** — Manages user playlists (CRUD, membership, ordering) through `PlaylistDao`/`SongDao` and exposes a reactive Flow of domain `Playlist` models. Treats playlists as user data.

### `app/src/main/kotlin/com/mosich/player/core/database/`

- **`app/src/main/kotlin/com/mosich/player/core/database/AppDatabase.kt`** — Room database definition (version 1 baseline). Documents the two-stage schema policy: pre-release schema changes are folded into version 1; post-release changes must ship real Migrations to preserve user data.

### `app/src/main/kotlin/com/mosich/player/core/database/dao/`

- **`app/src/main/kotlin/com/mosich/player/core/database/dao/ArtistDao.kt`** — Data-access object for artist entities.
- **`app/src/main/kotlin/com/mosich/player/core/database/dao/PlayStatsDao.kt`** — Data-access object for play statistics and aggregate queries.
- **`app/src/main/kotlin/com/mosich/player/core/database/dao/PlaylistDao.kt`** — Data-access object for playlists and playlist–song membership.
- **`app/src/main/kotlin/com/mosich/player/core/database/dao/SongDao.kt`** — Data-access object for song entities.

### `app/src/main/kotlin/com/mosich/player/core/database/entity/`

- **`app/src/main/kotlin/com/mosich/player/core/database/entity/ArtistEntity.kt`** — Room entity for artists.
- **`app/src/main/kotlin/com/mosich/player/core/database/entity/PlayStatsEntity.kt`** — Room entity for per-track play statistics.
- **`app/src/main/kotlin/com/mosich/player/core/database/entity/PlaylistEntity.kt`** — Room entity for user playlists.
- **`app/src/main/kotlin/com/mosich/player/core/database/entity/PlaylistSongEntity.kt`** — Room entity for playlist–song membership and ordering.
- **`app/src/main/kotlin/com/mosich/player/core/database/entity/SongEntity.kt`** — Room entity for indexed songs (MediaStore metadata and local tags).

`app/src/main/kotlin/com/mosich/player/core/datastore/`
`app/src/main/kotlin/com/mosich/player/core/datastore/AppPreferences.kt` — DataStore-backed preferences (onboarding completion, confirmed theme mode, locale, last scan timestamp, tempo, pitch, vinyl mode, audio-processing engine, track sort criterion and direction). Exposes reactive Flows, suspend setters and blocking reads used only at Activity startup.

### `app/src/main/kotlin/com/mosich/player/core/designsystem/`

- **`app/src/main/kotlin/com/mosich/player/core/designsystem/EdgeToEdge.kt`** — Edge-to-edge window configuration helpers.

### `app/src/main/kotlin/com/mosich/player/core/designsystem/components/`

- **`app/src/main/kotlin/com/mosich/player/core/designsystem/components/PlaylistRow.kt`** — Shared playlist row composable.
- **`app/src/main/kotlin/com/mosich/player/core/designsystem/components/TrackRow.kt`** — Shared track row composable.

### `app/src/main/kotlin/com/mosich/player/core/designsystem/theme/`

`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/AppHost.kt` — Application host composable that wraps activity content, providing layout direction (RTL/LTR), language-aware typography, the palette of the active `ThemeMode`, system bar icon appearance that follows that theme, and delegation of the circular theme reveal to `ThemeSwitcherHost`.
`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Color.kt` — Hex values of the three semantic palettes: `LightMosichColors`, `DarkMosichColors` and `NightMosichColors`. Values only; token meaning is documented in `MosichColors.kt`.
`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/MosichColors.kt` — Semantic color token contract (layers, borders, icons, text, actions, states, controls, status families), `LocalMosichColors` and the `MosichTheme.colors` accessor.
`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Theme.kt` — Material 3 theme definition. Maps the tokens of the selected `ThemeMode` onto a light or dark Material scheme, and provides `LocalThemeMode` and `LocalAppFontFamily`.
`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/ThemeMode.kt` — Enum of the three theme modes (LIGHT, DARK, NIGHT) with the cycle order anchored to the system theme. Its value names are the DataStore storage keys.
`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/ThemeSwitcher.kt` — Circular theme reveal: `ThemeSwitcherHost` (two themed layers clipped by a growing circle, single 500 ms linear clock, commit only on completion), `ThemeToggleButton` with the synchronized icon spin, and the `LocalThemeSwitch` / `LocalThemeSwitchState` locals.
`app/src/main/kotlin/com/mosich/player/core/designsystem/theme/Type.kt` — Typography definitions (IBM Plex Sans / Arabic).

### `app/src/main/kotlin/com/mosich/player/core/locale/`

- **`app/src/main/kotlin/com/mosich/player/core/locale/LocaleEntryPoint.kt`** — Early locale application entry point used before the full application graph is available.
- **`app/src/main/kotlin/com/mosich/player/core/locale/LocaleManager.kt`** — Manages the active application locale and layout direction.

### `app/src/main/kotlin/com/mosich/player/core/model/`

- **`app/src/main/kotlin/com/mosich/player/core/model/Album.kt`** — Domain model for an album.
- **`app/src/main/kotlin/com/mosich/player/core/model/Playlist.kt`** — Domain model for a user playlist (including ordered membership).
- **`app/src/main/kotlin/com/mosich/player/core/model/Song.kt`** — Domain model for a library track.
- **`app/src/main/kotlin/com/mosich/player/core/model/TrackSort.kt`** — Sort criteria (`SortCriterion`) and direction used by the tracks list; persisted through preferences without coupling core to the feature layer.

### `app/src/main/kotlin/com/mosich/player/core/permissions/`

- **`app/src/main/kotlin/com/mosich/player/core/permissions/PermissionHandler.kt`** — Helpers for requesting and observing media/storage permissions required by library indexing.

### `app/src/main/kotlin/com/mosich/player/core/playback/`

- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingEngine.kt`** — Enum of selectable audio-processing engines (`SCALETEMPO2`, `RUBBERBAND_R3`).
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingSheet.kt`** — Bottom-sheet UI for tempo, pitch, vinyl mode and engine selection.
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingStatus.kt`** — Runtime status of the selected processing engine (availability / fallback).
- **`app/src/main/kotlin/com/mosich/player/core/playback/AudioProcessingViewModel.kt`** — ViewModel that binds preferences and engine status to the audio-processing UI.

### `app/src/main/kotlin/com/mosich/player/core/util/`

- **`app/src/main/kotlin/com/mosich/player/core/util/FileDescriptorHelper.kt`** — Helpers for obtaining file descriptors / content URIs suitable for the native playback path.

### `app/src/main/kotlin/com/mosich/player/di/`

- **`app/src/main/kotlin/com/mosich/player/di/DatabaseModule.kt`** — Hilt module that provides the Room `AppDatabase` instance (everything else uses constructor injection).

### `app/src/main/kotlin/com/mosich/player/feature/main/`

`app/src/main/kotlin/com/mosich/player/feature/main/MainActivity.kt` — Main activity hosting the Compose navigation shell after onboarding.
`app/src/main/kotlin/com/mosich/player/feature/main/MainScreen.kt` — Root composable for the main tabbed shell (home, tracks, albums, artists, playlists) and the unified bottom surface. Owns the mini player presence animation (250 ms, clip + opacity, navigation never compressed), the shared cover layer with its presence fade, the tab content padding derived from the same value, and the wiring of the Now Playing transition.
`app/src/main/kotlin/com/mosich/player/feature/main/NavTab.kt` — Enumeration of the primary bottom-navigation tabs.

### `app/src/main/kotlin/com/mosich/player/feature/main/components/`

- **`app/src/main/kotlin/com/mosich/player/feature/main/components/BottomNavigationPanel.kt`** — Bottom navigation panel composable.

### `app/src/main/kotlin/com/mosich/player/feature/onboarding/`

`app/src/main/kotlin/com/mosich/player/feature/onboarding/LoadingScreen.kt` — Loading / library-scan screen shown during first-run indexing.
`app/src/main/kotlin/com/mosich/player/feature/onboarding/LoadingViewModel.kt` — ViewModel driving the loading / indexing progress UI.
`app/src/main/kotlin/com/mosich/player/feature/onboarding/OnboardingActivity.kt` — Activity that hosts the welcome / setup / loading flow before the main shell.
`app/src/main/kotlin/com/mosich/player/feature/onboarding/SetupScreen.kt` — Setup screen for permissions and initial preferences. Hosts the theme selector (`ThemeToggleButton`) at the top end, sharing the back arrow's scroll fade and visibility gate. The screen itself is transparent; the backdrop paints the background.
`app/src/main/kotlin/com/mosich/player/feature/onboarding/SetupViewModel.kt` — ViewModel for the setup screen.
`app/src/main/kotlin/com/mosich/player/feature/onboarding/WelcomeScreen.kt` — Welcome / branding screen of the onboarding flow.

### `app/src/main/kotlin/com/mosich/player/feature/onboarding/components/`

`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/CapsuleButton.kt` — Capsule-shaped primary button used in onboarding.
`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/OnboardingBackdrop.kt` — Decorative animated typography backdrop, plus `BackdropClock` and `rememberBackdropClock()`. The clock is hoisted above the theme host so both theme-reveal layers draw the same frame with a single frame loop.
`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/SetupCard.kt` — Card component used on the setup screen.
`app/src/main/kotlin/com/mosich/player/feature/onboarding/components/TypewriterText.kt` — Typewriter-style animated text composable.

### `app/src/main/kotlin/com/mosich/player/feature/onboarding/state/`

- **`app/src/main/kotlin/com/mosich/player/feature/onboarding/state/OnboardingPhase.kt`** — Sealed / enum representation of onboarding phases.

### `app/src/main/kotlin/com/mosich/player/feature/playback/`

- **`app/src/main/kotlin/com/mosich/player/feature/playback/PlaybackController.kt`** — High-level playback controller used by the UI layer to issue play/pause/seek/queue commands.
- **`app/src/main/kotlin/com/mosich/player/feature/playback/SongMediaItems.kt`** — Helpers that map domain `Song` models to Media3 `MediaItem`s.

### `app/src/main/kotlin/com/mosich/player/feature/playback/engine/`

- **`app/src/main/kotlin/com/mosich/player/feature/playback/engine/MpvPlayerAdapter.kt`** — Adapts the libmpv JNI surface to the Media3 `Player` contract (tempo, pitch, vinyl mode, Rubber Band engine selection).

### `app/src/main/kotlin/com/mosich/player/feature/playback/service/`

- **`app/src/main/kotlin/com/mosich/player/feature/playback/service/PlaybackService.kt`** — Media3 media-library service / session that owns the player, handles media buttons, notifications and coordination with `AppPreferences`.

### `app/src/main/kotlin/com/mosich/player/feature/playback/ui/`

`app/src/main/kotlin/com/mosich/player/feature/playback/ui/MiniPlayer.kt` — Compact mini-player bar shown above the bottom navigation. Title and artist use the Medium weight to match `TrackRow`; transport buttons give a two-phase press bounce on the glyph only, keeping their 44dp touch area unchanged. Sized and revealed by `MainScreen`; owns no gestures.
`app/src/main/kotlin/com/mosich/player/feature/playback/ui/NowPlayingScreen.kt` — Full-screen now-playing UI: handle, shared cover slot, the title/artist row, the expanding seekbar, the transport controls and the secondary-actions capsule. Hosts `NowPlayingTopZone` and the invisible `NowPlayingCoverSlotProbe` used to measure the shared cover destination.
`app/src/main/kotlin/com/mosich/player/feature/playback/ui/NowPlayingTitleRow.kt` — Now-playing title/artist row with two translucent circular info actions (favorite, more). Owns the Compose `basicMarquee` title scroll, its trailing-edge fade and the circular button component. The marquee runs only on the real expanded screen, never in the cover probe.
`app/src/main/kotlin/com/mosich/player/feature/playback/ui/NowPlayingActionsPill.kt` — Solid surface capsule toolbar with the Now Playing secondary actions (edit-audio, lyrics, favorite, queue). Decoration hairline, fully rounded, centered above the gesture bar; each glyph uses the mini player's two-phase press bounce with a 44dp touch target.
`app/src/main/kotlin/com/mosich/player/feature/playback/ui/NowPlayingTransitionController.kt` — Coordinates the transition between mini-player and full now-playing screen.
`app/src/main/kotlin/com/mosich/player/feature/playback/ui/PlayerViewModel.kt` — ViewModel backing the now-playing and mini-player UI.

### `app/src/main/kotlin/com/mosich/player/feature/search/`

- **`app/src/main/kotlin/com/mosich/player/feature/search/SearchScreen.kt`** — Search UI across the local library.
- **`app/src/main/kotlin/com/mosich/player/feature/search/SearchViewModel.kt`** — ViewModel for local library search.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/albums/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumDetailScreen.kt`** — Album detail screen (artwork, track list, play actions).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumsScreen.kt`** — Albums tab grid/list.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/AlbumsViewModel.kt`** — ViewModel for the albums tab and album detail.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumCard.kt`** — Album card composable for the albums grid.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumDetailTopBar.kt`** — Top bar for the album detail screen.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumDetailTrackRow.kt`** — Track row used inside album detail.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/albums/components/AlbumHeroCard.kt`** — Large hero card for album artwork on the detail screen.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/artists/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/ArtistsScreen.kt`** — Artists tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/ArtistsViewModel.kt`** — ViewModel for the artists tab.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/artists/components/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/artists/components/ArtistCircle.kt`** — Circular artist avatar / tile composable.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/home/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/HomeScreen.kt`** — Home tab (hero carousel, recent, stats, resume, shuffle-all).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/HomeViewModel.kt`** — ViewModel for the home tab.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeAlbumCard.kt`** — Album card used on the home tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeArtistCard.kt`** — Artist card used on the home tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeBrandHeader.kt`** — Branding header on the home tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroBlurBands.kt`** — Blur-band decorative layers for the home hero.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroCarousel.kt`** — Hero carousel composable.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroPage.kt`** — Single page of the home hero carousel.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroScrollEfect.kt`** — Scroll-driven visual effect for the home hero (filename spelling as committed).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeHeroWipe.kt`** — Wipe transition effect for the home hero.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeRecentTrackRow.kt`** — Recent-track row on the home tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeSectionHeader.kt`** — Section header used across home sections.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/HomeTrackCard.kt`** — Track card used on the home tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/PlaylistCard.kt`** — Playlist card used on the home tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/ResumeCard.kt`** — “Resume listening” card.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/ShuffleAllButton.kt`** — Shuffle-all control on the home tab.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/components/StatsPanel.kt`** — Listening statistics panel.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/home/model/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/home/model/HeroHeroItem.kt`** — Model for an item shown in the home hero carousel.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/PlaylistScreen.kt`** — Playlists tab and playlist detail UI.
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/playlist/PlaylistViewModel.kt`** — ViewModel for playlist listing and detail.

### `app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/TracksScreen.kt`** — Tracks tab (sortable library list).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/TracksViewModel.kt`** — ViewModel for the tracks tab (sorting, filtering, playback actions).

### `app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/components/`

- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/components/TracksHeader.kt`** — Header for the tracks list (count, sort trigger).
- **`app/src/main/kotlin/com/mosich/player/feature/tabs/tracks/components/TracksSortMenu.kt`** — Sort menu / popover for the tracks list.

### `app/src/main/kotlin/is/xyz/mpv/`

- **`app/src/main/kotlin/is/xyz/mpv/MPVLib.kt`** — Kotlin-facing JNI API for libmpv (commands, properties, event and log observers).

### `app/src/main/res/drawable/`

Vector drawables used throughout the UI (navigation icons, playback controls, branding marks, system-status indicators and list affordances). Notable entries include `ic_mosich_isotype.xml`, `ic_mosich_splash.xml`, `ic_app_logo.xml`, `ic_launcher_foreground.xml`, `ic_launcher_background.xml` and the full set of filled/outline control icons.

### `app/src/main/res/drawable-night/`

- **`app/src/main/res/drawable-night/ic_mosich_splash.xml`** — Night-qualified splash isotype drawable.

### `app/src/main/res/font/`

IBM Plex Sans (Latin) and IBM Plex Sans Arabic font families used by the design system:

- `ibmplexsans_regular.otf`, `ibmplexsans_regular_italic.otf`
- `ibmplexsans_medium.otf`, `ibmplexsans_medium_italic.otf`
- `ibmplexsans_semibold.otf`, `ibmplexsans_semibold_italic.otf`
- `ibmplexsans_bold.otf`, `ibmplexsans_bold_italic.otf`
- `ibmplexsans_text.otf`, `ibmplexsans_text_italic.otf`
- `ibmplexsansarabic_regular.otf`, `ibmplexsansarabic_medium.otf`, `ibmplexsansarabic_semibold.otf`, `ibmplexsansarabic_bold.otf`, `ibmplexsansarabic_text.otf`

### `app/src/main/res/mipmap-anydpi-v26/`

- **`app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`** — Adaptive launcher icon definition.
- **`app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`** — Adaptive round launcher icon definition.

### `app/src/main/res/values/`

- **`app/src/main/res/values/strings.xml`** — Default string resources.
- **`app/src/main/res/values/themes.xml`** — Application theme resources.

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
