$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$jdk = Join-Path (Get-ChildItem (Join-Path $root '.tools/jdk*') -Directory | Select-Object -First 1).FullName 'bin'
$android = Join-Path $root '.tools/android-34/android.jar'
$json = Join-Path $root 'out/json.jar'
if (!(Test-Path $json)) { throw 'Place Maven org.json:json:20240303 in out/json.jar before running this offline test.' }
$classes = Join-Path $root 'out/launcher-tests'
New-Item -ItemType Directory -Force $classes | Out-Null
$sources = @('Launcher','GridNavigation','Recommendations','Motion','Transition','Prefetch') | ForEach-Object {Join-Path $root "src/$_.java"}
$sources += Join-Path $PSScriptRoot 'RecommendationsTest.java'
$sources += Get-ChildItem "$PSScriptRoot/launcher/*.java" | ForEach-Object { $_.FullName }
& "$jdk/javac.exe" -encoding UTF-8 -cp "$json;$android" -d $classes @sources
if ($LASTEXITCODE) { throw 'Launcher compilation failed' }
& "$jdk/java.exe" -ea -cp "$classes;$json;$android" de.schleimos.tv.LauncherTest
if ($LASTEXITCODE) { throw 'Launcher regression failed' }
& "$jdk/java.exe" -ea -cp "$classes;$json;$android" de.schleimos.tv.RecommendationsTest
if ($LASTEXITCODE) { throw 'Recommendations regression failed' }
