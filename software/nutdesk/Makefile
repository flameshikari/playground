.PHONY: prepare test build
prepare:
	./prepare.sh

test:
	./prepare.sh --check
	python3 tools/check_project.py

build:
	@test -d client || ./prepare.sh
	powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$$(wslpath -w tools/Build-Windows.ps1)"
