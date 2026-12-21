.DEFAULT_GOAL := help
android := atv-alice-voice-input deep-cube firefox-oled lsposed-shortcut pixel-5a-fixes respotified
.PHONY: build-android help list check check-index syntax test-deep-cube test-tcl-s55h test-nillkin-cube-pocket-kb-nice-nano \
        test-keychron-k2-he-ansi prepare-openrgb build-keychron-k2-he-ansi $(addprefix build-,$(android))

help:
	@echo 'make list | check | test-<project> | build-<project> | prepare-openrgb'
	@echo 'Android: $(android)'

list:
	@for dir in android/*/ firmware/*/ hass/*/ software/*/ containers/*/; do echo "$$dir"; done

check: check-index syntax test-deep-cube test-tcl-s55h test-nillkin-cube-pocket-kb-nice-nano

check-index:
	@python3 tools/check_index.py

syntax:
	@python3 tools/check.py

test-deep-cube:
	cd android/deep-cube && python3 -m unittest discover

test-tcl-s55h:
	cd hass/tcl-s55h && python3 -m unittest discover -s tests

test-nillkin-cube-pocket-kb-nice-nano:
	@set -e; cd firmware/nillkin-cube-pocket-kb-nice-nano; mkdir -p build; \
	for name in test_link test_ptp; do \
		$(CXX) -std=c++17 -Wall -Wextra -Ifirmware/src "firmware/tests/$$name.cpp" -o "build/$$name"; \
		build/$$name; \
	done

test-keychron-k2-he-ansi:
	git submodule update --init firmware/keychron-k2-he-ansi/vendor/qmk
	bash firmware/keychron-k2-he-ansi/firmware/tests/run.sh

build-keychron-k2-he-ansi:
	firmware/keychron-k2-he-ansi/build.sh firmware

build-android:
	python3 tools/android_deps.py respotified
	./gradlew assembleDebug

$(addprefix build-,$(android)):
	$(MAKE) -C android/$(@:build-%=%) build

build-atv-alice-voice-input: package-voice
.PHONY: package-voice
package-voice:
	$(MAKE) -C hass/atv-alice-voice-input build

prepare-openrgb:
	software/openrgb/prepare.sh

.PHONY: build-nillkin-cube-pocket-kb-nice-nano build-openrgb test-openrgb test-atv-alice-voice-input build-tcl-s55h
build-nillkin-cube-pocket-kb-nice-nano:
	firmware/nillkin-cube-pocket-kb-nice-nano/build.sh

test-openrgb:
	software/openrgb/prepare.sh --check

build-openrgb:
	@test -d software/openrgb/src || software/openrgb/prepare.sh
	mkdir -p software/openrgb/build
	cd software/openrgb/build && qmake ../src/OpenRGB.pro && $(MAKE)

test-atv-alice-voice-input:
	cd hass/atv-alice-voice-input && python3 -m unittest discover -s tests

build-tcl-s55h:
	$(MAKE) -C hass/tcl-s55h build

.PHONY: build-htmlol build-ps2smb build-zoe
build-htmlol build-ps2smb build-zoe:
	$(MAKE) -C containers/$(@:build-%=%) build

.PHONY: prepare-nutdesk test-nutdesk build-nutdesk
prepare-nutdesk:
	$(MAKE) -C software/nutdesk prepare

test-nutdesk:
	$(MAKE) -C software/nutdesk test

build-nutdesk:
	$(MAKE) -C software/nutdesk build
