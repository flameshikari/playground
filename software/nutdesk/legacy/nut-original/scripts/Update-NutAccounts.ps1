[CmdletBinding()]
param([string]$PackageRoot, [string]$InstallRoot = 'C:\Program Files\NUT-SVC')
$ErrorActionPreference = 'Stop'
if (-not $PackageRoot) { $PackageRoot = Split-Path $PSScriptRoot -Parent }
Start-Transcript -Path (Join-Path $PackageRoot 'accounts-update.log') -Force | Out-Null
try {
    $users = Join-Path $InstallRoot 'etc\upsd.users'
    Copy-Item (Join-Path $PackageRoot 'runtime\etc\upsd.users') $users -Force
    & icacls.exe $users /inheritance:r /grant:r '*S-1-5-18:(F)' '*S-1-5-32-544:(F)' | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not protect upsd.users' }
    $env:NUT_CONFPATH = Join-Path $InstallRoot 'etc'
    $env:NUT_STATEPATH = Join-Path $InstallRoot 'var'
    $env:NUT_ALTPIDPATH = $env:NUT_STATEPATH
    & (Join-Path $InstallRoot 'sbin\upsd.exe') -c reload
    if ($LASTEXITCODE -ne 0) { throw 'NUT configuration reload failed' }
    $task = Get-ScheduledTask -TaskName 'NUT-SVC-Server'
    $firewall = Get-NetFirewallRule -Name 'NUT-SVC-LAN' -ErrorAction SilentlyContinue
    $result = [ordered]@{
        TaskName = $task.TaskName
        State = [string]$task.State
        UserId = $task.Principal.UserId
        Triggers = @($task.Triggers | ForEach-Object { $_.CimClass.CimClassName })
        ExecutionTimeLimit = $task.Settings.ExecutionTimeLimit
        DisallowStartIfOnBatteries = $task.Settings.DisallowStartIfOnBatteries
        StopIfGoingOnBatteries = $task.Settings.StopIfGoingOnBatteries
        Action = $task.Actions | Select-Object Execute,Arguments
        FirewallEnabled = [string]$firewall.Enabled
        FirewallProfile = [string]$firewall.Profile
    }
    $result | ConvertTo-Json -Depth 5 | Set-Content (Join-Path $PackageRoot 'installed-state.json') -Encoding UTF8
} finally { Stop-Transcript | Out-Null }
