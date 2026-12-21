function Test-NutAdministrator {
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent()
    $principal = [Security.Principal.WindowsPrincipal]::new($identity)
    return $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}

function Restart-NutUsbDevice {
    [CmdletBinding(SupportsShouldProcess)]
    param([Parameter(Mandatory)][string]$Root)

    # Match the UPS itself, never its parent hub or unrelated USB devices.
    $devices = @(Get-PnpDevice -PresentOnly -ErrorAction Stop |
        Where-Object { $_.InstanceId -like 'USB\VID_0925&PID_1234\*' })
    if ($devices.Count -ne 1) {
        throw "Expected exactly one UPS USB device (0925:1234), found $($devices.Count)."
    }
    $instanceId = $devices[0].InstanceId
    if (-not $PSCmdlet.ShouldProcess($instanceId, 'Restart UPS USB device')) { return }
    if (-not (Test-NutAdministrator)) {
        throw 'USB recovery requires administrator rights. Run Start.cmd and accept the Windows UAC prompt.'
    }
    $stopFile = Join-Path $Root 'var\stop-server'
    if (Test-Path -LiteralPath $stopFile) { throw 'USB recovery was cancelled.' }
    $logDir = Join-Path $Root 'logs'
    $options = @{
        FilePath = "$env:SystemRoot\System32\pnputil.exe"
        ArgumentList = '/restart-device "{0}"' -f $instanceId
        WindowStyle = 'Hidden'
        PassThru = $true
        RedirectStandardOutput = Join-Path $logDir 'usb-restart.stdout.log'
        RedirectStandardError = Join-Path $logDir 'usb-restart.stderr.log'
    }
    $process = Start-Process @options
    try {
        $deadline = (Get-Date).AddSeconds(60)
        while (-not $process.WaitForExit(500)) {
            if (Test-Path -LiteralPath $stopFile) { throw 'USB recovery was cancelled.' }
            if ((Get-Date) -ge $deadline) { throw 'USB device restart timed out after 60 seconds.' }
        }
        if ($process.ExitCode -eq 3010) { throw 'Windows reports that USB device restart requires a computer reboot.' }
        if ($process.ExitCode -ne 0) {
            throw "pnputil failed (exit $($process.ExitCode)); see logs\usb-restart.*.log."
        }
        # Allow Windows to reopen the interface, while keeping Stop responsive.
        for ($i = 0; $i -lt 10; $i++) {
            if (Test-Path -LiteralPath $stopFile) { throw 'USB recovery was cancelled.' }
            Start-Sleep -Milliseconds 500
        }
        return $instanceId
    } finally {
        if (-not $process.HasExited) { $process.Kill(); $process.WaitForExit(5000) | Out-Null }
        $process.Dispose()
    }
}
