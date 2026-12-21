param(
    [switch]$DebugOnly
)

$ErrorActionPreference = 'Stop'

$root = $PSScriptRoot
$candidates = @(
    (Join-Path $root 'tools'),
    (Join-Path (Split-Path $root -Parent) 'android-tools\android\tools')
)
$tools = $candidates | Where-Object { Test-Path (Join-Path $_ 'jdk17') } | Select-Object -First 1
if (-not $tools) {
    throw "Не найден тулчейн (jdk17, android-sdk, gradle-8.9). Положите его в tools\ или оставьте рядом android-tools\android\tools."
}

$jdk = Join-Path $tools 'jdk17'
$sdk = Join-Path $tools 'android-sdk'
$gradle = Join-Path $tools 'gradle-8.9\bin\gradle.bat'
if (-not (Test-Path $sdk)) { throw "Нет Android SDK: $sdk" }
if (-not (Test-Path $gradle)) { throw "Нет Gradle 8.9: $gradle" }

$env:JAVA_HOME = $jdk
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk
$env:PATH = "$jdk\bin;$env:PATH"

Push-Location $root
try {
    if ($DebugOnly) {
        & $gradle assembleDebug --no-daemon --console=plain
    } else {
        & $gradle assembleDebug assembleRelease testDebugUnitTest --no-daemon --console=plain
    }
    if ($LASTEXITCODE -ne 0) { throw "Gradle завершился с кодом $LASTEXITCODE" }
} finally {
    Pop-Location
}

$version = '2.0.1'
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null

$artifacts = @(
    @{ src = 'app\build\outputs\apk\debug\app-debug.apk'; dst = "OCV2-$version-debug.apk" },
    @{ src = 'app\build\outputs\apk\release\app-release.apk'; dst = "OCV2-$version-release.apk" }
)

$copied = @()
foreach ($a in $artifacts) {
    $src = Join-Path $root $a.src
    if (Test-Path $src) {
        $dst = Join-Path $dist $a.dst
        Copy-Item $src $dst -Force
        $copied += $dst
    }
}

$lines = foreach ($file in $copied) {
    $hash = (Get-FileHash $file -Algorithm SHA256).Hash.ToLower()
    "$hash  $(Split-Path -Leaf $file)"
}
$lines | Set-Content -Encoding ASCII (Join-Path $dist 'SHA256SUMS.txt')

Get-ChildItem $dist -Filter *.apk | Select-Object Name, @{ n = 'MB'; e = { [math]::Round($_.Length / 1MB, 1) } } | Format-Table -AutoSize
Write-Host "APK: $dist"
