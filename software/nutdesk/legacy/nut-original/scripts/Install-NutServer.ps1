[CmdletBinding()]
param([string]$PackageRoot, [string]$InstallRoot = 'C:\Program Files\NUT-SVC')
$ErrorActionPreference = 'Stop'
if (-not $PackageRoot) { $PackageRoot = Split-Path $PSScriptRoot -Parent }
$admin = [Security.Principal.WindowsPrincipal]::new([Security.Principal.WindowsIdentity]::GetCurrent())
if (-not $admin.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    throw 'Run this installer from an elevated PowerShell window.'
}
Start-Transcript -Path (Join-Path $PackageRoot 'install.log') -Force | Out-Null
try {
    if (Test-Path $InstallRoot) { throw "Destination already exists: $InstallRoot" }
    if (Get-ScheduledTask -TaskName 'NUT-SVC-Server' -ErrorAction SilentlyContinue) {
        throw 'Task NUT-SVC-Server already exists.'
    }
    New-Item -ItemType Directory $InstallRoot | Out-Null
    Copy-Item (Join-Path $PackageRoot 'runtime\*') $InstallRoot -Recurse
    New-Item -ItemType Directory -Force (Join-Path $InstallRoot 'var'),(Join-Path $InstallRoot 'logs') | Out-Null
    $script = Join-Path $InstallRoot 'scripts\Run-NutServer.ps1'
    $action = New-ScheduledTaskAction -Execute "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe" -Argument "-NoProfile -NonInteractive -ExecutionPolicy Bypass -File `"$script`" -Root `"$InstallRoot`"" -WorkingDirectory $InstallRoot
    $trigger = New-ScheduledTaskTrigger -AtStartup
    $principal = New-ScheduledTaskPrincipal -UserId 'SYSTEM' -LogonType ServiceAccount -RunLevel Highest
    $settings = New-ScheduledTaskSettingsSet -ExecutionTimeLimit ([TimeSpan]::Zero) -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -StartWhenAvailable -RestartCount 3 -RestartInterval (New-TimeSpan -Minutes 1) -MultipleInstances IgnoreNew
    Register-ScheduledTask -TaskName 'NUT-SVC-Server' -Action $action -Trigger $trigger -Principal $principal -Settings $settings -Description 'NUT server for SVC V-2000-F-LCD; supervises USB driver and upsd without issuing shutdown commands.' | Out-Null
    Start-ScheduledTask -TaskName 'NUT-SVC-Server'
    Write-Host "Installed to $InstallRoot. Task NUT-SVC-Server runs at Windows startup."
} finally { Stop-Transcript | Out-Null }
