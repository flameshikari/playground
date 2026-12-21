$ErrorActionPreference = 'Stop'
$serviceRoot = Split-Path $PSScriptRoot -Parent
$testRoot = Join-Path ([IO.Path]::GetTempPath()) ('nut-service-test-' + [Guid]::NewGuid().ToString('N'))
try {
    foreach ($scenario in @('NormalStop', 'InitialFailure', 'UnexpectedWatchdogExit', 'ExistingWatchdog')) {
        $root = Join-Path $testRoot $scenario
        New-Item -ItemType Directory -Force (Join-Path $root 'scripts'), (Join-Path $root 'var') | Out-Null
        Copy-Item (Join-Path $serviceRoot 'scripts\Run-NutService.ps1') (Join-Path $root 'scripts')
        $global:NutServiceTestScenario = $scenario
        $global:NutServiceTestStops = 0
        $global:NutServiceTestWatches = 0
        Set-Content (Join-Path $root 'scripts\Start-NutServer.ps1') @'
param($Root, [switch]$ServerOnly, [switch]$SkipWatchdog)
if (-not $ServerOnly -or -not $SkipWatchdog) { throw 'Service must own the foreground watchdog' }
if ($global:NutServiceTestScenario -eq 'InitialFailure') { throw 'simulated USB initialization failure' }
'@
        Set-Content (Join-Path $root 'scripts\Stop-NutServer.ps1') @'
param($Root, [switch]$BackendOnly)
if (-not $BackendOnly) { throw 'Service cleanup must not recursively stop itself' }
$global:NutServiceTestStops++
'@
        Set-Content (Join-Path $root 'scripts\Watch-NutServer.ps1') @'
param($Root)
$global:NutServiceTestWatches++
if ($global:NutServiceTestScenario -ne 'UnexpectedWatchdogExit') {
    New-Item -ItemType File (Join-Path $Root 'var\stop-server') -Force | Out-Null
}
'@
        $probe = $null
        $failed = $false
        try {
            if ($scenario -eq 'ExistingWatchdog') {
                $probe = [IO.File]::Open((Join-Path $root 'var\watchdog.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
            }
            & (Join-Path $root 'scripts\Run-NutService.ps1') -Root $root
        } catch { $failed = $true }
        finally { if ($probe) { $probe.Dispose() } }
        $expectedFailure = $scenario -in @('UnexpectedWatchdogExit', 'ExistingWatchdog')
        $expectedStops = 1
        $expectedWatches = 1
        if ($scenario -eq 'ExistingWatchdog') { $expectedStops = 0; $expectedWatches = 0 }
        if ($failed -ne $expectedFailure -or $global:NutServiceTestStops -ne $expectedStops -or
            $global:NutServiceTestWatches -ne $expectedWatches) {
            throw "$scenario failed: exception=$failed, cleanup=$global:NutServiceTestStops, watchdog=$global:NutServiceTestWatches"
        }
        $handle = [IO.File]::Open((Join-Path $root 'var\service.lock'), 'Open', 'ReadWrite', 'None')
        $handle.Dispose()
        Write-Host "$scenario`: PASS"
    }
} finally {
    Remove-Item -LiteralPath $testRoot -Recurse -Force -ErrorAction SilentlyContinue
}
