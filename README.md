# CineVault — Native Android Streaming App

**CineVault** is a **native Android application built with Kotlin, Jetpack Compose, Material 3, and Gradle** (not a Flutter/Dart project, so there is intentionally no `pubspec.yaml` and you should **not** run `flutter build apk`).

Instead, you can build the `.apk` directly with **Gradle**, **Android Studio**, **AI Studio's APK/AAB export**, or the included **GitHub Actions workflow**.

---

## Included Features
- **TMDb Catalog & Metadata**: Trending, Popular, Top-Rated, Genre discovery, Multi/Movie/TV Series search, Cast, Trailers, Seasons, and Episode lists.
- **8 Configurable Streaming Providers**: `VidLink`, `VidFast`, `VidCore`, `Embed.su`, `AutoEmbed`, `2Embed`, `MoviesAPI`, and `SmashyStream` (defined in `app/src/main/java/com/example/config/StreamProviders.kt`) with fast Server Switcher and automatic failover on errors or slow responses.
- **AdShield & Redirect Guard**: Blocks ad domains, popups, and off-site redirects while preserving active provider playback (`AdBlockerEngine.kt`).
- **Cinema Player Controls**:
  - Portrait 16:9 video frame with controls safely positioned above the Android navigation bar (`WindowInsets` + SafeArea spacing).
  - Landscape immersive fullscreen toggle (`SCREEN_ORIENTATION_SENSOR_LANDSCAPE` + sticky system bars).
  - Screen Wakelock (`FLAG_KEEP_SCREEN_ON`) during active playback; automatically released on pause/background/exit.
  - Quick Seek (`-10s`, `+10s`, customizable Skip Intro `+85s`) and Next Episode button.
  - **Continue Watching / Resume** persisted locally (`WatchProgressStore`) and synced to Cloud Firestore with Google Sign-In.
  - **Streaming Quality Selector** (`Auto`, `480p`, `720p`, `1080p`) with live network speed & latency adaptation (`NetworkQualityMonitor.kt`).

---

## Option 1: Build & Download APK via GitHub Actions (Recommended)
1. Push this repository to GitHub (`.github/workflows/build-apk.yml` is already included).
2. In your GitHub repo, go to **Settings → Secrets and variables → Actions → New repository secret**:
   - Name: `TMDB_API_KEY`
   - Value: your TMDb API key
   - *(Optional for signed release APKs)*: `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`
3. Open the **Actions** tab, select **Build Android APK** (triggers automatically on push to `main`/`master` or manually via **Run workflow**).
4. Download **`cinevault-debug-apk`** from the workflow run's **Artifacts** section and install `app-debug.apk` on your Android device.

---

## Option 2: Build APK Locally (CLI or Android Studio)

### Prerequisites
- JDK 17+
- Android SDK (API 36) / Android Studio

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
- `app/src/main/java/com/example/config/StreamProviders.kt` — Central multi-provider streaming endpoints (`VidLink`, `VidFast`, `VidCore`, `Embed.su`, `AutoEmbed`, `2Embed`, `MoviesAPI`, `SmashyStream`)
- `app/src/main/java/com/example/config/TmdbConfig.kt` — TMDb endpoints & `BuildConfig.TMDB_API_KEY` binding
- `app/src/main/java/com/example/screens/PlayerScreen.kt` — WebView cinema player, fullscreen/orientation, wakelock, resume, and controls
- `app/src/main/java/com/example/services/AdBlockerEngine.kt` — Ad & redirect guard + JS seek/quality hooks
- `app/src/main/java/com/example/services/NetworkQualityMonitor.kt` — Connectivity & bandwidth/latency quality advisor
- `.github/workflows/build-apk.yml` — Automated GitHub Actions APK build workflow
