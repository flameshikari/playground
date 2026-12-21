$ErrorActionPreference = 'Stop'
$serviceRoot = Split-Path $PSScriptRoot -Parent
$testRoot = Join-Path ([IO.Path]::GetTempPath()) ('nut-recovery-test-' + [Guid]::NewGuid().ToString('N'))
$global:NutTestNow = Get-Date
# Advance time without waiting minutes, while exercising the real watchdog loop.
function global:Get-Date {
    param([string]$Format)
    $global:NutTestNow = $global:NutTestNow.AddSeconds(1)
    if ($Format) { return $global:NutTestNow.ToString($Format) }
    return $global:NutTestNow
}
function global:Start-Sleep { param($Milliseconds, $Seconds) }
try {
    foreach ($scenario in @('BackendSuccess', 'UsbSuccess', 'UsbFailureCooldown', 'StopRequested')) {
        $root = Join-Path $testRoot $scenario
        New-Item -ItemType Directory -Force (Join-Path $root 'scripts'), (Join-Path $root 'etc'), (Join-Path $root 'var') | Out-Null
        Copy-Item (Join-Path $serviceRoot 'scripts\Watch-NutServer.ps1') (Join-Path $root 'scripts')
        Set-Content (Join-Path $root 'etc\ups.conf') '[ups]'
        $global:NutTestScenario = $scenario
        $global:NutTestRoot = $root
        $global:NutTestHealthCount = 0
        $global:NutTestStartCount = 0
        $global:NutTestUsbCount = 0
        Set-Content (Join-Path $root 'scripts\Nut-Health.ps1') @'
function Get-NutHealth {
    $global:NutTestHealthCount++
    $limit = 4
    if ($global:NutTestScenario -eq 'UsbFailureCooldown') { $limit = 10 }
    if ($global:NutTestHealthCount -ge $limit) {
        New-Item -ItemType File (Join-Path $global:NutTestRoot 'var\stop-server') -Force | Out-Null
    }
    return @{ Healthy = ($global:NutTestHealthCount -ge $limit -and $global:NutTestScenario -ne 'UsbFailureCooldown'); Detail = 'simulated data outage' }
}
'@
        Set-Content (Join-Path $root 'scripts\Nut-Usb.ps1') @'
function Test-NutAdministrator { return $true }
function Restart-NutUsbDevice {
    param($Root)
    $global:NutTestUsbCount++
    if ($global:NutTestScenario -eq 'UsbFailureCooldown') { throw 'simulated USB failure' }
    return 'USB\VID_0925&PID_1234\TEST'
}
'@
        Set-Content (Join-Path $root 'scripts\Start-NutServer.ps1') @'
param($Root, [switch]$ServerOnly, [switch]$SkipWatchdog)
$global:NutTestStartCount++
if ($global:NutTestScenario -eq 'StopRequested') {
    New-Item -ItemType File (Join-Path $Root 'var\stop-server') -Force | Out-Null
    throw 'startup cancelled'
}
if ($global:NutTestScenario -eq 'UsbFailureCooldown' -or
    ($global:NutTestScenario -eq 'UsbSuccess' -and $global:NutTestStartCount -eq 1)) {
    throw 'simulated backend startup failure'
}
'@
        & (Join-Path $root 'scripts\Watch-NutServer.ps1') -Root $root
        $expectedStarts = 1
        $expectedUsb = 0
        if ($scenario -eq 'UsbSuccess') { $expectedStarts = 2; $expectedUsb = 1 }
        if ($scenario -eq 'UsbFailureCooldown') { $expectedStarts = 3; $expectedUsb = 1 }
        if ($global:NutTestStartCount -ne $expectedStarts -or $global:NutTestUsbCount -ne $expectedUsb) {
            throw "$scenario failed: backend=$global:NutTestStartCount (expected $expectedStarts), USB=$global:NutTestUsbCount (expected $expectedUsb)"
        }
        # The lock must always be released, including cancellation and failed recovery.
        $lock = [IO.File]::Open((Join-Path $root 'var\watchdog.lock'), 'Open', 'ReadWrite', 'None')
        $lock.Dispose()
        Write-Host "$scenario`: PASS"
    }
} finally {
    Remove-Item Function:\Get-Date -ErrorAction SilentlyContinue
    Remove-Item Function:\Start-Sleep -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath $testRoot -Recurse -Force -ErrorAction SilentlyContinue
}
