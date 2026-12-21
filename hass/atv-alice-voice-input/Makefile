include ../project.mk

brand := custom_components/atv_alice_voice_input/brand
cairosvg := uv run --no-project --with cairosvg==2.9.1 cairosvg

.PHONY: icons
build: icons
icons: icon.svg
	mkdir -p $(brand)
	$(cairosvg) $< -o $(brand)/icon.png
	$(cairosvg) $< -s 2 -o $(brand)/icon@2x.png
