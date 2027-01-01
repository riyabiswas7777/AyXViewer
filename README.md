# AyX Viewer (v1.0) — Native Media3 Rebuild

Production-ready native Android short-video application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Media3 ExoPlayer**, **Room Database (5 tables)**, **DataStore Preferences**, **Navigation Compose**, and **Coil**.

**Zero WebView.** No embedded website pages, headers, banners, menus, or scripts.

## Architecture
- `data/models/`
  - `VideoIdGenerator` — permanent deterministic ID (`sourceId` + SHA-256 of canonical HTTPS original URL)
  - `VideoMetadataEntity` (`video_metadata` table)
  - `LikedVideo` (`liked_videos` table: `videoId`, `sourceId`, `originalUrl`, `mediaUrl`, `thumbnailUrl`, `title`, `likedAt`)
  - `DownloadEntity` (`downloads` table)
  - `SourceConfigEntity` (`source_configs` table — all 14 sources)
  - `PlaybackHistoryEntity` (`playback_history` table — saved `positionMs` per `videoId`)
- `data/database/` — `AyXDatabase` (v2) with 5 DAOs (`LikedVideoDao.toggleLikeAtomic` `@Transaction`, `SourceConfigDao.setDefaultSource` `@Transaction`)
- `data/repository/` — separate repositories per table + `LikedStore` interface for JVM unit testing
- `data/sources/` — `SourceAdapter` interface, `BaseSourceAdapter`, pure-JVM `FeedJsonParser`, `SourceAdapterRegistry`, and 14 individual source adapters under `adapters/`
- `player/`
  - `MediaCacheProvider` — 256 MB LRU `SimpleCache` + bounded 1.5 MB single-next-video head prefetch
  - `NativePlayerController` — single reusable `ExoPlayer` instance with fast-start `DefaultLoadControl`
  - `NativeVideoSurface` — aspect-preserving `PlayerView` with cached thumbnail until first frame renders
- `ui/`
  - `home/HomeScreen.kt` — `VerticalPager` native video feed (one video per page, stops previous on switch, honest unsupported-source screen when no official feed API is configured)
  - `liked/LikedScreen.kt` — Room-backed saved list/grid keyed by `videoId`
  - `likedplayer/LikedPlayerScreen.kt` — dedicated `liked_player/{videoId}` exact-video playback route restoring saved position (never uses Home feed index)
  - `downloads/DownloadsScreen.kt` — real Android `DownloadManager` + `FileProvider`
  - `sources/SourcesScreen.kt` — 14-source grid with per-source official HTTPS JSON feed configuration dialog
  - `settings/SettingsScreen.kt` — AyXlate monochrome card settings, 10 palettes, 8 M3 morphing shapes, live ad timer card
- `ad/ViewerBackendClient.kt` — real-time 3-step browser verification timer syncing with `imayx.in`

## Source Adapter Policy
The 14 configured sites do not provide unauthenticated public JSON video-stream APIs. Each adapter honestly reports `SourceFetchResult.Unsupported` until an officially accessible / permitted HTTPS JSON feed endpoint (`{ "items": [{ "originalUrl", "mediaUrl", "thumbnailUrl", "title" }] }`) is configured in **Sources**, or a user pastes a direct HTTPS `.mp4`/`.m3u8`/`.webm` URL. Zero scraping, zero bypassing of paywalls/restrictions, and zero fake/dummy videos.

## Build & Tests
- Automated JVM tests: `gradle testReleaseUnitTest` ([LikeAndPlaybackTest.kt](app/src/test/java/ayx/viewer/LikeAndPlaybackTest.kt))
- Signed R8 Release APK: `gradle assembleRelease` (uses `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` with V1+V2+V3 signing enabled)
