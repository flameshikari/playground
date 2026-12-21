[CmdletBinding()]
param([string]$InstallRoot = 'C:\Program Files\NUT-SVC')
$ErrorActionPreference = 'Stop'
$package = Split-Path $PSScriptRoot -Parent
Start-Transcript -Path (Join-Path $package 'fast-polling.log') -Force | Out-Null
$conf = Join-Path $InstallRoot 'etc\ups.conf'
function Restart-NutServer {
    & (Join-Path $InstallRoot 'scripts\Stop-NutServer.ps1') -Root $InstallRoot
    $deadline = (Get-Date).AddSeconds(20)
    do {
        $state = (Get-ScheduledTask -TaskName 'NUT-SVC-Server').State
        if ($state -eq 'Running') { Start-Sleep -Milliseconds 500 }
    } while ($state -eq 'Running' -and (Get-Date) -lt $deadline)
    if ($state -eq 'Running') { throw 'Server supervisor did not stop' }
    & (Join-Path $InstallRoot 'scripts\Start-NutServer.ps1') -Root $InstallRoot
}
try {
    Copy-Item $conf "$conf.before-fast-polling" -Force
    Copy-Item (Join-Path $package 'runtime\etc\ups.conf') $conf -Force
    $production = [IO.File]::ReadAllText($conf)
    [IO.File]::WriteAllText($conf, "debug_min = 3`r`n$production", [Text.UTF8Encoding]::new($false))
    Restart-NutServer
    # Briefly collect actual driver poll timestamps, then restore normal logging.
    Start-Sleep -Seconds 25
    $logStream = [IO.File]::Open((Join-Path $InstallRoot 'logs\driver.stderr.log'), [IO.FileMode]::Open, [IO.FileAccess]::Read, [IO.FileShare]::ReadWrite)
    $logReader = [IO.StreamReader]::new($logStream)
    try { $log = $logReader.ReadToEnd() }
    finally { $logReader.Dispose() }
    $log | Set-Content (Join-Path $package 'fast-polling-driver.log') -Encoding UTF8
    $times = @([regex]::Matches($log,'(?m)^\s*(\d+\.\d+)\s+.*Full update') | ForEach-Object {
        [double]::Parse($_.Groups[1].Value, [Globalization.CultureInfo]::InvariantCulture)
    })
    $intervals = @()
    for ($i=1; $i -lt $times.Count; $i++) { $intervals += $times[$i] - $times[$i-1] }
    [ordered]@{ Pollfreq = 1; Pollinterval = 2; FullPollTimestamps = $times; IntervalsSeconds = $intervals } | ConvertTo-Json -Depth 4 | Set-Content (Join-Path $package 'fast-polling-result.json') -Encoding UTF8
    if ($times.Count -lt 5) { throw 'Too few full polls during verification' }
    Write-Host "Verified $($times.Count) full polls; mean interval $((($intervals | Measure-Object -Average).Average).ToString('F2')) seconds."
} finally {
    if (Test-Path $conf) {
        $text = [IO.File]::ReadAllText($conf)
        $text = [regex]::Replace($text,'(?m)^\s*debug_min\s*=\s*\d+\s*\r?\n','')
        [IO.File]::WriteAllText($conf, $text, [Text.UTF8Encoding]::new($false))
        Restart-NutServer
    }
    Stop-Transcript | Out-Null
}
