<#
.SYNOPSIS
Connects this PC to a phone with wireless debugging, pairing them first if needed.

.DESCRIPTION
Finds the phone on the network, so there's no port to type. If the phone doesn't trust this PC, asks
for the 6-digit pairing code. Finding phones needs a recent adb (SDK Platform-Tools).

.PARAMETER Address
The IP address and port shown by PortPeek, such as 192.168.1.20:39341. Only needed if the phone isn't found.

.PARAMETER Adb
The adb.exe to use. By default, the newest one on the PATH or in the Android SDK.

.PARAMETER KeepOpen
For a desktop shortcut: leaves time to read the result before the window closes.

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\connect.ps1
#>
param(
    [ValidatePattern('^\d{1,3}(\.\d{1,3}){3}:\d{1,5}$')]
    [string]$Address,
    [string]$Adb,
    [switch]$KeepOpen
)

# An older adb server that's already running can't look phones up, and takes 11 seconds to say so.
# Restarting it would drop its connections, so look phones up with a second server. Both use the same key.
$lookupArgs = '-P', '15037'

function Invoke-Adb {
    # PowerShell 5.1 turns stderr lines into error records, so make everything plain text
    & $script:adbPath @args 2>&1 | ForEach-Object { "$_" }
}

function Find-Adb {
    $paths = @(Get-Command adb.exe -All -CommandType Application -ErrorAction SilentlyContinue | ForEach-Object { $_.Source })
    foreach ($sdk in $env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk") {
        if ($sdk) { $paths += Join-Path $sdk 'platform-tools\adb.exe' }
    }
    $paths | Where-Object { Test-Path $_ } | Select-Object -Unique | Sort-Object -Descending {
        if ("$(& $_ version)" -cmatch 'Version (\d+\.\d+\.\d+)') { [version]$Matches[1] } else { [version]'0.0' }
    } | Select-Object -First 1
}

# Phones advertising a service: 'connect', or 'pairing' while the pairing dialog is open
function Find-Service([string]$Type, [string]$Ip, [int]$Seconds) {
    $clock = [Diagnostics.Stopwatch]::StartNew()
    do {
        $found = @(Invoke-Adb @lookupArgs mdns services |
            Where-Object { $_ -match "^(\S+)\s+_adb-tls-$Type\._tcp\.?\s+((\d+(?:\.\d+){3}):\d+)" } |
            ForEach-Object { [pscustomobject]@{ Name = $Matches[1]; Address = $Matches[2]; Ip = $Matches[3] } } |
            Where-Object { -not $Ip -or $_.Ip -eq $Ip } |
            Sort-Object Address -Unique)
        if ($found) { return $found }
        Start-Sleep -Milliseconds 500
    } while ($clock.Elapsed.TotalSeconds -lt $Seconds)
}

function Test-Reachable([string]$Target) {
    $ip, $port = $Target -split ':'
    $client = New-Object Net.Sockets.TcpClient
    try { $client.ConnectAsync($ip, [int]$port).Wait(4000) -and $client.Connected }
    catch { $false }
    finally { $client.Close() }
}

# Uses the normal adb server, so the phone stays connected after this script ends
function Connect-Phone([string]$Target) {
    Write-Host 'Connecting...'
    Invoke-Adb connect $Target | ForEach-Object { Write-Host "  adb: $_" }
    "$(Invoke-Adb -s $Target get-state)".Trim() -eq 'device'
}

function Register-Pc([string]$Ip) {
    Write-Host "`nThe phone at $Ip doesn't trust this PC yet. On that phone, open Wireless debugging and tap"
    Write-Host "'Pair device with pairing code'. Keep that dialog open.`n"
    for ($try = 1; $try -le 3; $try++) {
        $code = (Read-Host 'Pairing code').Trim()
        if ($code -notmatch '^\d{6}$') { Write-Host 'The code is 6 digits.'; continue }

        # Looked up after the code is typed: each new dialog has a new port
        $service = $null
        if ($script:canLookup) {
            Write-Host 'Looking for the pairing port (up to 10 seconds)...'
            $service = Find-Service pairing $Ip 10 | Select-Object -First 1
        }
        if ($service) { $target = $service.Address }
        else {
            $port = (Read-Host "Couldn't find the pairing port. Type the port shown in the dialog").Trim()
            if ($port -notmatch '^\d{1,5}$') { Write-Host "That isn't a port."; continue }
            $target = "${Ip}:$port"
        }
        Write-Host "Pairing with $target..."
        $result = "$(Invoke-Adb @lookupArgs pair $target $code)"
        if ($result -match 'Successfully paired') { Write-Host 'Paired.'; return $true }
        Write-Host "Pairing failed: $result"
        Write-Host 'If the dialog has closed, open it again and use the new code.'
    }
    $false
}

