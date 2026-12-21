[CmdletBinding()]
param(
    [string]$Root,
    [switch]$ServerOnly,
    [switch]$SkipWatchdog,
    [ValidateRange(15, 300)][int]$StartupTimeoutSeconds = 90
)
$ErrorActionPreference = 'Stop'
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
$Root = (Resolve-Path -LiteralPath $Root).Path
. (Join-Path $PSScriptRoot 'Nut-Usb.ps1')
if (-not $SkipWatchdog -and -not (Test-NutAdministrator)) {
    # A background watchdog cannot display UAC later when an unattended failure occurs.
    $arguments = '-NoProfile -ExecutionPolicy Bypass -File "{0}" -Root "{1}" -StartupTimeoutSeconds {2}' -f $PSCommandPath, $Root, $StartupTimeoutSeconds
    if ($ServerOnly) { $arguments += ' -ServerOnly' }
    $elevated = Start-Process -FilePath "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe" -ArgumentList $arguments -Verb RunAs -WorkingDirectory $Root -PassThru
    # Wait only for the launcher, not for its long-running backend descendants.
    $elevated.WaitForExit()
    exit $elevated.ExitCode
}
. (Join-Path $PSScriptRoot 'Nut-Service.ps1')
if (-not $SkipWatchdog) {
    $service = Get-NutWindowsService -Root $Root
    if ($null -ne $service) {
        Start-Service -Name $service.Name -ErrorAction Stop
        $service.WaitForStatus('Running', [TimeSpan]::FromSeconds(30))
        Write-Host 'NUT Windows service is running. UPS initialization may take up to 90 seconds.'
        return
    }
}
$env:NUT_CONFPATH = Join-Path $Root 'etc'
$env:NUT_STATEPATH = Join-Path $Root 'var'
$env:NUT_ALTPIDPATH = $env:NUT_STATEPATH
# Recovery invokes this script repeatedly in the same service process.
# Keep a single bin entry so PATH cannot grow past the Windows limit.
$nutBinPath = Join-Path $Root 'bin'
$otherPathEntries = @($env:PATH -split ';' | Where-Object {
    $_.Trim().Trim('"').TrimEnd('\') -ine $nutBinPath.TrimEnd('\')
})
$env:PATH = (@($nutBinPath) + $otherPathEntries) -join ';'
$logDir = Join-Path $Root 'logs'
$stopFile = Join-Path $env:NUT_STATEPATH 'stop-server'
if (-not $SkipWatchdog -and (Test-Path -LiteralPath $stopFile)) {
    Remove-Item -LiteralPath $stopFile -Force
}
. (Join-Path $PSScriptRoot 'Nut-Health.ps1')
$upsName = Get-NutUpsName -Root $Root
$components = @(
    @{ Path = 'bin\nutdrv_qx.exe'; Arguments = @('-a', $upsName, '-FF'); Log = 'driver' },
    @{ Path = 'sbin\upsd.exe'; Arguments = @('-FF'); Log = 'upsd' }
)
# Check all executables before starting any process.
foreach ($component in $components) {
    if (-not (Test-Path -LiteralPath (Join-Path $Root $component.Path) -PathType Leaf)) {
        throw "Executable not found: $($component.Path)"
    }
}
New-Item -ItemType Directory -Force $env:NUT_STATEPATH, $logDir | Out-Null
function Wait-NutReady {
    # USB session initialization and protocol claim retries can take over a minute.
    $deadline = (Get-Date).AddSeconds($StartupTimeoutSeconds)
    do {
        if (Test-Path -LiteralPath $stopFile) { throw 'NUT startup was cancelled.' }
        foreach ($relativePath in @('bin\nutdrv_qx.exe', 'sbin\upsd.exe')) {
            $path = Join-Path $Root $relativePath
            $name = [IO.Path]::GetFileNameWithoutExtension($path)
            $running = @(Get-Process -Name $name -ErrorAction SilentlyContinue |
                Where-Object { $_.Path -eq $path })
            if ($running.Count -eq 0) { throw "$name is not running. See logs in $logDir." }
        }
        $health = Get-NutHealth -Root $Root
        if ($health.Healthy) { Write-Host 'NUT is ready: fresh UPS data received.'; return }
        Start-Sleep -Milliseconds 500
    } while ((Get-Date) -lt $deadline)
    throw "NUT did not provide fresh UPS data within $StartupTimeoutSeconds seconds: $($health.Detail). See logs in $logDir."
}
function Start-NutWatchdog {
    if ($SkipWatchdog -or (Test-Path -LiteralPath $stopFile)) { return }
    $lockPath = Join-Path $env:NUT_STATEPATH 'watchdog.lock'
    $probe = $null
    $watchdogRunning = $false
    try {
        $probe = [IO.File]::Open($lockPath, 'OpenOrCreate', 'ReadWrite', 'None')
    } catch [IO.IOException] {
        $watchdogRunning = $true
    } finally {
        if ($null -ne $probe) { $probe.Dispose() }
    }
    if (-not $watchdogRunning) {
        $watchdogScript = Join-Path $PSScriptRoot 'Watch-NutServer.ps1'
        $arguments = '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "{0}" -Root "{1}"' -f $watchdogScript, $Root
        Start-Process -FilePath "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe" -ArgumentList $arguments -WorkingDirectory $Root -WindowStyle Hidden -RedirectStandardOutput (Join-Path $logDir 'watchdog.stdout.log') -RedirectStandardError (Join-Path $logDir 'watchdog.stderr.log') | Out-Null
        Write-Host 'Started NUT watchdog with USB recovery.'
    } else {
        Write-Host 'NUT watchdog is already running.'
    }
}
$started = @()
try {
    foreach ($component in $components) {
        if ($SkipWatchdog -and (Test-Path -LiteralPath $stopFile)) { break }
        $exe = (Resolve-Path -LiteralPath (Join-Path $Root $component.Path)).Path
        $name = [IO.Path]::GetFileNameWithoutExtension($exe)
        $running = @(Get-Process -Name $name -ErrorAction SilentlyContinue |
            Where-Object { $_.Path -eq $exe })
        if ($running.Count -gt 0) {
            Write-Host "$name is already running (PID: $($running.Id -join ', '))."
            continue
        }
        $options = @{
            FilePath = $exe
            WorkingDirectory = Split-Path $exe -Parent
            PassThru = $true
        }
        if ($component.Log) {
            $options.WorkingDirectory = $Root
            $options.ArgumentList = $component.Arguments
            $options.WindowStyle = 'Hidden'
            $options.RedirectStandardOutput = Join-Path $logDir "$($component.Log).stdout.log"
            $options.RedirectStandardError = Join-Path $logDir "$($component.Log).stderr.log"
            foreach ($suffix in @('stdout', 'stderr')) {
                $log = Join-Path $logDir "$($component.Log).$suffix.log"
                if (Test-Path -LiteralPath $log) {
                    Move-Item -LiteralPath $log -Destination "$log.previous" -Force
                }
            }
        }
        $process = Start-Process @options
        $started += $process
        Start-Sleep -Seconds 2
        if ($process.HasExited) {
            throw "$name exited with code $($process.ExitCode). See logs in $logDir."
        }
        Write-Host "Started $name (PID: $($process.Id))."
    }
    if (-not (Test-Path -LiteralPath $stopFile)) { Wait-NutReady }
} catch {
    # Undo only processes started by this invocation if startup fails.
    foreach ($process in $started) {
        if (-not $process.HasExited) { $process.Kill(); $process.WaitForExit() }
    }
    # Keep automatic recovery available even if the initial driver startup failed.
    try { Start-NutWatchdog }
    catch { Write-Warning "Could not start NUT watchdog: $_" }
    throw
}
Start-NutWatchdog
