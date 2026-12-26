param(
    [switch]$DebugOnly
)

$ErrorActionPreference = 'Stop'

$root = $PSScriptRoot
$candidates = @(
    (Join-Path $root 'tools'),
    $env:OCV2_TOOLS_DIR
)
$parentDir = Split-Path $root -Parent
if ($parentDir -and (Test-Path $parentDir)) {
    $candidates += Get-ChildItem -Path $parentDir -Directory -ErrorAction SilentlyContinue |
        ForEach-Object { Join-Path $_.FullName 'android\tools' }
}
$candidates = $candidates | Where-Object { $_ -and (Test-Path (Join-Path $_ 'jdk17')) }
$tools = $candidates | Select-Object -First 1
if (-not $tools) {
    throw "Не найден тулчейн (jdk17, android-sdk, gradle-8.9). Положите его в tools\ или задайте OCV2_TOOLS_DIR."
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

# Isolated Gradle user home inside the project: another project's/abandoned Gradle daemon
# holding the global ~/.gradle/caches/journal-1 lock can no longer block this build.
$gradleHome = Join-Path $root 'tmp\gradle-home'
$parentCache = Join-Path $env:USERPROFILE '.gradle\caches'
$localCaches = Join-Path $gradleHome 'caches'
New-Item -ItemType Directory -Force -Path $localCaches | Out-Null
foreach ($cacheName in @('modules-2', 'jars-9')) {
    $srcCache = Join-Path $parentCache $cacheName
    $dstCache = Join-Path $localCaches $cacheName
    if ((Test-Path $srcCache) -and -not (Test-Path $dstCache)) {
        # One-time seed from the machine cache to avoid re-downloading dependencies.
        & robocopy $srcCache $dstCache /E /NFL /NDL /NJH /NJS /NP /R:1 /W:1 | Out-Null
    }
}
function Test-FileLocked([string]$path) {
    if (-not (Test-Path $path)) { return $false }
    try {
        $fs = [System.IO.File]::Open($path, [System.IO.FileMode]::Open, [System.IO.FileAccess]::ReadWrite, [System.IO.FileShare]::None)
        $fs.Close()
        return $false
    } catch { return $true }
}
# If a previous interrupted local build left a hung daemon holding the local journal lock,
# fall back to a fresh project-local home instead of hanging for the lock timeout.
$lockFile = Join-Path $localCaches 'journal-1\journal-1.lock'
if (Test-FileLocked $lockFile) {
    $gradleHome = Join-Path $root ("tmp\gradle-home-" + (Get-Date -Format 'yyyyMMdd-HHmmss'))
    New-Item -ItemType Directory -Force -Path (Join-Path $gradleHome 'caches') | Out-Null
    & robocopy (Join-Path $localCaches 'modules-2') (Join-Path $gradleHome 'caches\modules-2') /E /NFL /NDL /NJH /NJS /NP /R:1 /W:1 | Out-Null
    if (Test-Path (Join-Path $localCaches 'jars-9')) {
        & robocopy (Join-Path $localCaches 'jars-9') (Join-Path $gradleHome 'caches\jars-9') /E /NFL /NDL /NJH /NJS /NP /R:1 /W:1 | Out-Null
    }
}
$env:GRADLE_USER_HOME = $gradleHome

# Project cache (.gradle/8.9/fileHashes etc.) is locked by any old stuck daemon too.
# Keep ours inside tmp/ and rotate if an earlier interrupted build still holds it.
$projectCache = Join-Path $root 'tmp\gradle-project-cache'
if (Test-FileLocked (Join-Path $projectCache '8.9\fileHashes\fileHashes.lock')) {
    $projectCache = Join-Path $root ("tmp\gradle-project-cache-" + (Get-Date -Format 'yyyyMMdd-HHmmss'))
}
New-Item -ItemType Directory -Force -Path $projectCache | Out-Null

# Run Gradle inside a kill-on-close Windows job object, so if the build wrapper is
# interrupted the Gradle daemon/compiler children die too and never leave a stale lock.
if (-not ('GradleJob' -as [type])) {
    Add-Type -TypeDefinition @"
using System;
using System.Runtime.InteropServices;
public static class GradleJob {
    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)] static extern IntPtr CreateJobObject(IntPtr lpJobAttributes, string lpName);
    [DllImport("kernel32.dll")] static extern bool SetInformationJobObject(IntPtr hJob, int JobObjectInfoClass, IntPtr lpJobObjectInfo, uint cbJobObjectInfoLength);
    [DllImport("kernel32.dll")] static extern bool AssignProcessToJobObject(IntPtr hJob, IntPtr hProcess);
    [DllImport("kernel32.dll")] static extern bool CloseHandle(IntPtr hObject);
    [StructLayout(LayoutKind.Sequential)] struct JOBOBJECT_BASIC_LIMIT_INFORMATION {
        public long PerProcessUserTimeLimit; public long PerJobUserTimeLimit; public uint LimitFlags;
        public UIntPtr MinimumWorkingSetSize; public UIntPtr MaximumWorkingSetSize; public uint ActiveProcessLimit;
        public UIntPtr Affinity; public uint PriorityClass; public uint SchedulingClass;
    }
    [StructLayout(LayoutKind.Sequential)] struct IO_COUNTERS {
        public ulong ReadOperationCount; public ulong WriteOperationCount; public ulong OtherOperationCount;
        public ulong ReadTransferCount; public ulong WriteTransferCount; public ulong OtherTransferCount;
    }
    [StructLayout(LayoutKind.Sequential)] struct JOBOBJECT_EXTENDED_LIMIT_INFORMATION {
        public JOBOBJECT_BASIC_LIMIT_INFORMATION BasicLimitInformation; public IO_COUNTERS IoInfo;
        public UIntPtr ProcessMemoryLimit; public UIntPtr JobMemoryLimit;
        public UIntPtr PeakProcessMemoryUsed; public UIntPtr PeakJobMemoryUsed;
    }
    public static IntPtr CreateKillOnClose() {
        IntPtr job = CreateJobObject(IntPtr.Zero, null);
        if (job == IntPtr.Zero) return IntPtr.Zero;
        var info = new JOBOBJECT_EXTENDED_LIMIT_INFORMATION();
        info.BasicLimitInformation.LimitFlags = 0x2000; // JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE
        int size = Marshal.SizeOf(typeof(JOBOBJECT_EXTENDED_LIMIT_INFORMATION));
        IntPtr ptr = Marshal.AllocHGlobal(size);
        try {
            Marshal.StructureToPtr(info, ptr, false);
            if (!SetInformationJobObject(job, 9, ptr, (uint)size)) { CloseHandle(job); return IntPtr.Zero; }
        } finally { Marshal.FreeHGlobal(ptr); }
        return job;
    }
    public static bool Assign(IntPtr job, IntPtr process) { return AssignProcessToJobObject(job, process); }
    public static void Close(IntPtr job) { if (job != IntPtr.Zero) CloseHandle(job); }
}
"@
}

