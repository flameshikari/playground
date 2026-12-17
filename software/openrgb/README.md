# OpenRGB hardware changes

[local.patch](local.patch) adds Lumi LCD support and changes Keychron, Colorful GPU and serial-port handling. The [OpenRGB](https://gitlab.com/CalcProgrammer1/OpenRGB) revision is pinned by the `vendor/openrgb` submodule.

## Build

Run `make test` here to check the patch against the pinned source. Run `make prepare` to create a separate editable checkout under `src/`. Existing checkouts are preserved. For Linux, install Qt 5 development tools, qmake, a C++ compiler, pkg-config, libusb, HIDAPI and Mbed TLS development headers. Run `make build` to compile under `build/`. See `src/Documentation/Compiling.md` for platform details.

## Save changes

The parent repository ignores `src/`. Mark any new files with `git -C src add -N <path>` before regenerating the patch from this directory.

```sh
git -C src status --short
git -C src add -N Controllers/LumiLCDController
git -C src diff --binary "$(git -C vendor/openrgb rev-parse HEAD)" > local.patch.new &&
  test -s local.patch.new && mv local.patch.new local.patch
make test
```
