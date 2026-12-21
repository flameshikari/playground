[CmdletBinding()]
param([string]$Root)
$ErrorActionPreference = 'Stop'
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
$Root = (Resolve-Path -LiteralPath $Root).Path
$stateDir = Join-Path $Root 'var'
New-Item -ItemType Directory -Force $stateDir, (Join-Path $Root 'logs') | Out-Null
$stopFile = Join-Path $stateDir 'stop-server'
$lock = [IO.File]::Open((Join-Path $stateDir 'service.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
$ownsBackend = $false
try {
    # The installer stops the old standalone watchdog before starting the service.
    $probe = [IO.File]::Open((Join-Path $stateDir 'watchdog.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
    $probe.Dispose()
    $ownsBackend = $true
    Remove-Item -LiteralPath $stopFile -Force -ErrorAction SilentlyContinue
    try {
        & (Join-Path $PSScriptRoot 'Start-NutServer.ps1') -Root $Root -ServerOnly -SkipWatchdog
    } catch {
        Write-Warning "Initial startup failed; watchdog will attempt USB recovery: $_"
    }
    # Stay in the foreground so Windows can supervise the entire process tree.
    & (Join-Path $PSScriptRoot 'Watch-NutServer.ps1') -Root $Root
    if (-not (Test-Path -LiteralPath $stopFile)) {
        throw 'NUT watchdog exited unexpectedly.'
    }
} finally {
    try {
        if ($ownsBackend) { & (Join-Path $PSScriptRoot 'Stop-NutServer.ps1') -Root $Root -BackendOnly }
    }
    finally { $lock.Dispose() }
}
