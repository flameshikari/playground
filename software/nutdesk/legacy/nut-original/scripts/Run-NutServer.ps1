[CmdletBinding()]
param([string]$Root)
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
$ErrorActionPreference = 'Stop'
$Root = [IO.Path]::GetFullPath($Root)
$env:NUT_CONFPATH = Join-Path $Root 'etc'
$env:NUT_STATEPATH = Join-Path $Root 'var'
$env:NUT_ALTPIDPATH = $env:NUT_STATEPATH
$env:PATH = (Join-Path $Root 'bin') + ';' + $env:PATH
$logDir = Join-Path $Root 'logs'
$stopFile = Join-Path $Root 'var\stop-server'
New-Item -ItemType Directory -Force $env:NUT_STATEPATH,$logDir | Out-Null
$lock = $null
$driver = $null
$server = $null
$nextHealthCheck = [DateTime]::MinValue
$failedHealthChecks = 0
$lastHealthError = $null
function Write-ServerLog([string]$Message) {
    Add-Content -LiteralPath (Join-Path $logDir 'supervisor.log') -Value "$(Get-Date -Format o) $Message"
}
function Start-NutProcess([string]$RelativePath, [string[]]$Arguments, [string]$LogName) {
    foreach ($suffix in @('stdout','stderr')) {
        $log = Join-Path $logDir "$LogName.$suffix.log"
        if (Test-Path $log) { Move-Item -LiteralPath $log -Destination "$log.previous" -Force }
    }
    $process = Start-Process -FilePath (Join-Path $Root $RelativePath) -ArgumentList $Arguments -WorkingDirectory $Root -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $logDir "$LogName.stdout.log") -RedirectStandardError (Join-Path $logDir "$LogName.stderr.log")
    Write-ServerLog "Started $LogName PID=$($process.Id)"
    return $process
}
function Get-NutHealth {
    $client = [Net.Sockets.TcpClient]::new()
    try {
        $connect = $client.BeginConnect('127.0.0.1', 3493, $null, $null)
        try {
            if (-not $connect.AsyncWaitHandle.WaitOne(2000)) { throw 'TCP connection timeout' }
            $client.EndConnect($connect)
        } finally { $connect.AsyncWaitHandle.Close() }
        $stream = $client.GetStream()
        $stream.ReadTimeout = 2000
        $stream.WriteTimeout = 2000
        $request = [Text.Encoding]::ASCII.GetBytes("GET VAR ups ups.status`n")
        $stream.Write($request, 0, $request.Length)
        $reader = [IO.StreamReader]::new($stream, [Text.Encoding]::ASCII)
        $reply = $reader.ReadLine()
        # OL, OB, LB and all other valid UPS states are healthy data.
        if ($reply -match '^VAR ups ups\.status ".*"$') {
            return @{ Healthy = $true; Component = ''; Detail = '' }
        }
        $component = 'server'
        if ($reply -match '^ERR (DATA-STALE|DRIVER-NOT-CONNECTED|UPS-NOT-CONNECTED)$') {
            $component = 'driver'
        }
        return @{ Healthy = $false; Component = $component; Detail = "NUT reply: $reply" }
    } catch {
        return @{ Healthy = $false; Component = 'server'; Detail = "$_" }
    } finally { $client.Dispose() }
}
function Stop-UnhealthyChild($Process, [string]$Name, [string]$Reason) {
    if ($null -ne $Process -and -not $Process.HasExited) {
        Write-ServerLog "Restarting $Name PID=$($Process.Id): $Reason"
        Stop-Process -Id $Process.Id -Force -ErrorAction SilentlyContinue
        $Process.WaitForExit(5000) | Out-Null
    }
}
try {
    # The open handle enforces one supervisor per installation and is released on crash.
    $lock = [IO.File]::Open((Join-Path $env:NUT_STATEPATH 'supervisor.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
    Write-ServerLog 'Starting NUT server supervisor'
    while (-not (Test-Path $stopFile)) {
        if ($null -eq $driver -or $driver.HasExited) {
            $driver = Start-NutProcess 'bin\nutdrv_qx.exe' @('-a','ups','-FF') 'driver'
        }
        if ($null -eq $server -or $server.HasExited) {
            $server = Start-NutProcess 'sbin\upsd.exe' @('-FF') 'upsd'
        }
        if ((Get-Date) -ge $nextHealthCheck) {
            $nextHealthCheck = (Get-Date).AddSeconds(10)
            $health = Get-NutHealth
            if ($health.Healthy) {
                if ($failedHealthChecks -gt 0) { Write-ServerLog 'Fresh UPS data restored' }
                $failedHealthChecks = 0
                $lastHealthError = $null
            } else {
                $failedHealthChecks++
                if ($health.Detail -ne $lastHealthError) {
                    Write-ServerLog "Health check failed: $($health.Detail)"
                    $lastHealthError = $health.Detail
                }
                # Persistent stale data needs recovery even when the process is alive.
                # Three failed checks allow transient USB glitches to recover first.
                if ($failedHealthChecks -ge 3) {
                    if ($health.Component -eq 'driver') {
                        Stop-UnhealthyChild $driver 'driver' $health.Detail
                    } else {
                        Stop-UnhealthyChild $server 'upsd' $health.Detail
                    }
                    $failedHealthChecks = 0
                    $nextHealthCheck = (Get-Date).AddSeconds(30)
                }
            }
        }
        Start-Sleep -Seconds 3
    }
} catch {
    Write-ServerLog "Supervisor error: $_"
    throw
} finally {
    # Only terminate children owned by this supervisor. No UPS power commands.
    foreach ($process in @($server,$driver)) {
        if ($null -ne $process -and -not $process.HasExited) {
            Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
            $process.WaitForExit(5000) | Out-Null
        }
    }
    if ($null -ne $lock) { $lock.Dispose() }
}
