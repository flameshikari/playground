[CmdletBinding()]
param(
    [ValidateSet('Install', 'Uninstall', 'Validate')][string]$Action = 'Install',
    [string]$Root
)
$ErrorActionPreference = 'Stop'
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
$Root = (Resolve-Path -LiteralPath $Root).Path
. (Join-Path $PSScriptRoot 'Nut-Usb.ps1')
. (Join-Path $PSScriptRoot 'Nut-Service.ps1')
if ($Action -ne 'Validate' -and -not (Test-NutAdministrator)) {
    $arguments = '-NoProfile -ExecutionPolicy Bypass -File "{0}" -Root "{1}" -Action {2}' -f $PSCommandPath, $Root, $Action
    $process = Start-Process -FilePath "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe" -ArgumentList $arguments -Verb RunAs -WorkingDirectory $Root -PassThru
    $process.WaitForExit()
    exit $process.ExitCode
}
if ($Action -eq 'Install') { & (Join-Path $PSScriptRoot 'Initialize-NutConfig.ps1') -Root $Root }
$wrapper = Join-Path $Root 'NutService.exe'
foreach ($relative in @(
    'NutService.exe', 'NutService.xml', 'bin\nutdrv_qx.exe', 'sbin\upsd.exe',
    'scripts\Run-NutService.ps1', 'scripts\Start-NutServer.ps1', 'scripts\Stop-NutServer.ps1',
    'scripts\Watch-NutServer.ps1', 'scripts\Nut-Usb.ps1', 'scripts\Nut-Health.ps1', 'scripts\Nut-Service.ps1',
    'etc\ups.conf', 'etc\upsd.conf', 'etc\upsd.users'
)) {
    if (-not (Test-Path -LiteralPath (Join-Path $Root $relative) -PathType Leaf)) {
        throw "Required file not found: $relative"
    }
}
# WinSW 2.12.0 / WinSW.NET461.exe, downloaded from the official GitHub release.
$expectedHash = 'b5066b7bbdfba1293e5d15cda3caaea88fbeab35bd5b38c41c913d492aadfc4f'
if ((Get-FileHash -LiteralPath $wrapper -Algorithm SHA256).Hash -ne $expectedHash) {
    throw 'NutService.exe does not match the bundled WinSW 2.12.0 binary.'
}
[xml]$config = Get-Content -LiteralPath (Join-Path $Root 'NutService.xml') -Raw
if ($config.service.id -ne 'NutService') { throw 'Unexpected Windows service ID in NutService.xml.' }
$service = Get-NutWindowsService -Root $Root
if ($Action -eq 'Validate') {
    Write-Host 'Service files, WinSW checksum and XML: OK. No services changed.'
    return
}
function Invoke-Wrapper([string]$Command) {
    & $wrapper $Command
    if ($LASTEXITCODE -ne 0) { throw "WinSW $Command failed (exit $LASTEXITCODE). See logs\NutService.wrapper.log." }
}
if ($Action -eq 'Uninstall') {
    if ($null -eq $service) { Write-Host 'NutService is already uninstalled.'; return }
    if ($service.Status -ne 'Stopped') {
        Stop-Service -Name $service.Name -ErrorAction Stop
        $service.WaitForStatus('Stopped', [TimeSpan]::FromSeconds(45))
    }
    Invoke-Wrapper 'uninstall'
    Write-Host 'NutService uninstalled. Programs, configuration and logs were kept.'
    return
}
New-Item -ItemType Directory -Force (Join-Path $Root 'logs'), (Join-Path $Root 'var') | Out-Null
if ($null -ne $service -and $service.Status -ne 'Stopped') {
    Stop-Service -Name $service.Name -ErrorAction Stop
    $service.WaitForStatus('Stopped', [TimeSpan]::FromSeconds(45))
}
# Replace the standalone processes so there is only one owner of the UPS and watchdog.
& (Join-Path $PSScriptRoot 'Stop-NutServer.ps1') -Root $Root -BackendOnly
if ($null -eq $service) { Invoke-Wrapper 'install' }
Set-Service -Name NutService -StartupType Automatic -ErrorAction Stop
Start-Service -Name NutService -ErrorAction Stop
$service = Get-Service -Name NutService
$service.WaitForStatus('Running', [TimeSpan]::FromSeconds(30))
Write-Host 'NutService installed and started (LocalSystem, automatic startup).'
Write-Host 'UPS initialization may take up to 90 seconds; USB recovery remains enabled.'
Write-Host "Logs: $Root\logs"
