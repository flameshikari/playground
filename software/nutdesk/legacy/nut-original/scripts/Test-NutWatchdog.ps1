[CmdletBinding()]
param([string]$InstallRoot = 'C:\Program Files\NUT-SVC')
$ErrorActionPreference = 'Stop'
$package = Split-Path $PSScriptRoot -Parent
Start-Transcript -Path (Join-Path $package 'watchdog-test.log') -Force | Out-Null
$suspendedPid = 0
Add-Type @'
using System;
using System.Runtime.InteropServices;
public static class NutProcessPause {
    [DllImport("kernel32.dll", SetLastError=true)] public static extern IntPtr OpenProcess(uint access, bool inherit, int pid);
    [DllImport("kernel32.dll")] public static extern bool CloseHandle(IntPtr handle);
    [DllImport("ntdll.dll")] public static extern int NtSuspendProcess(IntPtr handle);
    [DllImport("ntdll.dll")] public static extern int NtResumeProcess(IntPtr handle);
}
'@
function Read-Status {
    $client = [Net.Sockets.TcpClient]::new()
    try {
        $client.Connect('127.0.0.1',3493)
        $stream = $client.GetStream()
        $stream.ReadTimeout = 2000
        $bytes = [Text.Encoding]::ASCII.GetBytes("GET VAR ups ups.status`n")
        $stream.Write($bytes,0,$bytes.Length)
        return ([IO.StreamReader]::new($stream)).ReadLine()
    } catch { return "ERROR: $_" }
    finally { $client.Dispose() }
}
try {
    # Disable verbose diagnostics and validate recovery under the production settings.
    & (Join-Path $package 'scripts\Set-NutDebug.ps1') -Level 0 -InstallRoot $InstallRoot
    $deadline = (Get-Date).AddSeconds(20)
    do {
        $reply = Read-Status
        if ($reply -notmatch '^VAR ups ups\.status ') { Start-Sleep -Seconds 1 }
    } while ($reply -notmatch '^VAR ups ups\.status ' -and (Get-Date) -lt $deadline)
    if ($reply -notmatch '^VAR ups ups\.status ') { throw "Initial data unavailable: $reply" }
    $driver = @(Get-CimInstance Win32_Process | Where-Object { $_.ExecutablePath -eq (Join-Path $InstallRoot 'bin\nutdrv_qx.exe') })
    if ($driver.Count -ne 1) { throw 'Expected one installed USB driver' }
    $suspendedPid = [int]$driver[0].ProcessId
    $handle = [NutProcessPause]::OpenProcess(0x0800,$false,$suspendedPid)
    if ($handle -eq [IntPtr]::Zero) { throw 'Could not open driver for suspension' }
    try { $result = [NutProcessPause]::NtSuspendProcess($handle) }
    finally { [NutProcessPause]::CloseHandle($handle) | Out-Null }
    if ($result -ne 0) { throw "Could not suspend driver: NTSTATUS=$result" }
    Write-Host "Paused driver PID=$suspendedPid to simulate a live but stalled process. No UPS power commands."
    $samples = @()
    $deadline = (Get-Date).AddSeconds(85)
    $recovered = $false
    do {
        Start-Sleep -Seconds 3
        $reply = Read-Status
        $current = @(Get-CimInstance Win32_Process | Where-Object { $_.ExecutablePath -eq (Join-Path $InstallRoot 'bin\nutdrv_qx.exe') })
        $currentPid = if ($current.Count -eq 1) { [int]$current[0].ProcessId } else { 0 }
        $samples += [pscustomobject]@{ Time = (Get-Date -Format o); DriverPid = $currentPid; Reply = $reply }
        if ($currentPid -gt 0 -and $currentPid -ne $suspendedPid -and $reply -match '^VAR ups ups\.status ') { $recovered = $true }
    } while (-not $recovered -and (Get-Date) -lt $deadline)
    [ordered]@{ Recovered = $recovered; OriginalPid = $suspendedPid; Samples = $samples } | ConvertTo-Json -Depth 4 | Set-Content (Join-Path $package 'watchdog-test.json') -Encoding UTF8
    if (-not $recovered) { throw 'Freshness watchdog did not recover within 85 seconds' }
    Write-Host 'PASS: stalled driver automatically replaced and fresh UPS data restored.'
} finally {
    # Always resume the original process if recovery failed and it still exists.
    if ($suspendedPid -gt 0 -and (Get-Process -Id $suspendedPid -ErrorAction SilentlyContinue)) {
        $handle = [NutProcessPause]::OpenProcess(0x0800,$false,$suspendedPid)
        if ($handle -ne [IntPtr]::Zero) {
            [NutProcessPause]::NtResumeProcess($handle) | Out-Null
            [NutProcessPause]::CloseHandle($handle) | Out-Null
        }
    }
    Stop-Transcript | Out-Null
}
