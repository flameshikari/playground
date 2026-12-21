[CmdletBinding()]
param(
    [string]$BuildRoot="$env:LOCALAPPDATA\NutDesk-unified-build",
    [string]$RuntimeArchive,
    [switch]$ClientOnly,
    [switch]$SkipTests
)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$client=Join-Path $root 'client'
if(!(Test-Path (Join-Path $client 'NutDesk.sln'))){throw 'Run ./prepare.sh before building.'}
$vswhere="${env:ProgramFiles(x86)}\Microsoft Visual Studio\Installer\vswhere.exe"
$msbuild=& $vswhere -latest -products '*' -requires Microsoft.Component.MSBuild -find 'MSBuild\**\Bin\MSBuild.exe' | Select-Object -First 1
if(!$msbuild){throw 'Visual Studio Build Tools with MSBuild and C# desktop tools are required.'}
$stage=Join-Path $BuildRoot 'client'
$sourcePath=[IO.Path]::GetFullPath($client).TrimEnd('\')
$stagePath=[IO.Path]::GetFullPath($stage).TrimEnd('\')
if($stagePath -eq $sourcePath -or $stagePath.StartsWith($sourcePath+'\',[StringComparison]::OrdinalIgnoreCase) -or $sourcePath.StartsWith($stagePath+'\',[StringComparison]::OrdinalIgnoreCase)){throw 'BuildRoot must be outside the prepared source checkout.'}
New-Item -ItemType Directory -Force $BuildRoot | Out-Null
& robocopy $client $stage /MIR /XD .git bin obj /NFL /NDL /NJH /NJS /NP | Out-Null
if($LASTEXITCODE -ge 8){throw "Source staging failed ($LASTEXITCODE)."}
$satellite=Join-Path $BuildRoot 'RoslynSatelliteAssemblies.targets'
Copy-Item (Join-Path $PSScriptRoot 'RoslynSatelliteAssemblies.targets') $satellite -Force
& $msbuild (Join-Path $stage 'NutDesk.sln') -t:Restore -nologo -verbosity:minimal
if($LASTEXITCODE -ne 0){throw 'Dependency restore failed.'}
# WPF creates a temporary project that does not import the NuGet targeting-pack targets.
# Pass the restored reference root globally so that temporary project sees the same .NET 4.8 assemblies.
$assets=Get-Content (Join-Path $stage 'src\NutDesk\obj\project.assets.json') -Raw | ConvertFrom-Json
$referenceRoot=$null
foreach($folder in $assets.packageFolders.PSObject.Properties.Name) {
    $candidate=Join-Path $folder 'microsoft.netframework.referenceassemblies.net48\1.0.3\build'
    if(Test-Path (Join-Path $candidate '.NETFramework\v4.8\PresentationFramework.dll')){$referenceRoot=$candidate;break}
}
if(!$referenceRoot){throw 'Restored .NET Framework 4.8 reference assemblies were not found.'}
& $msbuild (Join-Path $stage 'NutDesk.sln') -p:Configuration=Release "-p:TargetFrameworkRootPath=$referenceRoot" -p:GenerateSatelliteAssembliesForCore=true "-p:CustomAfterMicrosoftCommonTargets=$satellite" -nologo -verbosity:minimal
if($LASTEXITCODE -ne 0){throw 'Client build failed.'}
$release=Join-Path $stage 'src\NutDesk\bin\Release'
if(!$SkipTests){& (Join-Path $PSScriptRoot 'Test-Windows.ps1') -BuildDirectory $release}
if($ClientOnly){Write-Output "Client build: $release";return}
if($RuntimeArchive){& (Join-Path $PSScriptRoot 'Import-Runtime.ps1') -Archive $RuntimeArchive}
$runtime=Join-Path $root 'local\runtime'
$lock=Get-Content (Join-Path $root 'runtime.lock.json') -Raw | ConvertFrom-Json
foreach($file in $lock.files.PSObject.Properties) {
    $path=Join-Path $runtime $file.Name.Replace('/','\')
    if(!(Test-Path $path) -or (Get-FileHash $path -Algorithm SHA256).Hash -ne $file.Value){throw "Missing or changed runtime dependency: $($file.Name). Supply -RuntimeArchive from a previous unified package."}
}
$distribution=Join-Path $root 'dist'
$package=Join-Path $distribution 'NutDesk'
if(Test-Path $package){Remove-Item -LiteralPath $package -Recurse -Force}
New-Item -ItemType Directory -Force $package | Out-Null
Get-ChildItem $release | Copy-Item -Destination $package -Recurse
Get-ChildItem $package -Recurse -File | Where-Object Extension -in @('.xml','.pdb') | Remove-Item
Copy-Item (Join-Path $client 'LICENSE') (Join-Path $package 'LICENSE.txt')
$service=Join-Path $package 'service'
# Package the templates and verified runtime files only. A local installation
# can contain account files, incident reports and private build metadata.
$sourceService=Join-Path $root 'service'
$templates=@('NutService.xml','LICENSE.NUT.txt','WinSW-LICENSE.txt',
    'Install-Service.cmd','Uninstall-Service.cmd','Start.cmd','Stop.cmd',
    'etc\nut.conf','etc\ups.conf','etc\upsd.conf','etc\upsd.users.example')
foreach($folder in @('scripts','tests')) {
    $templates+=@(Get-ChildItem (Join-Path $sourceService $folder) -File -Filter '*.ps1' |
        ForEach-Object { Join-Path $folder $_.Name })
}
foreach($relative in $templates) {
    $target=Join-Path $service $relative
    New-Item -ItemType Directory -Force (Split-Path $target -Parent) | Out-Null
    Copy-Item -LiteralPath (Join-Path $sourceService $relative) -Destination $target
}
foreach($file in $lock.files.PSObject.Properties) {
    $target=Join-Path $service $file.Name
    New-Item -ItemType Directory -Force (Split-Path $target -Parent) | Out-Null
    Copy-Item -LiteralPath (Join-Path $runtime $file.Name) -Destination $target
}
$lock.nut | ConvertTo-Json -Depth 8 | Set-Content (Join-Path $service 'NUT-BUILD.json') -Encoding UTF8
Copy-Item (Join-Path $root 'README.md') (Join-Path $package 'README-unified.md')
Add-Type -AssemblyName System.IO.Compression,System.IO.Compression.FileSystem
$archive=Join-Path $distribution 'NutDesk-unified-portable.zip'
if(Test-Path $archive){Remove-Item -LiteralPath $archive -Force}
$zip=[IO.Compression.ZipFile]::Open($archive,[IO.Compression.ZipArchiveMode]::Create)
try {
    foreach($file in Get-ChildItem $package -Recurse -File) {
        $relative='NutDesk/'+$file.FullName.Substring($package.Length+1).Replace('\','/')
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,$file.FullName,$relative,[IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally {$zip.Dispose()}
$hash=(Get-FileHash $archive -Algorithm SHA256).Hash.ToLowerInvariant()
[IO.File]::WriteAllText("$archive.sha256","$hash  NutDesk-unified-portable.zip`n",[Text.Encoding]::ASCII)
Write-Output "Unified package: $archive"
