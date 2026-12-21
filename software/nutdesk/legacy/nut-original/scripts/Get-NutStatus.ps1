param([string]$Root)
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
& (Join-Path $Root 'bin\upsc.exe') 'ups@127.0.0.1'
exit $LASTEXITCODE
