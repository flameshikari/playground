# Keyboard firmware

[Keychron K2 HE ANSI](keychron-k2-he-ansi/) uses QMK and Lodestone. [Nillkin Cube Pocket Keyboard](nillkin-cube-pocket-kb-nice-nano/) uses HID Remapper and Nordic SDK sources.

Run `make test` or `make build` inside either project. Build scripts initialize the required Git submodules in `vendor/` and write artifacts under `build/`. Edit local sources and patches outside the submodules.
