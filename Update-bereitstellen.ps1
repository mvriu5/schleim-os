# Verify a release for Fire OS 7 and prepare the exact APK for local upload.
# This script makes no network requests and never accesses the signing key.
param([string]$Apk = (Join-Path $PSScriptRoot 'SchleimOS.apk'))
$ErrorActionPreference = 'Stop'
$file = Get-Item -LiteralPath $Apk
if ($file -isnot [IO.FileInfo] -or $file.Length -le 0 -or $file.Length -gt 8MB) {
    throw 'Bitte eine APK mit maximal 8 MiB angeben.'
}
$jdk = Get-ChildItem (Join-Path $PSScriptRoot '.tools/jdk*') -Directory | Select-Object -First 1
$java = Join-Path $jdk.FullName 'bin/java.exe'
$tools = Join-Path $PSScriptRoot '.tools/android-14'
$signerTool = Join-Path $tools 'lib/apksigner.jar'
# Public SHA-256 fingerprint of the original SchleimOS release certificate.
$trusted = '92cee2d13195c4bfe2931c040dd6520cef0b5239383f1c6a23df6b28ddaf84dc'
$hash = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash
$signature = & $java -jar $signerTool verify --verbose --print-certs --min-sdk-version 28 --max-sdk-version 28 $file.FullName
if ($LASTEXITCODE -ne 0 -or $signature -notcontains 'Number of signers: 1' -or
    $signature -notcontains "Signer #1 certificate SHA-256 digest: $trusted") {
    throw 'Die Signatur ist ungueltig oder gehoert nicht zum SchleimOS-Projekt.'
}
$badging = & (Join-Path $tools 'aapt.exe') dump badging $file.FullName
if ($LASTEXITCODE -ne 0 -or $badging[0] -notmatch "^package: name='de[.]schleimos[.]tv' versionCode='([0-9]+)'") {
    throw 'Die APK ist kein SchleimOS-Paket.'
}
$version = [long]$Matches[1]
$sdk = $badging | Where-Object { $_ -like 'sdkVersion:*' } | Select-Object -First 1
if (!$sdk -or $sdk -notmatch "^sdkVersion:'([0-9]+)'$" -or [int]$Matches[1] -gt 28) {
    throw 'Die APK ist nicht mit Fire OS 7 kompatibel.'
}
$folder = Join-Path $PSScriptRoot 'out/updates'
[IO.Directory]::CreateDirectory($folder) | Out-Null
$release = Join-Path $folder "SchleimOS-$version-$($hash.Substring(0,12)).apk"
if (!(Test-Path -LiteralPath $release)) {
    [IO.File]::Copy($file.FullName, $release, $false)
}
if ((Get-FileHash -LiteralPath $release -Algorithm SHA256).Hash -ne $hash) {
    throw 'Die Datei wurde geaendert. Bitte nicht hochladen.'
}
Write-Output "Gepruefter Build $version fuer den Upload mit der gekoppelten Fernbedienung"
Write-Output $release
Write-Output "SHA-256 $hash"
