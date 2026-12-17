# LSPosed Shortcut

Open the hidden LSPosed Manager from the app drawer. The shortcut asks for root through `su` and sends the manager launch intent. It requires a working LSPosed installation on Android 8.1+.

## Build

Follow the [Android prerequisites](../README.md) and run `make build-lsposed-shortcut` from the repository root. Install the APK from `app/build/outputs/apk/debug/` and allow root access when launching the shortcut.
