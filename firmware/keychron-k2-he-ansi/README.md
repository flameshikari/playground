# Keychron K2 HE ANSI RGB

Custom 1.3.0 keyboard firmware and an offline Lodestone editor for the 84-key K2 HE ANSI RGB. The firmware retains the macOS and Windows VIA layers and adds pressure-sensitive lighting, battery telemetry over Keychron Link, and Windows typography shortcuts.

## Build

Run these commands in Bash from `firmware/keychron-k2-he-ansi`. The firmware build runs on Linux or WSL. For the editor use Bash on Linux or macOS, or Git Bash on Windows.

| Command | Requirements | Output in `build/` |
| --- | --- | --- |
| `./build.sh` or `./build.sh firmware` | Git, Docker with Buildx | `keychron_k2_he_ansi_radio.bin` |
| `./build.sh lodestone` | Git, Bun, Rust and platform development tools | Native `lodestone-<os>-<arch>` executable (`.exe` on Windows) |
| `./build.sh all` | Both toolchains above | Firmware and editor |

The first build needs internet access to fetch pinned submodules and install dependencies. Docker builds the firmware in an isolated Ubuntu environment and exports the validated image to the host. Set `JOBS=4` to limit compiler parallelism. Building requires no USB access.

The editor build type-checks and tests the patched frontend, then compiles Lodestone’s Tauri desktop app with its production assets, fonts and licenses embedded. Install stable Rust and the MSVC C++ build tools on Windows, Xcode Command Line Tools on macOS, or the C/C++ toolchain, pkg-config, libwebkit2gtk-4.1-dev, libudev-dev, libayatana-appindicator3-dev and librsvg2-dev on Ubuntu. The default target is the Cargo host. Set `LODESTONE_TARGET` to an installed Rust target to select another architecture on the same platform.

Run `make test-keychron-k2-he-ansi` from the monorepo root to test the radio queue with a local C compiler.

## Offline editor

Open `build/lodestone-windows-amd64.exe` on x64 Windows. The editor runs in its own application window using the installed Microsoft Edge WebView2 Runtime. On macOS it uses WKWebView and on Linux it uses WebKitGTK 4.1. The desktop app communicates with keyboards through native HID. Select **Try the demo keyboard** on the connection screen to explore it without hardware.

Select the keyboard in Cable mode or the Keychron Link receiver with the keyboard awake in 2.4 GHz mode. On Linux, grant your desktop session hidraw access using the included [udev rule](vendor/lodestone/packaging/linux/70-lodestone.rules). Lodestone asks the receiver which keyboard is connected. The integrated firmware supports per-key Continuous Rapid Trigger, gamepad response curves, and a USB bootloader command. The **Lighting** panel reads the custom effect names from the firmware.

## Flash the keyboard

1. Save your profiles and keymap. Connect the **K2 HE ANSI RGB** in Cable mode with a USB data cable.
2. In Lodestone, select **Settings → Enter bootloader** if the installed firmware offers it. On earlier firmware, temporarily assign `QK_BOOT` in VIA and press that key. Holding Esc while connecting USB can reset settings on older firmware.
3. When STM32 DFU appears, run `python firmware/update.py` from the repository root on Windows with dfu-util on PATH or installed with QMK Toolbox. The tool checks the installed keyboard identity, saves a full flash backup in `build/backups/`, writes around the settings sector and verifies by reading it back. To check the built file without touching USB, run `python firmware/update.py --check`.
4. After verification, reconnect USB without holding Esc. Test typing over USB and Link and restore any temporary bootloader binding.

