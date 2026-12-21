[CmdletBinding()]
param([string]$Root, [switch]$BackendOnly)
$ErrorActionPreference = 'Stop'
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
$Root = (Resolve-Path -LiteralPath $Root).Path
. (Join-Path $PSScriptRoot 'Nut-Usb.ps1')
if (-not (Test-NutAdministrator)) {
    $arguments = '-NoProfile -ExecutionPolicy Bypass -File "{0}" -Root "{1}"' -f $PSCommandPath, $Root
    if ($BackendOnly) { $arguments += ' -BackendOnly' }
    $elevated = Start-Process -FilePath "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe" -ArgumentList $arguments -Verb RunAs -WorkingDirectory $Root -PassThru
    $elevated.WaitForExit()
    exit $elevated.ExitCode
}
. (Join-Path $PSScriptRoot 'Nut-Service.ps1')
if (-not $BackendOnly) {
    $service = Get-NutWindowsService -Root $Root
    if ($null -ne $service) {
        if ($service.Status -ne 'Stopped') {
            Stop-Service -Name $service.Name -ErrorAction Stop
            $service.WaitForStatus('Stopped', [TimeSpan]::FromSeconds(45))
        }
        Write-Host 'NUT Windows service is stopped.'
        return
    }
}
# Stop recovery first so it cannot bring the server back during shutdown.
$stateDir = Join-Path $Root 'var'
New-Item -ItemType Directory -Force $stateDir | Out-Null
New-Item -ItemType File -Force (Join-Path $stateDir 'stop-server') | Out-Null
$deadline = (Get-Date).AddSeconds(30)
while ($true) {
    $probe = $null
    try {
        $probe = [IO.File]::Open((Join-Path $stateDir 'watchdog.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
        break
    } catch [IO.IOException] {
        if ((Get-Date) -ge $deadline) { throw 'NUT watchdog did not stop within 30 seconds.' }
        Start-Sleep -Milliseconds 250
    } finally {
        if ($null -ne $probe) { $probe.Dispose() }
    }
}
foreach ($relativePath in @('sbin\upsd.exe', 'bin\nutdrv_qx.exe')) {
    $exe = [IO.Path]::GetFullPath((Join-Path $Root $relativePath))
    $name = [IO.Path]::GetFileNameWithoutExtension($exe)
    $running = @(Get-Process -Name $name -ErrorAction SilentlyContinue |
        Where-Object { $_.Path -eq $exe })
    if ($running.Count -eq 0) {
        Write-Host "$name is already stopped."
        continue
    }
    foreach ($process in $running) {
        if (-not $process.HasExited) {
            try { $process.Kill() }
            catch [InvalidOperationException] { } # Another stop request may have already finished it.
            if (-not $process.WaitForExit(5000)) { throw "Timed out stopping $name" }
        }
        Write-Host "Stopped $name (PID: $($process.Id))."
    }
}
