function Get-NutWindowsService {
    param([Parameter(Mandatory)][string]$Root)
    $info = Get-CimInstance Win32_Service -Filter "Name = 'NutService'" -ErrorAction Stop
    if ($null -eq $info) { return $null }
    $expected = [IO.Path]::GetFullPath((Join-Path $Root 'NutService.exe'))
    if ($info.PathName -ne $expected -and $info.PathName -ne ('"' + $expected + '"')) {
        throw "NutService is registered from another location: $($info.PathName). Uninstall it there first."
    }
    return Get-Service -Name NutService -ErrorAction Stop
}
