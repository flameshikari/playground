project := $(notdir $(CURDIR))
.PHONY: build test
build:
	mkdir -p build
	tar --exclude=__pycache__ --exclude='*.pyc' -czf build/$(project).tar.gz custom_components

test:
	python3 -m unittest discover -s tests
