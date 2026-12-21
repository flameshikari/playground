# Alice Voice Input for Android TV

Use a Yandex Station as a microphone for voice searches on Android TV and set-top boxes. Home Assistant asks the speaker to open a private Alice skill. The skill returns recognized text to the requesting Android app. Speech recognition uses Yandex services.

The client supports Android 7.1+ and standard speech recognition intents or services. Apps that force a specific assistant may bypass it. The sample prompts and Android interface are in Russian.

## Configure Home Assistant

1. Set up a Station media player that accepts `dialog:<skill>:<tag>` through `media_player.play_media`. Configure a private Yandex Dialogs skill and use [alice_skill.py](examples/alice_skill.py) as its Python handler. The handler expects `context["hass"]` and a dialog tag in session state.
2. Copy [custom_components/atv_alice_voice_input](custom_components/atv_alice_voice_input/) into the Home Assistant configuration directory under `custom_components/`.
3. Generate a device key locally. Save the first line for Android and the second in Home Assistant's `secrets.yaml`. Keep both outside Git.

   ```sh
   python3 - <<'PY'
   import hashlib, secrets
   key = "atv_" + secrets.token_hex(32)
   print(key)
   print("atv_alice_voice_input_sha256:", hashlib.sha256(key.encode()).hexdigest())
   PY
   ```

4. Merge [configuration.yaml](examples/configuration.yaml) and [scripts.yaml](examples/scripts.yaml) into the corresponding files. Set `station` to your entity ID and `skill` to the invocation name of your skill. Keep the script ID and `request_id` unchanged. Restart Home Assistant.
5. Run `script.atv_alice_voice_input` and answer the speaker. The script should return a `text` field. An unanswered request expires after 25 seconds.

[The optional compatibility patch](patches/yandex-dialogs-ha-2026.patch) targets older copies of the separate Yandex Dialogs integration. Check it against your installed version with `git apply --check` before applying it.

## Package

Install `uv` and the Cairo shared library. Run `make build` in this folder to create `build/atv-alice-voice-input.tar.gz`. The build renders both PNG icons from `icon.svg` using CairoSVG. Extract the archive into the Home Assistant configuration directory. The examples describe the configuration you need to merge separately. Then build and configure the [Android client](../../android/atv-alice-voice-input/).

## Upgrading

Update the Android client, integration, script and skill handler together. Replace the old `ugoos_input` configuration and `ugoos_dictation` script with the examples above, then remove the old component directory. Existing device keys and their SHA-256 digests still work. The package ID is unchanged and the build reuses the previous signing key when available.

With Home Assistant Core installed, run `python -m unittest discover -s tests` here. Tests simulate the speaker and cover authentication, replies and cancellation.
