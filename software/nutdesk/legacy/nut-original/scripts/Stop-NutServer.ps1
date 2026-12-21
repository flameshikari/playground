param([string]$Root)
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
New-Item -ItemType File -Force (Join-Path $Root 'var\stop-server') | Out-Null
