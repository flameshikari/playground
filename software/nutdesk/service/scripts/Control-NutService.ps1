[CmdletBinding(SupportsShouldProcess)]
param(
    [Parameter(Mandatory)][ValidateSet('Install','Start','Stop','Restart')][string]$Action,
    [string]$Root
)
$ErrorActionPreference = 'Stop'
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
$Root = (Resolve-Path -LiteralPath $Root).Path
. (Join-Path $PSScriptRoot 'Nut-Usb.ps1')
. (Join-Path $PSScriptRoot 'Nut-Service.ps1')
if (-not $PSCmdlet.ShouldProcess("NutService at $Root", $Action)) { return }
if (-not (Test-NutAdministrator)) {
    $arguments = '-NoProfile -ExecutionPolicy Bypass -File "{0}" -Root "{1}" -Action {2}' -f $PSCommandPath, $Root, $Action
    $elevated = Start-Process "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe" -ArgumentList $arguments -Verb RunAs -PassThru
    $elevated.WaitForExit()
    exit $elevated.ExitCode
}
$logDir = Join-Path $Root 'logs'
New-Item -ItemType Directory -Force $logDir | Out-Null
$log = Join-Path $logDir 'management.log'
try {
    Add-Content -LiteralPath $log -Value "$(Get-Date -Format o) Requested: $Action"
    if ($Action -eq 'Install') {
        & (Join-Path $PSScriptRoot 'Deploy-NutService.ps1') -Root $Root
        if (-not $?) { throw 'Service installation failed.' }
    } else {
        $service = Get-NutWindowsService -Root $Root
        if ($null -eq $service) { throw 'NutService is not installed.' }
        if ($Action -in @('Stop','Restart') -and $service.Status -ne 'Stopped') {
            Stop-Service -Name $service.Name -ErrorAction Stop
            $service.WaitForStatus('Stopped', [TimeSpan]::FromSeconds(60))
        }
        if ($Action -in @('Start','Restart')) {
            Start-Service -Name $service.Name -ErrorAction Stop
            $service.WaitForStatus('Running', [TimeSpan]::FromSeconds(30))
        }
    }
    Add-Content -LiteralPath $log -Value "$(Get-Date -Format o) Completed: $Action"
} catch {
    Add-Content -LiteralPath $log -Value "$(Get-Date -Format o) Failed: $Action : $_"
    throw
}