# The addresses to connect to. Asks only if there's more than one phone
function Select-Phone($Phones) {
    if ($Phones.Count -eq 1) {
        Write-Host "Found $($Phones[0].Name) at $($Phones[0].Address)"
        return $Phones[0].Address
    }
    $devices = @(Invoke-Adb devices -l)
    Write-Host "`nFound $($Phones.Count) phones. The IP address is the one PortPeek shows on each phone."
    for ($i = 0; $i -lt $Phones.Count; $i++) {
        $phone = $Phones[$i]
        # adb may have connected by itself, and then lists the phone by name instead of address
        $line = $devices | Where-Object { $_ -match '\sdevice\b' -and ($_.StartsWith("$($phone.Address) ") -or $_.StartsWith("$($phone.Name).")) } | Select-Object -First 1
        $note = if (-not $line) { '' } elseif ($line -match 'model:(\S+)') { "  $($Matches[1]), already connected" } else { '  already connected' }
        Write-Host "  $($i + 1). $($phone.Address)$note"
    }
    while ($true) {
        $choice = "$(Read-Host 'Type a number, or press Enter to connect them all')".Trim()
        if (-not $choice) { return $Phones | ForEach-Object { $_.Address } }
        if ($choice -match '^\d{1,3}$' -and [int]$choice -ge 1 -and [int]$choice -le $Phones.Count) {
            return $Phones[[int]$choice - 1].Address
        }
        Write-Host "That isn't in the list."
    }
}

# A phone can have wireless debugging on without announcing it, so nothing found doesn't mean it's off
function Read-Address {
    Write-Host "`nNo phone announced itself. Check that wireless debugging is on, and that the phone is on this Wi-Fi."
    Write-Host "If it is, type the address and port PortPeek shows, such as 192.168.1.20:39341."
    while ($true) {
        $typed = "$(Read-Host 'Address, or press Enter to stop')".Trim()
        if (-not $typed) { return }
        if ($typed -match '^\d{1,3}(\.\d{1,3}){3}:\d{1,5}$') { return $typed }
        Write-Host "That isn't an address and port."
    }
}

function Connect-OrPair([string]$Target) {
    Write-Host "`nChecking that $Target answers..."
    if (-not (Test-Reachable $Target)) {
        Write-Host "Can't reach $Target. The port may have changed, or the phone may be on another network."
        return $false
    }
    $ok = Connect-Phone $Target
    if (-not $ok -and (Register-Pc ($Target -split ':')[0])) { $ok = Connect-Phone $Target }
    if ($ok) { Write-Host "Connected to $Target" } else { Write-Host "Couldn't connect to $Target." }
    $ok
}

$script:adbPath = if ($Adb) { $Adb } else { Find-Adb }
$connected = $false
try {
    if (-not $script:adbPath -or -not (Test-Path $script:adbPath)) {
        Write-Host "Couldn't find adb. Install Android SDK Platform-Tools, or pass its path with -Adb."
        exit 1
    }
    $version = if ("$(Invoke-Adb version)" -cmatch 'Version (\d+\.\d+\.\d+)') { $Matches[1] } else { 'unknown version' }
    Write-Host "Using adb $version from $script:adbPath"
    Write-Host 'Starting phone lookup...'
    $script:canLookup = "$(Invoke-Adb @lookupArgs mdns check)" -match 'mdns daemon version'

    $targets = @($Address)
    if (-not $Address) {
        $phones = @()
        if ($script:canLookup) {
            Write-Host 'Looking for phones on this network (up to 10 seconds)...'
            $phones = @(Find-Service connect '' 10)
            if ($phones) {
                # Phones don't all answer at once, so give any others a moment
                Start-Sleep -Seconds 2
                $phones = @(Find-Service connect '' 2)
            }
            # A phone's old port can still be listed after wireless debugging is switched off and on
            if ($phones.Count -gt 1) { $phones = @($phones | Where-Object { Test-Reachable $_.Address }) }
        } else {
            Write-Host "This adb can't look for phones. Updating SDK Platform-Tools fixes that."
        }
        $targets = @(if ($phones) { Select-Phone $phones } else { Read-Address })
        if (-not $targets) { exit 1 }
    }

    $failed = @($targets | Where-Object { -not (Connect-OrPair $_) })
    $connected = $failed.Count -eq 0
    if (-not $connected) { exit 1 }
}
finally {
    if ($script:adbPath -and (Test-Path $script:adbPath)) { Invoke-Adb @lookupArgs kill-server | Out-Null }
    if ($KeepOpen) {
        if ($connected) { Start-Sleep -Seconds 3 } else { Read-Host 'Press Enter to close' | Out-Null }
    }
}
