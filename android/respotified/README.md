# Respotified

An experimental LSPosed module for Spotify on Android. It includes theme controls, sharing-link cleanup and third-party launcher widget fixes. Hooks depend on the internals of the installed Spotify version. The module requires root and LSPosed.

## Build

Follow the [Android prerequisites](../README.md) and run `make build-respotified` from the repository root. The build downloads and verifies the DexKit AAR. Find the APK under `app/build/outputs/apk/universal/debug/`.

For local fingerprint tests, run `python3 tools/android_deps.py respotified --native-tests` from the repository root to fetch the desktop DexKit libraries. Keep APK samples outside Git.

## Usage and credits

Enable the module for Spotify in LSPosed and restart Spotify. Long-press the profile avatar to open module settings.

Based on work by ChsBuffer and [TheWinner02](https://github.com/TheWinner02/ReVancedXposed_Spotify), with [DexKit](https://github.com/LuckyPray/DexKit), [Femify](https://github.com/sheerboy/Femify) and [ReVanced](https://revanced.app). See [LICENSE](LICENSE).
