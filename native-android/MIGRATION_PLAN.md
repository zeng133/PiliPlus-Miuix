# PiliPlus native migration plan

## Source of truth

The Flutter implementation on `main` is the behavioral reference. Do not delete or rewrite it in place. This branch introduces a separate native Android app under `native-android/`; migrate one feature slice at a time and compare behavior against the Flutter implementation.

## Existing code map

| Existing Flutter area | Native destination |
| --- | --- |
| `lib/http/` (API groups, request setup, retry interceptor, cookies) | `data/remote/` with a shared OkHttp client, cookie persistence, typed API services and response adapters |
| `lib/models/`, `lib/models_new/` | `domain/model/` and API DTOs; preserve JSON field names and enum values |
| `lib/services/account_service.dart` | `data/account/` and account/session repository |
| `lib/services/download/` | `data/download/` plus Android WorkManager foreground download tasks |
| `lib/router/app_pages.dart`, `lib/pages/` | Compose navigation graph and feature modules |
| `lib/utils/storage.dart`, `lib/utils/storage_pref.dart` | DataStore for preferences; Room for relational/offline data where appropriate |
| `lib/plugin/pl_player/` and `media_kit` integration | Native playback module; evaluate Media3 and the existing mpv-based playback behavior before choosing the engine |
| `canvas_danmaku` integration | Native danmaku renderer synchronized with the playback clock |
| `lib/grpc/`, `lib/tcp/` | Kotlin gRPC/OkHttp transports, preserving protocol and reconnect behavior |
| Android platform helpers in `android/app/src/main` | Native Android services, providers, intents, PiP, audio session and document access |

## Migration phases

1. **Foundation (current):** standalone Kotlin/Compose app, official Miuix theme and components, navigation, build workflow.
2. **Core infrastructure:** HTTP client, API signing/headers, cookies, account switching, persistence, logging and error handling.
3. **Read-only content:** home feeds, categories, search, user pages and video details.
4. **Interactions:** comments, likes, coin, favorites, follows, dynamics, messages and live pages.
5. **Playback:** player engine, quality/codec selection, danmaku, subtitles, audio, gestures, orientation, background playback and PiP.
6. **Offline and system integration:** downloads, cache, history, WebDAV backup, share/deep links, notifications and document provider.
7. **Parity and release:** compare every migrated flow with Flutter, test low-memory devices, profile startup/jank, then produce release APKs.

## Non-negotiable compatibility rules

- Keep the existing Flutter app buildable until native parity is reached.
- Preserve Bilibili API request semantics, headers, cookies, authentication refresh and error mapping.
- Preserve user data formats and provide migration/import for local settings, accounts, favorites metadata and history where possible.
- Keep dark mode and system-following mode.
- Use official Miuix components for UI; avoid blur/glass effects and expensive off-screen drawing on low-end hardware.
- Never mark a feature complete based only on a screen mock: validate its data, loading/error/empty states and user actions.
