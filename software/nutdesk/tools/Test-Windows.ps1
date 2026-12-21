param([Parameter(Mandatory)][string]$BuildDirectory)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$powerShell="$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe"
$checks=@(
    @{File=(Join-Path $root 'client\tools\tests\Test-SystemBatteryIcons.ps1');Args=@('-BuildDirectory',$BuildDirectory)},
    @{File=(Join-Path $PSScriptRoot 'Test-ClientService.ps1');Args=@('-BuildDirectory',$BuildDirectory)},
    @{File=(Join-Path $root 'service\tests\Test-NutService.ps1');Args=@()},
    @{File=(Join-Path $root 'service\tests\Test-NutRecovery.ps1');Args=@()},
    @{File=(Join-Path $root 'service\tests\Test-NutControl.ps1');Args=@()},
    @{File=(Join-Path $root 'service\tests\Test-NutServiceEnvironment.ps1');Args=@()}
)
foreach($check in $checks) {
    & $powerShell -NoProfile -Sta -ExecutionPolicy Bypass -File $check.File @($check.Args)
    if($LASTEXITCODE -ne 0){throw "Check failed: $($check.File)"}
}
