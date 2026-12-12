# PiliPlus Native (Kotlin + Jetpack Compose + Miuix)

This directory is the isolated native Android migration target. The existing Flutter application remains intact at the repository root while native features are migrated and verified.

## Stack

- Kotlin
- Jetpack Compose
- Official `compose-miuix-ui/miuix` Android artifacts
- Java 17 toolchain
- Android minSdk 23 for the first native prototype

## Build

From this directory, run:

```bash
gradle :app:assembleDebug
```

The initial milestone is a real native application shell with Miuix theme, navigation, home placeholder and settings preview. It is not yet a feature-complete replacement for PiliPlus.

## Migration order

1. Native app shell, theme, navigation and settings.
2. API/network layer, serialization, cookies and account/session storage.
3. Home feeds, categories and search.
4. Video detail, comments and interactions.
5. Native playback, danmaku, subtitles, audio and picture-in-picture.
6. Favorites, history, downloads, messages, live and remaining screens.
7. Regression tests, performance profiling and release packaging.

Keep the Flutter implementation until each corresponding native module passes functional checks.
