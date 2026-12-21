[CmdletBinding()]
param([int]$Level = 3, [string]$InstallRoot = 'C:\Program Files\NUT-SVC')
$ErrorActionPreference = 'Stop'
$package = Split-Path $PSScriptRoot -Parent
Start-Transcript -Path (Join-Path $package 'debug-update.log') -Force | Out-Null
try {
    $conf = Join-Path $InstallRoot 'etc\ups.conf'
    $text = [IO.File]::ReadAllText($conf)
    $text = [regex]::Replace($text, '(?m)^\s*debug_min\s*=\s*\d+\s*\r?\n', '')
    if ($Level -gt 0) { $text = "debug_min = $Level`r`n" + $text }
    [IO.File]::WriteAllText($conf, $text, [Text.UTF8Encoding]::new($false))
    & (Join-Path $InstallRoot 'scripts\Stop-NutServer.ps1') -Root $InstallRoot
    $deadline = (Get-Date).AddSeconds(20)
    do {
        $state = (Get-ScheduledTask -TaskName 'NUT-SVC-Server').State
        if ($state -eq 'Running') { Start-Sleep -Milliseconds 500 }
    } while ($state -eq 'Running' -and (Get-Date) -lt $deadline)
    if ($state -eq 'Running') { throw 'Server supervisor did not stop' }
    & (Join-Path $InstallRoot 'scripts\Start-NutServer.ps1') -Root $InstallRoot
    Write-Host "NUT debug_min=$Level; server restarted."
} finally { Stop-Transcript | Out-Null }
