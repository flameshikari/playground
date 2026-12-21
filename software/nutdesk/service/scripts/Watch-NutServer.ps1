[CmdletBinding()]
param([string]$Root)
$ErrorActionPreference = 'Stop'
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
$Root = (Resolve-Path -LiteralPath $Root).Path
. (Join-Path $PSScriptRoot 'Nut-Health.ps1')
. (Join-Path $PSScriptRoot 'Nut-Usb.ps1')
$stateDir = Join-Path $Root 'var'
$logDir = Join-Path $Root 'logs'
New-Item -ItemType Directory -Force $stateDir, $logDir | Out-Null
$stopFile = Join-Path $stateDir 'stop-server'
function Write-WatchdogLog([string]$Message) {
    Add-Content -LiteralPath (Join-Path $logDir 'watchdog.log') -Value "$(Get-Date -Format o) $Message"
}
function Save-NutDiagnostics([string]$Reason) {
    $incidentDir = Join-Path $logDir ('incidents\' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
    New-Item -ItemType Directory -Force $incidentDir | Out-Null
    foreach ($name in @('driver.stderr.log', 'driver.stdout.log', 'upsd.stderr.log', 'upsd.stdout.log', 'watchdog.log')) {
        $source = Join-Path $logDir $name
        if (Test-Path -LiteralPath $source) {
            Copy-Item -LiteralPath $source -Destination (Join-Path $incidentDir $name)
        }
    }
    Copy-Item -LiteralPath (Join-Path $Root 'etc\ups.conf') -Destination $incidentDir
    Set-Content -LiteralPath (Join-Path $incidentDir 'reason.txt') -Value "$(Get-Date -Format o) $Reason"
    Write-WatchdogLog "Saved diagnostics: $incidentDir"
}
function Stop-NutBackend {
    foreach ($relativePath in @('sbin\upsd.exe', 'bin\nutdrv_qx.exe')) {
        $exe = [IO.Path]::GetFullPath((Join-Path $Root $relativePath))
        $name = [IO.Path]::GetFileNameWithoutExtension($exe)
        $processes = @(Get-Process -Name $name -ErrorAction SilentlyContinue |
            Where-Object { $_.Path -eq $exe })
        foreach ($process in $processes) {
            if (-not $process.HasExited) {
                $process.Kill()
                if (-not $process.WaitForExit(5000)) { throw "Timed out stopping $name" }
            }
        }
    }
}
# The exclusive handle prevents duplicate watchdogs and lets Stop wait for recovery.
$lock = $null
try {
    $lock = [IO.File]::Open((Join-Path $stateDir 'watchdog.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
} catch [IO.IOException] { exit 0 }
try {
    Write-WatchdogLog 'Watchdog started'
    Write-WatchdogLog "USB recovery administrator rights: $(Test-NutAdministrator)"
    $failures = 0
    $nextUsbReset = Get-Date
    $nextCheck = (Get-Date).AddSeconds(15)
    while (-not (Test-Path -LiteralPath $stopFile)) {
        if ((Get-Date) -ge $nextCheck) {
            $health = Get-NutHealth -Root $Root
            $nextCheck = (Get-Date).AddSeconds(10)
            if ($health.Healthy) {
                if ($failures -gt 0) { Write-WatchdogLog 'Fresh UPS data restored' }
                $failures = 0
            } else {
                $failures++
                Write-WatchdogLog "Health check failed ($failures/3): $($health.Detail)"
                if ($failures -ge 3 -and -not (Test-Path -LiteralPath $stopFile)) {
                    try {
                        Write-WatchdogLog 'Restarting NUT driver and upsd'
                        # Preserve each failure before startup rotates the live logs.
                        try { Save-NutDiagnostics $health.Detail }
                        catch { Write-WatchdogLog "Could not save diagnostics: $_" }
                        Stop-NutBackend
                        if (-not (Test-Path -LiteralPath $stopFile)) {
                            & (Join-Path $PSScriptRoot 'Start-NutServer.ps1') -Root $Root -ServerOnly -SkipWatchdog
                        }
                    } catch {
                        Write-WatchdogLog "Backend recovery failed: $_"
                        if (-not (Test-Path -LiteralPath $stopFile)) {
                            if ((Get-Date) -lt $nextUsbReset) {
                                Write-WatchdogLog "USB restart cooldown; next allowed at $($nextUsbReset.ToString('o'))"
                            } else {
                                # Limit USB restart attempts, including failed ones, to once in five minutes.
                                $nextUsbReset = (Get-Date).AddMinutes(5)
                                try {
                                    try { Save-NutDiagnostics 'Backend restart did not restore UPS data; attempting USB restart' }
                                    catch { Write-WatchdogLog "Could not save diagnostics: $_" }
                                    Stop-NutBackend
                                    Write-WatchdogLog 'Restarting UPS USB device (0925:1234)'
                                    $device = Restart-NutUsbDevice -Root $Root
                                    Write-WatchdogLog "UPS USB device restarted: $device"
                                    if (-not (Test-Path -LiteralPath $stopFile)) {
                                        & (Join-Path $PSScriptRoot 'Start-NutServer.ps1') -Root $Root -ServerOnly -SkipWatchdog
                                        Write-WatchdogLog 'Fresh UPS data restored after USB restart'
                                    }
                                } catch { Write-WatchdogLog "USB recovery failed: $_" }
                            }
                        }
                    }
                    $failures = 0
                    $nextCheck = (Get-Date).AddSeconds(30)
                }
            }
        }
        Start-Sleep -Milliseconds 500
    }
} catch {
    Write-WatchdogLog "Watchdog error: $_"
    throw
} finally {
    $lock.Dispose()
    Write-WatchdogLog 'Watchdog stopped'
}
