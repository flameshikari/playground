[CmdletBinding()]
param([string]$Root)
$ErrorActionPreference = 'Stop'
if (-not $Root) { $Root = Split-Path $PSScriptRoot -Parent }
$users = Join-Path $Root 'etc\upsd.users'
if (Test-Path -LiteralPath $users) { return }
. (Join-Path $PSScriptRoot 'Nut-Health.ps1')
$upsName = Get-NutUpsName -Root $Root
function New-NutPassword {
    $bytes = New-Object byte[] 24
    $random = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $random.GetBytes($bytes) } finally { $random.Dispose() }
    return [Convert]::ToBase64String($bytes)
}
$clientPassword = New-NutPassword
$haPassword = New-NutPassword
$content = "[winnut]`n    password = $clientPassword`n    upsmon secondary`n`n[homeassistant]`n    password = $haPassword`n"
$state = Join-Path $Root 'var'
New-Item -ItemType Directory -Force $state | Out-Null
$credentialsFile = Join-Path $state 'client-credentials.json'
[IO.File]::WriteAllText($users, $content, [Text.Encoding]::ASCII)
@{ Server='127.0.0.1'; Port=3493; UPS=$upsName; Username='winnut'; Password=$clientPassword; HomeAssistantUsername='homeassistant'; HomeAssistantPassword=$haPassword } |
    ConvertTo-Json | Set-Content -LiteralPath $credentialsFile -Encoding UTF8
# These files contain real credentials and never belong in the repository or portable archive.
$identity = [Security.Principal.WindowsIdentity]::GetCurrent().User
foreach ($path in @($users,$credentialsFile)) {
    $acl = Get-Acl -LiteralPath $path
    $acl.SetAccessRuleProtection($true,$false)
    foreach ($sid in @('S-1-5-18','S-1-5-32-544',$identity.Value)) {
        $rule = New-Object Security.AccessControl.FileSystemAccessRule(
            [Security.Principal.SecurityIdentifier]::new($sid), 'FullControl', 'Allow')
        $acl.AddAccessRule($rule)
    }
    Set-Acl -LiteralPath $path -AclObject $acl
}
Write-Host "Generated NUT accounts. Connection details: $credentialsFile"
