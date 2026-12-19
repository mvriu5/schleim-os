param([ipaddress]$Adresse=$(if(Test-Path -LiteralPath "$PSScriptRoot/.firetv-ip"){(Get-Content -Raw -LiteralPath "$PSScriptRoot/.firetv-ip").Trim()}else{throw "Bitte -Adresse mit der IP des Fire TV angeben."}))
$ErrorActionPreference = 'Stop'
$adb = Join-Path $PSScriptRoot '.tools\platform-tools\adb.exe'
$device = "$($Adresse.IPAddressToString):5555"

function Invoke-FireDnsCommand {
    $result = & $adb -s $device shell @args
    if ($LASTEXITCODE -ne 0) { throw 'ADB-Aufruf fehlgeschlagen. Verbindung zum Stick pruefen.' }
    return ($result -join "`n").Trim()
}

if ((Invoke-FireDnsCommand getprop ro.product.model) -cne 'AFTSSS') {
    throw 'Unerwartetes Modell. Keine Einstellungen geaendert.'
}
$mode = Invoke-FireDnsCommand settings get global private_dns_mode
$hostNameValue = Invoke-FireDnsCommand settings get global private_dns_specifier
if ($mode -cne 'hostname' -or $hostNameValue -cne 'dns.adguard-dns.com') {
    throw 'DNS-Einstellungen haben sich geaendert. Keine Einstellungen geaendert.'
}

Invoke-FireDnsCommand settings delete global private_dns_mode
Invoke-FireDnsCommand settings delete global private_dns_specifier
$mode = Invoke-FireDnsCommand settings get global private_dns_mode
$hostNameValue = Invoke-FireDnsCommand settings get global private_dns_specifier
if ($mode -cne 'null' -or $hostNameValue -cne 'null') {
    throw 'DNS-Werte konnten nicht vollstaendig zurueckgesetzt werden.'
}
Write-Output 'Beide DNS-Werte sind wieder auf dem Systemstandard.'
