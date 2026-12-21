param([Parameter(Mandatory)][string]$BuildDirectory)
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.Windows.Forms
Add-Type -Path (Join-Path $PSScriptRoot 'ClientServiceTests.cs') -ReferencedAssemblies System.Windows.Forms
[ClientServiceTests]::Run((Join-Path $BuildDirectory 'NutDesk.exe'))
