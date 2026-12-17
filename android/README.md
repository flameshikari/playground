# Android builds

Each app uses `app/src/main/` for its manifest, Java or Kotlin sources, resources and assets. All six modules share the Gradle wrapper, plugin versions and repositories at the monorepo root.

## Build

Install GNU Make, Python 3.11+, JDK 17, Android SDK Platform 37 and Build Tools 37.0.0. Set `ANDROID_HOME` and `JAVA_HOME`. From the repository root run `make build-<project>` or `make build-android` for all APKs. Find each result under `app/build/outputs/apk/` inside its project.

The first build downloads the Gradle wrapper and required libraries. The [bootstrap script](../tools/android_deps.py) verifies the wrapper JAR and local DexKit dependencies. For Android Studio, run `python3 tools/android_deps.py respotified` first and open the monorepo root. Keep signing keys outside the repository.

| Project | Purpose |
| --- | --- |
| [Alice Voice Input](atv-alice-voice-input/) | Android TV voice input via Home Assistant |
| [Deep Control](deep-cube/) | Bluetooth controller and diagnostics |
| [Prettyfox](firefox-oled/) | Firefox theme module |
| [LSPosed Shortcut](lsposed-shortcut/) | Manager launcher |
| [Pixel 5a Fixes](pixel-5a-fixes/) | Recover stalled Pixel Launcher commands |
| [Respotified](respotified/) | Spotify customization |