On the first boot after upgrading from the old profile format, the firmware separates the active HE profile index from the Esc calibration byte. If the previous index is ambiguous, it selects the first profile. Factory images are available from [Keychron HE firmware downloads](https://www.keychron.com/pages/firmware-and-json-files-of-the-keychron-he-series-keyboards).

## Lighting

**Digital Rain + Wave** combines falling green drops with a pressure-sensitive glow around a held key. Releasing it sends a green ring outward. A deeper press sends the ring farther. **Fire Burst** builds a red glow around the held key, then releases a yellow-to-red wave with a short smoke trail.

| Stock shortcut | Action |
| --- | --- |
| Fn + Q / A | Next / previous effect |
| Fn + W / S | Raise / lower brightness |
| Fn + T / G | Increase / decrease speed |
| Fn + E / D | Adjust hue |
| Fn + Light | Toggle lighting |
| Hold Fn + Light for 3 seconds | Lock (red flash) or unlock (green flash) keyboard lighting controls |

The lock survives power cycles and requires the stock `UG_TOGG` assignment on the Fn layer. The custom effects follow the built-in modes. Compatible OpenRGB builds and Lodestone can enumerate them with `A8 E0 index`. A 32-byte reply contains `A8 E0 4B 01 index count mode flags` followed by a 24-byte, NUL-terminated ASCII name. Indices start at zero. Flag bits 0 and 1 advertise speed and brightness controls.

## Battery over Keychron Link

With the keyboard awake in 2.4 GHz mode, Wireless Device Battery Monitor can query the charge level with command `0xA4`. The app may list it as **Keychron keyboard**. The firmware samples battery voltage in wireless mode and returns the result through the interface that received the request. [Wireless Device Battery Monitor](https://github.com/krisgfx9/Wireless-Device-Battery-Monitor)

Read-only clients can listen on the receiver (`3434:D030`, usage page `FF60`, usage `61`). Reports normally arrive every two seconds. Automatic reports wait for all keys to be up, 350 ms of inactivity and an empty radio queue. The firmware leaves an 80 ms window for command replies. During sustained lighting traffic it can skip this window after five seconds. Explicit battery queries still receive a direct reply.

| Payload bytes | Value |
| --- | --- |
| 0 | Report ID in payload, `0xA4` |
| 1 | Charge, 0–100 percent |
| 2–3 | Voltage in millivolts, little endian |
| 4 | 0 discharging, 1 charging, 2 full |
| 5 | 4 for the 2.4 GHz transport |
| 6 | 2 for K2 HE |
| 7–31 | Zero |

Windows ReadFile buffers include an additional leading zero HID report ID. Requests can time out while the keyboard sleeps.

## Input reliability and diagnostics

On Link, the keyboard retries the latest key state in the background if the normal retry budget runs out. It tries ten times at 50 ms intervals and up to ten more times at 500 ms intervals when the queue is idle. New input supersedes a pending retry of the same report type. On overflow the queue retains the latest state of each type. Reconnecting clears stale key states. Timers let the keyboard keep scanning during automatic radio recovery. Keystrokes during a disconnect can still be lost.

A delayed acknowledgement for a retried press can look like confirmation of a release. After retrying a nonempty 6KRO or NKRO report on Link, the firmware sends one extra copy of the next fully released state for that report type once it has been idle for 50 ms. The original release goes out normally. New input of the same type cancels the pending copy. This check never replays a press.

Automatic Hall sensor corrections take effect immediately. The keyboard saves one pending switch per scan after 500 ms of inactivity and flushes pending changes before sleep, controlled restart or manual calibration. Cutting power before a save can lose the latest corrections.

Run these commands from the repository root with this firmware installed and the keyboard awake.

```sh
python -m pip install hidapi
python firmware/diagnostics.py --link
```

Compare snapshots before and after a delay. Use `--usb` for a direct cable connection. Without a flag the script tries Link first and then USB. Counters live in RAM until the keyboard restarts. They contain no key data.

After a stall, run `python firmware/diagnostics.py --link --events` before restarting the keyboard. The extra fields show elapsed time in milliseconds since the last disconnect, scan gap of at least 10 ms, retry and queue stall. A queue stall is recorded when a report takes at least 50 ms from enqueue to an accepted acknowledgement or exhaustion of its normal attempts. The ages use the keyboard timer and can differ from wall time across sleep. `never` means the event has not been recorded. Earlier builds can still return basic counters.

| Counter | Meaning |
| --- | --- |
| `retries`, `fifo_full` | Normal retransmissions and full-buffer replies from the keyboard's radio module |
| `exhausted`, `resyncs` | Reports that ran out of normal attempts and individual background transmissions |
| `overflows`, `peak_depth` | Queue compactions and maximum queued reports, excluding the active report |
| `ignored_acks` | Keyboard, NKRO or media acknowledgements without a matching active report type |
| `resets`, `disconnects` | Radio watchdog resets and disconnect events from a connected state, including deliberate switches |
| `slow_scans`, `max_scan_ms` | Scan gaps of at least 10 ms and the longest gap in milliseconds across all modes |
| `reports`, `max_queue_ms` | Queued wireless reports and longest time from enqueue to acknowledgement or retry exhaustion in ms |
| `guarded_releases` | Extra fully released reports sent after a retried press |

Wireless counters cover communication between the keyboard controller and its radio module. They cannot measure RF signal strength or confirm delivery to the PC. The read-only Raw HID request is `AD 4B 32 00` padded to 32 bytes. The response starts with `AD 4B 32 01` followed by little-endian counters in the order listed in [diagnostics.py](firmware/diagnostics.py), encoded as `<3I8H`.

The optional event request uses `AD 4B 32 02` with the same padding. Its response is `AD 4B 32 03` followed by `<6I2H` in `EVENT_FIELDS` order. An age of `0xffffffff` indicates no recorded event.

Run `bash firmware/tests/run.sh` with Git and a native C11 compiler to simulate stalled releases, mismatched acknowledgements, timer wrap, reconnects and queue overflow without hardware.

## Windows typography

In Win mode, hold Fn and press the physical ANSI key below. The shortcuts apply to transparent positions on the Windows Fn layer, so explicit editor assignments take priority. En and em dashes remain on minus. The positions follow [Ilya Birman's typographic layout](https://ilyabirman.ru/typography-layout/).

| ANSI key | Fn | Fn + Shift |
|---|---|---|
| 5 | ‰ | |
| 6 | ↑ | |
| 9 | ← | ‹ |
| 0 | → | › |
| Minus | – | — |
| Equals | | ± |
| I | і | І |
| Left bracket | [ | { |
| Right bracket | ] | } |
| K | “ | ‘ |
| L | ” | ’ |
| Semicolon | ‘ | |
| Apostrophe | ’ | |
| X | | · |
| C | © | |
| V | ↓ | |
| M | | • |
| Comma | « | „ |
| Period | » | “ |
| Slash | … | |
| Space | Nonbreaking space | |

The keyboard sends decimal Alt codes through the numeric keypad and temporarily enables Num Lock when necessary. Output depends on the application's Alt-input support and the Windows system code page. The mapping targets Russian Windows (1251) and works without WinCompose.

## Source layout

| Path | Contents |
| --- | --- |
| `firmware/` | QMK keymap, patches, Docker build and DFU update tool |
| `lodestone/` | Editor integration patch and native desktop build script |
| `vendor/` | Pinned Keychron QMK and Lodestone submodules |
| `build/` | Generated binaries and local flash backups, ignored by Git |
