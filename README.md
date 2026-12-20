# KazisTube — by KazisMods

Native Android direct media & file downloader, Chromium-powered web browser, download manager, and local file vault built with Kotlin, Jetpack Compose, Material 3, Room (SQLite), OkHttp, and Android System WebView.

## Key Features

- **Home Dashboard:** URL input with Paste/Analyze/Clear, real live download metrics, quick Chromium Browser launcher, storage overview, recent downloads, and supported format guide.
- **Chromium-Powered Web Browser:** Genuine multi-tab `WebView` with Google Search omnibox, Back/Forward/Refresh/Stop/Home, bookmarks, SQLite browsing history, desktop site toggle, copy/share/external open, safe download confirmation prompt, strict SSL/TLS certificate validation (never bypassed), and zero JavaScript bridges.
- **URL Analyzer Engine:** Inspects HTTP/HTTPS headers (`HEAD` with `Range: bytes=0-0` fallback), tracks redirects, detects `Content-Disposition` filenames, MIME types, `Content-Length`, and `Accept-Ranges` resume capability. Identifies HTML pages cleanly instead of pretending they are direct media files.
- **Download Manager:** Real OkHttp streaming engine with chunked disk writes, pause/resume (via HTTP Range when supported), cancel, retry, configurable concurrency (1–5), Wi-Fi only mode, storage space checks (`StatFs`), auto-retry, duplicate detection, restart recovery, and Android 14+ compliant `dataSync` foreground service notifications.
- **Local File Manager:** Scoped-storage file vault with Videos/Audio/Docs/Other categories, search, sort (Date/Name/Size), playback/open and sharing via `FileProvider` content URIs, safe path-traversal-checked rename/delete, details view, and optional `MediaStore.Downloads` export on Android 10+.
- **Settings & Localization:** Dark (default), Light, and System themes, full **English** and **বাংলা (Bangla)** switching without losing data, modular provider registry (`DirectHttpProvider`, `OfficialApiProvider`, `FuturePrivateApiProvider`), and architecture-ready private HTTPS backend config with no hardcoded secrets.

## Requirements

- Android Studio (latest stable compatible with AGP 9.1.1)
- JDK 11+
- Minimum SDK: API 24 (Android 7.0)
- Compile/Target SDK: API 37

## Project Structure

```
app/src/main/java/com/example/
├── KazisTubeApp.kt          # Dependency container (DB, OkHttp, analyzer, engine)
├── MainActivity.kt          # Edge-to-edge host, 5-tab navigation, splash, intents
├── analyzer/                # UrlAnalyzerEngine
├── database/                # Room SQLite entities, DAOs, database, repository
├── downloader/              # Multi-threaded OkHttp DownloadEngine
├── models/                  # Domain models & settings state
├── notifications/           # Localized progress/completion/failure notifications
├── providers/               # DirectHttp, OfficialApi, FuturePrivateApi + BackendApiClient
├── services/                # Android 14+ dataSync DownloadForegroundService
├── storage/                 # Scoped-storage LocalStorageManager & FileProvider helper
├── ui/
│   ├── components/          # Splash overlay, dialogs, gradient buttons, cards
│   ├── i18n/                # English & Bangla string tables
│   ├── screens/             # Home, Browser, Downloads, Files, Settings
│   └── theme/               # Dark/Light M3 colors, custom bundled fonts, shapes
├── utils/                   # FormatUtils, NetworkUtils
└── viewmodel/               # MainViewModel
```

## Build & Install

```bash
./gradlew assembleDebug
```

Run unit tests:

```bash
./gradlew :app:testDebugUnitTest
```

## Adding Future Providers & Private Backend

1. Implement `MediaSourceProvider` in `com.example.providers`.
2. Register the new provider inside `KazisTubeApp.kt`'s `ProviderRegistry`.
3. For a future private KazisMods HTTPS backend, configure the base URL and API version in **Settings → Future Private Backend** (all secrets remain server-side; never embed permanent API keys inside the APK).

## Customization & Branding

- App name: `app/src/main/res/values/strings.xml` and `app/src/main/res/values-bn/strings.xml`
- Theme colors: `app/src/main/java/com/example/ui/theme/Color.kt`
- Adaptive launcher icons: `app/src/main/res/drawable/ic_launcher_*.xml` and `app/src/main/res/mipmap-*/`
- Note: KazisTube v1.0 works completely offline/direct with zero paid API keys, cloud billing, or mandatory login.
