param([switch]$CatalogTest)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$env:JAVA_HOME=(Get-ChildItem .tools/jdk* -Directory | Select-Object -First 1).FullName
$env:Path="$env:JAVA_HOME\bin;$env:Path"
$bt="$PSScriptRoot\.tools\android-14"
$jar="$PSScriptRoot\.tools\android-34\android.jar"
function Invoke-BuildStep($exe) {
    & $exe @args
    if ($LASTEXITCODE) {throw "$exe failed"}
}
$dir="out/"+[Guid]::NewGuid().ToString()
New-Item -ItemType Directory -Force "$dir/classes" | Out-Null
& "$PSScriptRoot/build-ranking.ps1"
& "$PSScriptRoot/build-native.ps1" -OutputDir $dir
if(!$CatalogTest){Invoke-BuildStep java '-Djava.awt.headless=true' tools/PackUi.java "$dir/assets"}
if (!(Test-Path .tools/local.jks)) {
    [IO.File]::WriteAllText("$PSScriptRoot\.tools\local.pass",[Guid]::NewGuid().ToString('N'))
    Invoke-BuildStep keytool -genkeypair -keystore .tools/local.jks '-storepass:file' .tools/local.pass -alias local -keyalg RSA -validity 10000 -dname CN=SchleimOS
}
if($CatalogTest){
    $sources=@('src/CatalogIndex.java','src/CatalogRank.java','tests/CatalogTest.java')
    $apk='out/CatalogTest.apk'
    $manifest='tests/catalog/AndroidManifest.xml'
    New-Item -ItemType Directory -Force "$dir/assets" | Out-Null
}else{
    $sources=(Get-ChildItem src -File -Filter *.java).FullName
    $apk='SchleimOS.apk'
    $manifest='AndroidManifest.xml'
}
Invoke-BuildStep javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar;$bt\core-lambda-stubs.jar" -d "$dir/classes" @sources
$classes=(Get-ChildItem "$dir/classes" -Recurse -Filter *.class).FullName
Invoke-BuildStep "$bt/d8.bat" --lib $jar --min-api 25 --output $dir @classes
Invoke-BuildStep "$bt/aapt.exe" package -f -M $manifest -I $jar -S res -A "$dir/assets" -F "$dir/raw.apk"
Push-Location $dir
try {Invoke-BuildStep "$bt/aapt.exe" add raw.apk classes.dex lib/armeabi-v7a/libcatalog.so lib/arm64-v8a/libcatalog.so} finally {Pop-Location}
Invoke-BuildStep "$bt/zipalign.exe" 4 "$dir/raw.apk" "$dir/aligned.apk"
Invoke-BuildStep "$bt/apksigner.bat" sign --ks .tools/local.jks --ks-pass file:.tools/local.pass --out $apk "$dir/aligned.apk"
Invoke-BuildStep "$bt/apksigner.bat" verify --verbose $apk


