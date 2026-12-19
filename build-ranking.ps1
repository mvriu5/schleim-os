$ErrorActionPreference='Stop'
$out=Join-Path $PSScriptRoot 'out'
New-Item -ItemType Directory -Force $out | Out-Null
$binary=Join-Path $out 'ranking.wasm'
& rustc "$PSScriptRoot/rust/ranking.rs" --edition=2021 --target wasm32-unknown-unknown --crate-type cdylib -C opt-level=3 -C panic=abort -C strip=symbols -C link-arg=-zstack-size=16384 -C link-arg=--max-memory=262144 -o $binary
if ($LASTEXITCODE) {throw 'Rust ranking build failed'}
$base64=[Convert]::ToBase64String([IO.File]::ReadAllBytes($binary))
[IO.File]::WriteAllText("$PSScriptRoot/assets/ranking-wasm.js","// Generated from rust/ranking.rs by build-ranking.ps1`nwindow.rankingBytes='$base64';`n")
