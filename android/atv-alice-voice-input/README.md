# Alice Voice Input for Android TV

Use a Yandex Station as a microphone for voice searches on Android TV and set-top boxes. Home Assistant asks the speaker to open a private Alice skill. The skill returns recognized text to the requesting Android app. Speech recognition uses Yandex services.

The client supports Android 7.1+ and standard speech recognition intents or services. Apps that force a specific assistant may bypass it. The sample prompts and Android interface are in Russian.

Configure the [Home Assistant integration](../../hass/atv-alice-voice-input/) and private Alice skill first.

## Build and connect

Follow the [Android prerequisites](../README.md). Run `make build` here. Install the APK from `app/build/outputs/apk/debug/`.

Enter the HTTPS base URL of Home Assistant and the device key. Choose the app for voice input where supported. The device key grants access to the dictation endpoint. HTTP 401 indicates a key mismatch and 409 indicates an active request.

The app keeps its existing package ID and recognizes previously generated device keys. To update an existing installation, use the same signing key and update both components together.
