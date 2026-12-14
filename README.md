# CineVault — Native Android Streaming App

**CineVault** is a **native Android application built with Kotlin, Jetpack Compose, Material 3, and Gradle** (not a Flutter/Dart project, so there is intentionally no `pubspec.yaml` and you should **not** run `flutter build apk`).

Instead, you can build the `.apk` directly with **Gradle**, **Android Studio**, **AI Studio's APK/AAB export**, or the included **GitHub Actions workflow**.

---

## Included Features
- **TMDb Catalog & Metadata**: Trending, Popular, Top-Rated, Genre discovery, Multi/Movie/TV Series search, Cast, Trailers, Seasons, and Episode lists.
- **4 Configurable Streaming Providers**: `VidLink`, `VidFast`, `VidCore`, and `CineSrc` (defined in `app/src/main/java/com/example/config/StreamProviders.kt`) with fast Server Switcher and automatic failover on errors or slow responses.
- **AdShield & Redirect Guard**: Blocks ad domains, popups, and off-site redirects while preserving active provider playback (`AdBlockerEngine.kt`).
- **Cinema Player Controls**:
  - Portrait 16:9 video frame with controls safely positioned above the Android navigation bar (`WindowInsets` + SafeArea spacing).
  - Landscape immersive fullscreen toggle (`SCREEN_ORIENTATION_SENSOR_LANDSCAPE` + sticky system bars).
  - Screen Wakelock (`FLAG_KEEP_SCREEN_ON`) during active playback; automatically released on pause/background/exit.
  - Quick Seek (`-10s`, `+10s`, customizable Skip Intro `+85s`) and Next Episode button.
  - **Continue Watching / Resume** persisted locally (`WatchProgressStore`) and synced to Cloud Firestore with Google Sign-In.
  - **Streaming Quality Selector** (`Auto`, `480p`, `720p`, `1080p`) with live network speed & latency adaptation (`NetworkQualityMonitor.kt`).
- **Offline Download Manager & Media3 Player**:
  - Download movies and TV episodes from `VidLink`, `VidFast`, `VidCore`, or `CineSrc` in `Auto`, `1080p`, `720p`, or `480p`.
  - Foreground notification support (`DownloadForegroundService`), live progress (`0%–100%`, `MB / MB`), Pause/Resume (with HTTP `Range` & HLS segment tracking), Cancel, Retry, and Delete confirmation.
  - Dedicated **Downloads** tab organizing completed movies and TV episodes by Show -> Season for zero-internet offline playback via Media3 ExoPlayer.

---

## Option 1: Build & Download Release APK via GitHub Actions (Recommended)
1. Push this repository to GitHub (`.github/workflows/build-apk.yml` is already included).
2. In your GitHub repo, go to **Settings → Secrets and variables → Actions → New repository secret**:
   - Name: `TMDB_API_KEY`
   - Value: your TMDb API key
   - `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` for the persistent release signing key (base64-encoded keystore; its key alias must be `upload`). These are required so releases install and update consistently.
3. Every push to `main`/`master`, version tag push (`v1.0.2`), or manual **Actions → Build & Release Android APK → Run workflow** runs unit tests and automatically builds `CineVault.v<version>.apk`, `CineVault-release.apk`, and `CineVault-debug.apk`.
4. Download **`CineVault.v1.0.2.apk`** or **`CineVault-release.apk`** directly from your repo's **Releases** page (or from the workflow run's **Artifacts** tab) and install it on your Android device. (Ensure **Settings → Actions → General → Workflow permissions** is set to **Read and write permissions** so the release step can publish APKs.) Releases require both TMDb and persistent signing secrets; pull requests use the example environment and do not publish.

---

## Option 2: Build APK Locally (CLI or Android Studio)

### Prerequisites
- JDK 21+
- Android SDK (API 36.1 / `platforms;android-36.1`, `build-tools;36.0.0`) / Android Studio

### Steps
1. **Restore the debug signing keystore** (required once after cloning from GitHub):
   ```bash
   # macOS / Linux / Git Bash
   base64 -d debug.keystore.base64 > debug.keystore
   ```
   On Windows PowerShell:
   ```powershell
   [IO.File]::WriteAllBytes("debug.keystore", [Convert]::FromBase64String((Get-Content -Raw "debug.keystore.base64")))
   ```
2. **Create `.env`** from `.env.example` in the project root and set your TMDb API key:
   ```env
   TMDB_API_KEY=your_tmdb_api_key_here
   ```
3. **Build the APK** using Gradle:
   ```bash
   chmod +x gradlew
   ./gradlew assembleDebug
   ```
   The compiled APK will be generated at:
   ```text
   app/build/outputs/apk/debug/app-debug.apk
   ```
   *(Or open the project root in **Android Studio** and select **Build → Build Bundle(s) / APK(s) → Build APK(s)**.)*

---

## Option 3: Build Directly in Google AI Studio
- Add `TMDB_API_KEY` in the **Secrets** panel in AI Studio.
- Use the **Generate APK / AAB** option in AI Studio's menu to download an installable APK directly.

---

## Key Project Paths
- `app/build.gradle.kts` & `gradle/libs.versions.toml` — Android Gradle & dependency configuration
- `app/src/main/AndroidManifest.xml` — App permissions (`INTERNET`, `ACCESS_NETWORK_STATE`) and activity config
- `app/src/main/java/com/example/config/StreamProviders.kt` — Central multi-provider streaming endpoints (`VidLink`, `VidFast`, `VidCore`, `CineSrc`)
- `app/src/main/java/com/example/config/TmdbConfig.kt` — TMDb endpoints & `BuildConfig.TMDB_API_KEY` binding
- `app/src/main/java/com/example/screens/PlayerScreen.kt` — WebView cinema player, stream capture, fullscreen/orientation, wakelock, resume, and controls
- `app/src/main/java/com/example/screens/DownloadsScreen.kt` & `OfflinePlayerScreen.kt` — Offline Download Manager & Media3 ExoPlayer
- `app/src/main/java/com/example/services/DownloadEngine.kt` & `StreamSniffer.kt` — MP4/HLS download engine, pause/resume, and stream URL sniffer
- `app/src/main/java/com/example/services/AdBlockerEngine.kt` — Ad & redirect guard + JS seek/quality hooks
- `app/src/main/java/com/example/services/NetworkQualityMonitor.kt` — Connectivity & bandwidth/latency quality advisor
- `.github/workflows/build-apk.yml` — Automated GitHub Actions APK build workflow
