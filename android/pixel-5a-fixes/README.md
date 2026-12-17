# Pixel 5a Recents fix

An Xposed module for stalled Recents commands in Pixel Launcher. It runs only in the main launcher process on Pixel 5a (`barbet`) with Android 14 build `AP2A.240805.005.S4`. Other builds skip the hooks.

## Build and install

Follow the [Android prerequisites](../README.md) and run `make build-pixel-5a-fixes` from the repository root. Install the APK from `app/build/outputs/apk/debug/`, enable the module for Pixel Launcher in LSPosed and restart the launcher. Look for `Pixel5aFixes` in logcat to confirm the hooks loaded.
