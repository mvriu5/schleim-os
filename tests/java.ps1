$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$javaHome = Get-ChildItem (Join-Path $root '.tools/jdk*') -Directory | Select-Object -First 1
if (!$javaHome) { throw 'JDK missing in .tools' }
$jdk = Join-Path $javaHome.FullName 'bin'
$android = Join-Path $root '.tools/android-34/android.jar'
$classes = Join-Path $root 'out/jvm-tests'
New-Item -ItemType Directory -Force $classes | Out-Null

$sources = @('src/MediaCache.java', 'src/Pixels.java', 'tests/MediaCacheTest.java', 'src/Vault.java', 'tests/VaultTest.java',
    'src/GridNavigation.java', 'tests/GridNavigationTest.java',
    'src/FramePolicy.java', 'tests/FramePolicyTest.java',
    'src/Motion.java', 'src/Transition.java', 'src/Prefetch.java', 'tests/MotionTest.java') |
    ForEach-Object { Join-Path $root $_ }
& "$jdk/javac.exe" -encoding UTF-8 -cp $android -d $classes @sources
if ($LASTEXITCODE) { throw 'Java compilation failed' }

foreach ($test in 'MediaCacheTest', 'VaultTest', 'GridNavigationTest', 'FramePolicyTest', 'MotionTest') {
    & "$jdk/java.exe" -cp "$classes;$android" "de.schleimos.tv.$test"
    if ($LASTEXITCODE) { throw "$test failed" }
}
