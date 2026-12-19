param([ipaddress]$Adresse=$(if(Test-Path -LiteralPath "$PSScriptRoot/.firetv-ip"){(Get-Content -Raw -LiteralPath "$PSScriptRoot/.firetv-ip").Trim()}else{throw "Bitte -Adresse mit der IP des Fire TV angeben."}))
Set-Location $PSScriptRoot
$adb=".tools/platform-tools/adb.exe"
$device="$($Adresse.IPAddressToString):5555"
& $adb connect $device
if ((& $adb -s $device shell getprop ro.product.model) -ne 'AFTSSS') {throw 'Bitte den Stick verbinden und die ADB-Anfrage bestaetigen.'}
foreach ($package in 'com.amazon.neo.minerva','com.amazon.neo.minerva.logcat','com.amazon.wirelessmetrics.service','com.amazon.tv.fw.metrics') {
    & $adb -s $device shell pm default-state --user 0 $package
    if ($LASTEXITCODE) {throw "Fehler bei $package"}
}
