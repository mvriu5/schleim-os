param([Parameter(Mandatory)][string]$OutputDir)
$ErrorActionPreference='Stop'
$ndk=if($env:ANDROID_NDK_HOME){$env:ANDROID_NDK_HOME}else{"$PSScriptRoot/.tools/android-ndk-r27c"}
$clang=Join-Path $ndk 'toolchains/llvm/prebuilt/windows-x86_64/bin/clang.exe'
if(!(Test-Path $clang)){throw 'Android NDK missing. Set ANDROID_NDK_HOME or extract r27c into .tools.'}
foreach($target in @(
    @{abi='armeabi-v7a'; rust='armv7-linux-androideabi'; cc='armv7a-linux-androideabi25'},
    @{abi='arm64-v8a'; rust='aarch64-linux-android'; cc='aarch64-linux-android25'}
)){
    $folder=Join-Path $OutputDir "lib/$($target.abi)"
    New-Item -ItemType Directory -Force $folder | Out-Null
    $lib=Join-Path $OutputDir "$($target.abi).a"
    & rustc "$PSScriptRoot/rust/catalog.rs" --target $target.rust --edition=2021 --crate-type staticlib -C opt-level=3 -C panic=abort -C relocation-model=pic -o $lib
    if($LASTEXITCODE){throw 'Native Rust compilation failed'}
    & $clang "--target=$($target.cc)" -shared -fPIC -O3 -fvisibility=hidden "$PSScriptRoot/rust/catalog_jni.c" $lib '-Wl,--exclude-libs,ALL,--gc-sections,-z,max-page-size=16384,--no-undefined,-s' -ldl -llog -lm -o "$folder/libcatalog.so"
    if($LASTEXITCODE){throw 'JNI link failed'}
}
