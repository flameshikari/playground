function Get-NutUpsName {
    param([Parameter(Mandatory)][string]$Root)
    $names = @(foreach ($line in Get-Content -LiteralPath (Join-Path $Root 'etc\ups.conf') -ErrorAction Stop) {
        if ($line -match '^\s*\[([^\]]+)\]') { $Matches[1].Trim() }
    })
    if ($names.Count -ne 1 -or $names[0] -notmatch '^[a-zA-Z0-9_.-]+$') {
        throw 'Expected a single UPS section in ups.conf.'
    }
    return $names[0]
}

# Query the actual UPS data, rather than just checking that a process exists.
function Get-NutHealth {
    param([int]$Port = 3493, [string]$Root = (Split-Path $PSScriptRoot -Parent))
    $client = [Net.Sockets.TcpClient]::new()
    $reader = $null
    try {
        $upsName = Get-NutUpsName -Root $Root
        $connect = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
        try {
            if (-not $connect.AsyncWaitHandle.WaitOne(2000)) { throw 'TCP connection timeout' }
            $client.EndConnect($connect)
        } finally { $connect.AsyncWaitHandle.Close() }
        $stream = $client.GetStream()
        $stream.ReadTimeout = 2000
        $stream.WriteTimeout = 2000
        $request = [Text.Encoding]::ASCII.GetBytes("GET VAR $upsName ups.status`n")
        $stream.Write($request, 0, $request.Length)
        $reader = [IO.StreamReader]::new($stream, [Text.Encoding]::ASCII)
        $reply = $reader.ReadLine()
        if ($reply -match ('^VAR ' + [regex]::Escape($upsName) + ' ups\.status "([^"]+)"$') -and $Matches[1] -notmatch '\bWAIT\b') {
            return @{ Healthy = $true; Detail = $reply }
        }
        return @{ Healthy = $false; Detail = "NUT reply: $reply" }
    } catch {
        return @{ Healthy = $false; Detail = "$_" }
    } finally {
        if ($null -ne $reader) { $reader.Dispose() }
        $client.Dispose()
    }
}
