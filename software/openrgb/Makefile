project := $(notdir $(CURDIR))
.PHONY: build test
build test:
	$(MAKE) -C ../.. $@-$(project)

.PHONY: prepare
prepare:
	./prepare.sh
