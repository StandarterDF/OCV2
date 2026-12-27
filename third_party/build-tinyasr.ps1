$ErrorActionPreference = 'Stop'

# Rebuilds libtinyasr.so for Android ABIs and copies them into app/src/main/jniLibs.
# Needs: Rust with Android targets (rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android)
# and Android NDK (ANDROID_NDK_HOME or $ANDROID_HOME/ndk/<version>).

$root = Split-Path -Parent $PSScriptRoot
$manifest = Join-Path $PSScriptRoot 'tinyasr-android\Cargo.toml'

$sdkCandidates = @()
if ($env:ANDROID_HOME) { $sdkCandidates += $env:ANDROID_HOME }
if ($env:ANDROID_SDK_ROOT) { $sdkCandidates += $env:ANDROID_SDK_ROOT }
$localProps = Join-Path $root 'local.properties'
if (Test-Path $localProps) {
    $sdkDir = (Get-Content $localProps | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1) -replace '^sdk\.dir=', ''
    if ($sdkDir) { $sdkCandidates += $sdkDir }
}
$sdkCandidates += @(
    (Join-Path $root 'tools\android-sdk'),
    (Join-Path $root '..\VPNClientify\android\tools\android-sdk')
)

$ndk = $null
if ($env:ANDROID_NDK_HOME -and (Test-Path $env:ANDROID_NDK_HOME)) {
    $ndk = $env:ANDROID_NDK_HOME
} else {
    foreach ($sdk in $sdkCandidates) {
        if (-not $sdk -or -not (Test-Path (Join-Path $sdk 'ndk'))) { continue }
        $found = Get-ChildItem (Join-Path $sdk 'ndk') -Directory | Sort-Object Name -Descending | Select-Object -First 1
        if ($found) { $ndk = $found.FullName; break }
    }
}
if (-not $ndk) { throw 'Android NDK not found: set ANDROID_NDK_HOME or install an NDK in the Android SDK.' }

$toolchain = Join-Path $ndk 'toolchains\llvm\prebuilt'
$hostDir = if (Test-Path (Join-Path $toolchain 'windows-x86_64')) { 'windows-x86_64' }
    elseif (Test-Path (Join-Path $toolchain 'linux-x86_64')) { 'linux-x86_64' }
    elseif (Test-Path (Join-Path $toolchain 'darwin-x86_64')) { 'darwin-x86_64' }
    else { throw "No prebuilt LLVM folder in NDK: $toolchain" }
$bin = Join-Path $toolchain (Join-Path $hostDir 'bin')
$exe = if ($env:OS -eq 'Windows_NT') { '.cmd' } else { '' }
$ar = if (Test-Path (Join-Path $bin 'llvm-ar.exe')) { Join-Path $bin 'llvm-ar.exe' } else { Join-Path $bin 'llvm-ar' }

$targets = @(
    @{ rust = 'aarch64-linux-android'; abi = 'arm64-v8a'; cc = 'aarch64-linux-android26-clang'; env = 'AARCH64_LINUX_ANDROID'; flags = '-C link-arg=-Wl,-z,max-page-size=16384' },
    @{ rust = 'armv7-linux-androideabi'; abi = 'armeabi-v7a'; cc = 'armv7a-linux-androideabi26-clang'; env = 'ARMV7_LINUX_ANDROIDEABI'; flags = '-C target-feature=+neon -C link-arg=-Wl,-z,max-page-size=16384' },
    @{ rust = 'x86_64-linux-android'; abi = 'x86_64'; cc = 'x86_64-linux-android26-clang'; env = 'X86_64_LINUX_ANDROID'; flags = '-C link-arg=-Wl,-z,max-page-size=16384' }
)

$installed = (rustup target list --installed) -split "`r?`n"
foreach ($t in $targets) {
    if ($installed -notcontains $t.rust) {
        rustup target add $t.rust
    }
    $ccPath = Join-Path $bin ($t.cc + $exe)
    if (-not (Test-Path $ccPath)) { throw "Missing NDK compiler: $ccPath" }
    Set-Item -Path "env:CARGO_TARGET_$($t.env)_LINKER" -Value $ccPath
    Set-Item -Path ("env:CC_" + $t.rust.Replace('-', '_')) -Value $ccPath
    Set-Item -Path ("env:AR_" + $t.rust.Replace('-', '_')) -Value $ar
    $env:RUSTFLAGS = $t.flags
    Write-Host "Building tinyasr for $($t.rust) ($($t.abi))..."
    cargo build --release --target $t.rust --manifest-path $manifest
    if ($LASTEXITCODE -ne 0) { throw "cargo build failed for $($t.rust)" }
    $outDir = Join-Path $root "app\src\main\jniLibs\$($t.abi)"
    New-Item -ItemType Directory -Force $outDir | Out-Null
    Copy-Item (Join-Path $PSScriptRoot "tinyasr-android\target\$($t.rust)\release\libtinyasr.so") (Join-Path $outDir 'libtinyasr.so') -Force
}
$env:RUSTFLAGS = ''
Get-ChildItem (Join-Path $root 'app\src\main\jniLibs') -Recurse -File | Select-Object FullName, Length | Format-Table -AutoSize
