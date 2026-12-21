$ErrorActionPreference = 'Stop'
$serviceRoot = Split-Path $PSScriptRoot -Parent
$temporary = Join-Path ([IO.Path]::GetTempPath()) ('nut-control-test-' + [Guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Force (Join-Path $temporary 'scripts') | Out-Null
    Copy-Item (Join-Path $serviceRoot 'scripts\Control-NutService.ps1') (Join-Path $temporary 'scripts')
    Set-Content (Join-Path $temporary 'scripts\Nut-Usb.ps1') 'function Test-NutAdministrator { return $true }'
    Set-Content (Join-Path $temporary 'scripts\Nut-Service.ps1') @'
function Get-NutWindowsService {
    param($Root)
    $service = [pscustomobject]@{Name='NutService';Status='Running'}
    $service | Add-Member ScriptMethod WaitForStatus {param($State,$Timeout) $global:ControlWaits += $State}
    return $service
}
'@
    function global:Start-Service { param($Name,$ErrorAction) $global:ControlStarts++ }
    function global:Stop-Service { param($Name,$ErrorAction) $global:ControlStops++ }
    foreach ($action in @('Start','Stop','Restart')) {
        $global:ControlStarts = 0; $global:ControlStops = 0; $global:ControlWaits = @()
        & (Join-Path $temporary 'scripts\Control-NutService.ps1') -Root $temporary -Action $action
        $expectedStarts = [int]($action -in @('Start','Restart'))
        $expectedStops = [int]($action -in @('Stop','Restart'))
        if ($global:ControlStarts -ne $expectedStarts -or $global:ControlStops -ne $expectedStops) {
            throw "$action routed to incorrect service operations."
        }
        Write-Host "$action`: PASS"
    }
    $global:ControlStarts=0; $global:ControlStops=0
    & (Join-Path $temporary 'scripts\Control-NutService.ps1') -Root $temporary -Action Restart -WhatIf
    if ($global:ControlStarts -ne 0 -or $global:ControlStops -ne 0) { throw 'WhatIf changed service state.' }
    Write-Host 'WhatIf: PASS'
} finally {
    Remove-Item Function:\Start-Service,Function:\Stop-Service -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath $temporary -Recurse -Force -ErrorAction SilentlyContinue
}
