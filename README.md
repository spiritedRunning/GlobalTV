# GlobalTV (SIGNAL DESK · 世界信号台)

Native iOS and Android clients for [SIGNAL DESK · 世界信号台](https://stevenspage.github.io/globaltvstation/).

## Directory Structure

- `ios/` — Native iOS app (Swift 5.9, SwiftUI, AVKit / AVPlayer)
- `android/` — Native Android app (Kotlin, Jetpack Compose, Material 3, Media3 ExoPlayer)

## Features

- Fetches `data/site.json` and 11 regional M3U playlists (`us`, `uk`, `sg`, `au`, `jp`, `kr`, `in`, `cn`, `hk`, `tw`, `mo`) directly from `https://stevenspage.github.io/globaltvstation/`
- Parses `#EXTINF` attributes (`tvg-id`, `tvg-logo`, `group-title`), quality tags (`1080p`, `720p`, etc.), and status flags (`[Geo-blocked]`, `[Not 24/7]`)
- Merges multiple stream sources per base `tvg-id` and automatically fails over to backup sources on playback error
- Native playback without browser CORS or HTTPS mixed-content restrictions (`NSAllowsArbitraryLoads` on iOS, `usesCleartextTraffic` on Android)
- Featured Feeds (`精选频道`), Region & Category filters, search, pagination (48 per page), live Local/UTC clocks, stream availability checker (`检测可见频道`), and deep-link support (`?region=kr&ch=in-6u1nnp`)

## Building & Running

### iOS
1. Open `/Users/zach/Documents/GlobalTV/ios/GlobalTV.xcodeproj` in Xcode 16+ (already generated via `xcodegen`).
2. Select an iOS 16.0+ Simulator or device and press Run (`Cmd + R`).

### Android
1. Open `/Users/zach/Documents/GlobalTV/android` in Android Studio (Ladybug / 2024.2+ recommended).
2. Let Gradle sync (requires JDK 17+ and Android SDK 35).
3. Run the `app` configuration on an Android 7.0+ (API 24+) emulator or device.
