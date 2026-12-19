[CmdletBinding(SupportsShouldProcess=$true)]
param([ipaddress]$Adresse=$(if(Test-Path -LiteralPath "$PSScriptRoot/.firetv-ip"){(Get-Content -Raw -LiteralPath "$PSScriptRoot/.firetv-ip").Trim()}else{throw "Bitte -Adresse mit der IP des Fire TV angeben."}), [switch]$NurFotos)

$ErrorActionPreference='Stop'
$adb=Join-Path $PSScriptRoot '.tools/platform-tools/adb.exe'
$device="$($Adresse.IPAddressToString):5555"
$packages=@(
    'com.amazon.shoptv.client',
    'com.amazon.shoptv.firetv.client',
    'com.amazon.tv.acr',
    'com.amazon.bueller.photos',
    'com.amazon.kso.blackbird',
    'com.amazon.sneakpeek',
    'com.amazon.tv.releasenotes',
    'com.amazon.perfc',
    'com.amazon.dp.logger',
    'com.amazon.ceviche'
)
if ($NurFotos) { $packages=@('com.amazon.bueller.photos') }

function Invoke-StickReadOrRestore {
    $result=& $adb -s $device shell @args
    if ($LASTEXITCODE) {throw "ADB-Fehler bei $args"}
    $result
}
& $adb connect $device
if ($LASTEXITCODE) {throw 'Keine Verbindung zum Fire TV.'}
try {
    if ((Invoke-StickReadOrRestore getprop ro.product.model) -ne 'AFTSSS' -or
        (Invoke-StickReadOrRestore getprop ro.build.version.sdk) -ne '28' -or
        !(Invoke-StickReadOrRestore pm path de.schleimos.tv)) {throw 'Bitte den richtigen Stick verbinden.'}
    foreach ($package in $packages) {
        $state=Invoke-StickReadOrRestore dumpsys package $package
        if (!($state | Select-String 'User 0:.*installed=true.*enabled=3\b')) {
            Write-Output "Unveraendert $package"
            continue
        }
        if ($PSCmdlet.ShouldProcess($package, 'Paket auf Systemstandard zuruecksetzen')) {
            Invoke-StickReadOrRestore pm default-state --user 0 $package
            $after=Invoke-StickReadOrRestore dumpsys package $package
            if (!($after | Select-String 'User 0:.*installed=true.*enabled=0\b')) {
                throw "Bitte den Status von $package pruefen."
            }
        }
    }
} finally {
    & $adb disconnect $device
}

