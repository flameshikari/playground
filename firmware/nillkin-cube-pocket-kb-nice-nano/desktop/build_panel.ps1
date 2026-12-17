$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    uv run --no-project --with hidapi==0.16.0 --with pyinstaller==6.22.3 python -m PyInstaller --noconfirm --clean --onefile --windowed --name CubeLink --specpath .build --workpath .build/pyinstaller --distpath ..\build cube_link.py
    if ($LASTEXITCODE -ne 0) { throw 'PyInstaller failed' }
} finally { Pop-Location }
