$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    uv run --no-project --python 3.13 --with bleak==3.1.0 --with pyinstaller==6.22.3 python -m PyInstaller `
        --noconfirm --onefile --windowed --name DeepControl `
        --collect-submodules winrt.windows `
        --hidden-import bleak.backends.winrt.client --hidden-import bleak.backends.winrt.scanner deep_control.py
    if ($LASTEXITCODE -ne 0) { throw "PyInstaller exited with code $LASTEXITCODE" }
} finally {
    Pop-Location
}
