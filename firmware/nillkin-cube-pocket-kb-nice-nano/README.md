# Nillkin Cube Pocket Keyboard on nice!nano V2

Use an nRF52840 board as a Bluetooth-to-USB receiver for a Nillkin Cube Pocket Keyboard. The firmware adds a Windows Precision Touchpad interface for up to four contacts, link statistics and adaptive transmit power. The host can use the keyboard without a Bluetooth adapter.

## Build

Run `make build` here with Bash, Git, patch, CMake, Ninja, west, Device Tree Compiler, the nRF Connect SDK 3.4.2 Python requirements and Zephyr SDK 1.0.1. Set `ZEPHYR_SDK_INSTALL_DIR` if needed. The first run downloads pinned dependencies. For a populated west workspace, set `OFFLINE=1` to skip updates. The output is `build/blkeyboard_link.uf2`.

The script extracts [HID Remapper](https://github.com/jfedor2/hid-remapper) and Nordic SDK sources from `vendor/`, applies the patches and headers in `firmware/` and runs west for the `nice_nano` board. The older `remapper-ptp.patch` is an alternative to the link patch. Use `./build.sh --check` to verify patch application without the toolchain. Run `make test` with a C++17 compiler to test touch reports and power thresholds.

## Pair and inspect

In the [HID Remapper configurator](https://www.remapper.org/config/), select the receiver, choose **Pair new device** and press **Fn+C** on the desired keyboard channel. Close the configurator before using the desktop tools.

On Windows, run `uv run desktop/cube_link.py` or build `build/CubeLink.exe` with `./desktop/build_panel.ps1`. The receiver continues to work after the panel closes. Run `uv run desktop/check_remapper.py --diag --ptp --link` to inspect reports, connection errors and touch activity.

Touch handling requires VID/PID `21ce:b907` and a 409-byte HID descriptor with CRC32 `d20de939`. The firmware keeps the default ATT MTU, so other devices with larger reports may be incompatible.
