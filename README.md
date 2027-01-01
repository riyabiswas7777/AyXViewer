# AyX Viewer (v1.0)

Native Android multi-source short-video viewer built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room Database**, **DataStore Preferences**, **Navigation Compose**, **Coil**, **Android WebView**, and **Media3 ExoPlayer**.

## Design & Palette
- Pure AMOLED Black: `#000000`
- Secondary Background: `#111111`
- Cards: `#191919`
- Primary Accent: `#FF315B`
- Primary Text: `#FFFFFF`
- Secondary Text: `#999999`

## Architecture
- `data/models/` — `VideoSource`, `LikedVideoEntity`, `BrowsingHistoryEntity`, `DownloadEntity`, `ViewerSettings`
- `data/database/` — `AyXDatabase` (Room v1), `LikedVideoDao`, `HistoryDao`, `DownloadDao`
- `data/repository/` — `SourceRepository` (14 centralized HTTPS sources), `LikedRepository`, `HistoryRepository`, `DownloadRepository` (`DownloadManager`), `SettingsRepository` (DataStore)
- `security/` — `UrlValidator` (HTTPS normalization, strict scheme filtering, safe filenames)
- `player/` — `PlayerController`, `NativePlayer` (Media3 ExoPlayer for direct `.mp4`/`.m3u8`/`.webm`), `WebViewPlayer` (hardened reusable WebView w/ Safe Browsing, zero bypass injection)
- `navigation/` — 5-tab AMOLED bottom bar (`Home`, `Liked`, `Downloads`, `Sources`, `Settings`)
- `ui/` — `MainViewModel`, `AgeGateScreen`, `AmoledBottomBar`, `VideoControls`, `SearchDialog`, `HomeScreen`, `LikedScreen`, `DownloadsScreen`, `SourcesScreen`, `SettingsScreen`

## Included Sources (14)
1. `https://tik.porn/`
2. `https://www.xxxfollow.com/`
3. `https://nuditok.com/`
4. `https://www.xfree.com/`
5. `https://porntok.io/`
6. `https://xxxtik.com/`
7. `https://fikfap.com/`
8. `https://fyptt.to/`
9. `https://ogfap.com/`
10. `https://pin.porn/`
11. `https://www.shorts.xxx/`
12. `https://reddxxx.com/`
13. `https://onlyscroll.com/`
14. `https://reelsmunkey.com/`

## Security & Policy Notes
- 18+ age verification screen before accessing sources (can be reset in `Settings → Privacy`).
- WebView Safe Browsing enabled via both manifest metadata and `WebSettingsCompat`.
- `usesCleartextTraffic="false"` and HTTPS URL upgrade/validation in `UrlValidator`.
- Zero `addJavascriptInterface`, zero file/content URI access, zero mixed content, zero script injection to bypass paywalls, access controls, or advertising.
- Third-party cookies disabled by default (configurable in `Settings → Privacy`).
- Downloads run through Android `DownloadManager` into app-specific external Downloads storage, triggered only by permitted website download links or explicit direct HTTPS URLs.
- All Likes, history, and preferences stay local on-device.

## Build in Android Studio
1. Extract `AyXViewer-1.0.zip`.
2. Open the `AyXViewer/` folder in **Android Studio** (JDK 17, Android SDK 34).
3. Run **Gradle Sync** (Gradle 8.7 / AGP 8.4.2 / Kotlin 1.9.24 / KSP 1.9.24-1.0.20 / Compose BOM 2024.09.00).
4. Run **Build → Build Bundle(s) / APK(s) → Build APK(s)** or `./gradlew assembleDebug`.
5. Run on an Android 7.0+ (`minSdk 24`) device or emulator to test launch, navigation, Like/Unlike persistence, WebView/Media3 playback lifecycle, rotation, and network error handling.

## Verification Note
This project was authored and statically audited (XML parsing, Kotlin brace/import/package verification, resource references, and full file completeness) on an Android ARM64 environment without `java`/`gradle`/`android-sdk` installed, so live Gradle sync, APK compilation, and emulator/device runtime tests must be executed in Android Studio or CI.
