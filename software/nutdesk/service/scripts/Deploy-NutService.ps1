[CmdletBinding(SupportsShouldProcess)]
param([string]$Root)
$ErrorActionPreference = 'Stop'
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
$Root = (Resolve-Path -LiteralPath $Root).Path
. (Join-Path $PSScriptRoot 'Nut-Usb.ps1')
$expected = 'b5066b7bbdfba1293e5d15cda3caaea88fbeab35bd5b38c41c913d492aadfc4f'
function Read-NutFileHash([string]$Path) {
    $hash = [Security.Cryptography.SHA256]::Create()
    $stream = [IO.File]::OpenRead($Path)
    try { return [BitConverter]::ToString($hash.ComputeHash($stream)).Replace('-','').ToLowerInvariant() }
    finally { $stream.Dispose(); $hash.Dispose() }
}
$newWrapper = Join-Path $Root 'NutService.exe'
foreach ($file in @('NutService.exe','NutService.xml','bin\nutdrv_qx.exe','sbin\upsd.exe','scripts\Run-NutService.ps1','scripts\Watch-NutServer.ps1')) {
    if (-not (Test-Path -LiteralPath (Join-Path $Root $file) -PathType Leaf)) { throw "Missing bundled service file: $file" }
}
if ((Read-NutFileHash $newWrapper) -ne $expected) { throw 'Unexpected WinSW binary in bundled service.' }
$registered = Get-CimInstance Win32_Service -Filter "Name = 'NutService'"
$oldWrapper = if ($registered) { $registered.PathName.Trim('"') } else { $null }
$oldRoot = if ($oldWrapper) { Split-Path $oldWrapper -Parent } else { $null }
if (-not $oldRoot -or [IO.Path]::GetFullPath($oldRoot) -eq $Root) {
    if ($PSCmdlet.ShouldProcess($Root,'Install or update NutService')) {
        & (Join-Path $PSScriptRoot 'Manage-NutService.ps1') -Root $Root -Action Install
    }
    return
}
if ((Split-Path $oldWrapper -Leaf) -ne 'NutService.exe' -or
    (Read-NutFileHash $oldWrapper) -ne $expected) { throw 'Existing NutService is not the expected WinSW installation.' }
if (-not $PSCmdlet.ShouldProcess("$oldRoot -> $Root",'Move NutService, preserving existing UPS configuration and accounts')) { return }
if (-not (Test-NutAdministrator)) { throw 'Migration requires administrator rights.' }
$old = Get-Service NutService
$wasRunning = $old.Status -eq 'Running'
$oldDisposed = $false
$removed = $false
$firewall = @()
try {
    if ($old.Status -ne 'Stopped') { Stop-Service NutService; $old.WaitForStatus('Stopped',[TimeSpan]::FromSeconds(60)) }
    $old.Dispose(); $oldDisposed = $true
    $backup = Join-Path $Root ('backups\before-migration-' + (Get-Date -Format yyyyMMdd-HHmmss))
    New-Item -ItemType Directory -Force $backup | Out-Null
    foreach ($name in @('nut.conf','ups.conf','upsd.conf','upsd.users')) {
        $destination = Join-Path $Root "etc\$name"
        if (Test-Path -LiteralPath $destination) { Copy-Item -LiteralPath $destination -Destination $backup }
        $source = Join-Path $oldRoot "etc\$name"
        if (Test-Path -LiteralPath $source) { Copy-Item -LiteralPath $source -Destination $destination -Force }
    }
    # Account file contents stay local and keep the original service's protection.
    $sourceUsers = Join-Path $oldRoot 'etc\upsd.users'
    if (Test-Path $sourceUsers) { Set-Acl (Join-Path $Root 'etc\upsd.users') (Get-Acl $sourceUsers) }
    & $oldWrapper uninstall
    if ($LASTEXITCODE -ne 0) { throw 'Could not unregister the previous service.' }
    $removed = $true
    & (Join-Path $PSScriptRoot 'Manage-NutService.ps1') -Root $Root -Action Install
    if (-not $?) { throw 'New service installation failed.' }
    . (Join-Path $PSScriptRoot 'Nut-Health.ps1')
    $deadline = (Get-Date).AddSeconds(120)
    do {
        $health = Get-NutHealth -Root $Root
        if ($health.Healthy) { break }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    if (-not $health.Healthy) { throw "Bundled service did not restore fresh UPS data: $($health.Detail)" }
    $firewall = @(Get-NetFirewallApplicationFilter -Program (Join-Path $oldRoot 'sbin\upsd.exe') -ErrorAction SilentlyContinue)
    foreach ($filter in $firewall) { $filter | Set-NetFirewallApplicationFilter -Program (Join-Path $Root 'sbin\upsd.exe') | Out-Null }
    Write-Host "Service moved to $Root. Original files retained in $oldRoot."
} catch {
    if ($removed) {
        try {
            $current = Get-Service NutService -ErrorAction SilentlyContinue
            if ($current) {
                if ($current.Status -ne 'Stopped') { Stop-Service NutService; $current.WaitForStatus('Stopped',[TimeSpan]::FromSeconds(60)) }
                $current.Dispose()
                & $newWrapper uninstall
            }
            & $oldWrapper install
            if ($wasRunning) { Start-Service NutService }
            foreach ($filter in $firewall) { $filter | Set-NetFirewallApplicationFilter -Program (Join-Path $oldRoot 'sbin\upsd.exe') | Out-Null }
        } catch { Write-Warning "Automatic rollback failed: $_. Previous files remain in $oldRoot." }
    } elseif ($wasRunning) { Start-Service NutService -ErrorAction SilentlyContinue }
    throw
} finally { if (-not $oldDisposed) { $old.Dispose() } }
