param([string]$ScriptPath = (Join-Path (Split-Path $PSScriptRoot -Parent) 'scripts\Start-NutServer.ps1'))
$ErrorActionPreference = 'Stop'
$source = Get-Content -LiteralPath $ScriptPath -Raw
# Exercise the real environment initialization without starting any NUT processes.
$block = [regex]::Match($source, '(?ms)^\$env:NUT_CONFPATH =.*?(?=^\$logDir =)')
if (!$block.Success) { throw 'Environment initialization block not found.' }
$initialize = [scriptblock]::Create($block.Value)
$Root = 'C:\Example\NutService'
$originalPath = $env:PATH
$oldConf = $env:NUT_CONFPATH
$oldState = $env:NUT_STATEPATH
$oldPid = $env:NUT_ALTPIDPATH
try {
    $baseline = 'C:\Windows\System32;C:\Windows;D:\Other\bin'
    # Include historical duplicates with casing, quotes and trailing separators.
    $env:PATH = (($Root + '\bin;') * 500) + '"c:\example\nutservice\BIN\";' + $baseline
    & $initialize
    $expected = "$Root\bin;$baseline"
    if ($env:PATH -cne $expected) { throw 'Existing NUT duplicates were not removed, or unrelated PATH entries changed.' }
    for ($i = 0; $i -lt 2000; $i++) { & $initialize }
    if ($env:PATH -cne $expected) { throw 'Repeated recovery grows or changes PATH.' }
    if ($env:NUT_CONFPATH -ne "$Root\etc" -or $env:NUT_STATEPATH -ne "$Root\var" -or $env:NUT_ALTPIDPATH -ne "$Root\var") {
        throw 'NUT environment paths are incorrect.'
    }
    Write-Output "PASS: historical duplicates removed; PATH stable over 2000 recovery initializations ($($env:PATH.Length) characters); NUT paths correct."
} finally {
    $env:PATH = $originalPath
    $env:NUT_CONFPATH = $oldConf
    $env:NUT_STATEPATH = $oldState
    $env:NUT_ALTPIDPATH = $oldPid
}