Push-Location $root
$gradleJob = [GradleJob]::CreateKillOnClose()
$gradleExit = 1
try {
    $tasks = @(if ($DebugOnly) { 'assembleDebug' } else { 'assembleDebug', 'assembleRelease', 'testDebugUnitTest' })
    $argLine = '/c ""' + $gradle + '" ' + (($tasks + @('--no-daemon', '--console=plain', '--project-cache-dir', ('"' + $projectCache + '"'))) -join ' ') + '"'
    $proc = Start-Process -FilePath $env:ComSpec -ArgumentList $argLine -PassThru -NoNewWindow
    if ($gradleJob -ne [IntPtr]::Zero) {
        try { [GradleJob]::Assign($gradleJob, $proc.Handle) | Out-Null } catch { }
    }
    $proc.WaitForExit()
    $gradleExit = $proc.ExitCode
} finally {
    [GradleJob]::Close($gradleJob)
    Pop-Location
}
if ($gradleExit -ne 0) { throw "Gradle завершился с кодом $gradleExit" }

$version = '2.6.0'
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
    } elseif (-not $DebugOnly -and $a.dst -like '*-release.apk') {
        throw "Не найден подписанный release APK: $src (проверьте OCV2_RELEASE_* в local.properties)"
    }
}

$lines = foreach ($file in $copied) {
    $hash = (Get-FileHash $file -Algorithm SHA256).Hash.ToLower()
    "$hash  $(Split-Path -Leaf $file)"
}
$lines | Set-Content -Encoding ASCII (Join-Path $dist 'SHA256SUMS.txt')

Get-ChildItem $dist -Filter *.apk | Select-Object Name, @{ n = 'MB'; e = { [math]::Round($_.Length / 1MB, 1) } } | Format-Table -AutoSize
Write-Host "APK: $dist"
