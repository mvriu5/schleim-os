param([ipaddress]$Adresse=$(if(Test-Path -LiteralPath "$PSScriptRoot/.firetv-ip"){(Get-Content -Raw -LiteralPath "$PSScriptRoot/.firetv-ip").Trim()}else{throw "Bitte -Adresse mit der IP des Fire TV angeben."}))
$ErrorActionPreference="Stop"
Set-Location $PSScriptRoot
$adb=".tools/platform-tools/adb.exe"
$device="$($Adresse.IPAddressToString):5555"
Write-Host "Bitte die Debugging-Anfrage auf dem eigenen Fernseher bestaetigen."
& $adb connect $device
for ($n=0;$n -lt 30;$n++) {
    $state=& $adb -s $device get-state 2>$null
    if ($state -eq "device") {break}
    Start-Sleep -Seconds 2
}
if ($state -ne "device") {throw "Keine Verbindung. IP und ADB-Debugging pruefen."}
$model=& $adb -s $device shell getprop ro.product.model
$sdk=& $adb -s $device shell getprop ro.build.version.sdk
Write-Host "Fire TV $model (API $sdk)"
if ($model -notmatch '^AFT' -or $sdk -ne '28') {throw "Kein Fire TV mit Fire OS 7 erkannt."}
& $adb -s $device install -r SchleimOS.apk
if ($LASTEXITCODE) {throw "Installation fehlgeschlagen"}
& $adb -s $device shell am start -W -n de.schleimos.tv/.Home
if ($LASTEXITCODE) {throw "Start fehlgeschlagen"}
