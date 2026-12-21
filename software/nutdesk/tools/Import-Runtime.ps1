param([Parameter(Mandatory)][string]$Archive)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$lock=Get-Content (Join-Path $root 'runtime.lock.json') -Raw | ConvertFrom-Json
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=[IO.Compression.ZipFile]::OpenRead((Resolve-Path $Archive).ProviderPath)
$cache=Join-Path $root 'local\runtime'
$temporary=Join-Path $root ('local\runtime-import-'+[Guid]::NewGuid().ToString('N'))
try {
    foreach($file in $lock.files.PSObject.Properties) {
        $relative=$file.Name.Replace('\','/')
        $entry=@($zip.Entries | Where-Object {$_.FullName.Replace('\','/') -eq $relative -or $_.FullName.Replace('\','/').EndsWith('/service/'+$relative)})
        if($entry.Count -ne 1){throw "Runtime archive does not contain one unambiguous entry: $relative"}
        $target=Join-Path $temporary $relative.Replace('/','\')
        New-Item -ItemType Directory -Force (Split-Path $target -Parent) | Out-Null
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry[0],$target)
        if((Get-FileHash $target -Algorithm SHA256).Hash -ne $file.Value){throw "Runtime hash mismatch: $relative"}
    }
    New-Item -ItemType Directory -Force $cache | Out-Null
    Copy-Item (Join-Path $temporary '*') $cache -Recurse -Force
    Write-Output 'Imported verified NUT runtime. No UPS accounts or user settings imported.'
} finally {
    $zip.Dispose()
    Remove-Item -LiteralPath $temporary -Recurse -Force -ErrorAction SilentlyContinue
}
