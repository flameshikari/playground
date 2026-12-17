project := $(notdir $(CURDIR))
.PHONY: build
build:
	cd ../.. && python3 tools/android_deps.py $(project) && ./gradlew :$(project):assembleDebug
