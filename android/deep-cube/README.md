# Deep Control

Control a Deep cube over Bluetooth LE and inspect session state. The Android app supports device selection and model-specific programs. The Windows panel targets deep.n. [Protocol notes](PROTOCOL.md) describe captured packets and firmware limitations.

## Android

Follow the [Android prerequisites](../README.md) and run `make build-deep-cube` from the repository root. Install the APK from `app/build/outputs/apk/debug/` on Android 8+. Choose a nearby device or enter its address. The app remembers the last successful connection. Set `DEEP_SIGN_DIR` to reuse an existing signing directory containing `key.p12` and `password`.

## Windows

From this directory, run `./build.ps1` in PowerShell with uv installed. Open `dist/DeepControl.exe` and enter the Bluetooth address. To skip the prompt, set `DEEP_CUBE_ADDRESS` locally. Close other apps connected to the cube first.

## Diagnostics

Use `uv run deep_probe.py <bluetooth-address>` to inspect a device. Run `make test-deep-cube` from the repository root to test state decoding without hardware.
