param([string]$Root)
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
. (Join-Path $PSScriptRoot 'Nut-Health.ps1')
$upsName = Get-NutUpsName -Root $Root
& (Join-Path $Root 'bin\upsc.exe') "$upsName@127.0.0.1"
exit $LASTEXITCODE
