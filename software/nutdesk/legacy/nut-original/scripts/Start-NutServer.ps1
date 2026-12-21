param([string]$Root)
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
$stopFile = Join-Path $Root 'var\stop-server'
if (Test-Path $stopFile) { Remove-Item -LiteralPath $stopFile }
Start-ScheduledTask -TaskName 'NUT-SVC-Server'
