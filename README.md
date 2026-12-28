# SpotiOffline

A lightweight offline music player for Android with a Spotify-inspired interface.

## Status

Phase 1 (core extraction) is done: the library scanner, database and playback service from Sona build and run,
with a minimal track list on top. See [ANALYSIS_AND_PLAN.md](ANALYSIS_AND_PLAN.md) for the roadmap.

## Credits and license

SpotiOffline is built on the core of [Sona](https://github.com/LhacenMed/Sona) by LhacenMed, licensed under
GPL-3.0. Its scanner, database, data and playback modules were copied and trimmed (video, private vault,
downloader and FFmpeg removed). SpotiOffline is therefore also licensed under the [GPL-3.0](LICENSE).

## Build (no Android Studio needed)

Requirements: JDK 21 and the Android SDK command-line tools with platform `android-37.0` and build-tools `37.0.0`.

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Modules

| Module | Origin | Purpose |
| --- | --- | --- |
| `core:model`, `core:common` | Sona | Domain models and shared utilities |
| `core:database` | Sona (schema reset to v1) | Room database |
| `core:data`, `core:datastore` | Sona | Repositories, search, lyrics parsers, settings |
| `core:designsystem`, `core:navigation` | Sona | Shared UI pieces (to be replaced by a Spotify-style design system) |
| `feature:scanner` | Sona | MediaStore scan and change observer |
| `feature:playback` | Sona (audio only) | Media3 playback service, queue, sleep timer, crossfade, equalizer |
| `app` | New | Application shell |
