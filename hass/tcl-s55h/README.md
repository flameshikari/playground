# TCL S55H for Home Assistant

Control a TCL S55H soundbar over Bluetooth Low Energy while it plays audio from any input. The integration receives state updates when you use the physical remote. Bluetooth audio pairing is optional.

## Install
Run `make build` here to create `build/tcl-s55h.tar.gz` or copy the component manually.

This Python integration runs directly from source. Copy [custom_components/tcl_soundbar](custom_components/tcl_soundbar/) into your Home Assistant configuration directory under `custom_components/` and restart Home Assistant. Keep the folder name `tcl_soundbar` when upgrading so existing configuration entries still load.

Enable Bluetooth in Home Assistant. A nearby adapter or proxy must support active connections. The integration uses one connection while loaded. Turn on the soundbar, then open **Settings → Devices & services** and confirm discovery or choose **Add integration → TCL S55H**. If the device is missing, disconnect other controllers such as TCL Home and check for a connectable advertisement containing `S55H`.

## Controls

| Entity | Functions |
| --- | --- |
| Media player | Power, mute, volume, input, six sound modes and transport controls on USB or Bluetooth |
| Selectors | HDMI eARC, Optical, AUX, USB or Bluetooth input, sound mode and saved AI Sonic profile |
| Sliders | Bass and treble from −6 to +6 |
| Switches | DTS Virtual:X, night mode, surround enhancement and dialogue enhancement |
| Pairing button | Starts Bluetooth audio pairing and may interrupt playback |

Calibrate AI Sonic profiles in TCL Home. LED brightness and DTS TruVolume remain remote-only. A sleeping soundbar with BLE disabled needs to be woken with the remote. Power and track controls still need hardware verification.

## Test

Run `make test-tcl-s55h` from the repository root with Python 3.11+. The tests use captured frames and require no Bluetooth hardware. See the [S55H protocol notes by 5ham5h33r](https://github.com/5ham5h33r/tcl-soundbar-control/blob/8b3bdc71378487abbbe9ddb1a99718bab11d0ade/docs/PROTOCOL.md) for command details.
