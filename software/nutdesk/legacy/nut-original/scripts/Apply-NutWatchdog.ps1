[CmdletBinding()]
param([string]$InstallRoot = 'C:\Program Files\NUT-SVC')
$ErrorActionPreference = 'Stop'
$package = Split-Path $PSScriptRoot -Parent
Start-Transcript -Path (Join-Path $package 'watchdog-update.log') -Force | Out-Null
try {
    & (Join-Path $InstallRoot 'scripts\Stop-NutServer.ps1') -Root $InstallRoot
    $deadline = (Get-Date).AddSeconds(20)
    do {
        $state = (Get-ScheduledTask -TaskName 'NUT-SVC-Server').State
        if ($state -eq 'Running') { Start-Sleep -Milliseconds 500 }
    } while ($state -eq 'Running' -and (Get-Date) -lt $deadline)
    if ($state -eq 'Running') { throw 'Server supervisor did not stop' }
    Copy-Item (Join-Path $package 'runtime\scripts\Run-NutServer.ps1') (Join-Path $InstallRoot 'scripts\Run-NutServer.ps1') -Force
    # Keep diagnostic logging temporarily; restore normal logging after validation.
    & (Join-Path $InstallRoot 'scripts\Start-NutServer.ps1') -Root $InstallRoot
    Write-Host 'Freshness watchdog installed and server restarted.'
} finally { Stop-Transcript | Out-Null }
