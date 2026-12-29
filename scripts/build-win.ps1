<#
.SYNOPSIS
    Windows-friendly build pipeline for FeurStagram / Focus gram.
    Handles .bat/.exe SDK tools, cached APKEditor split merges, and 8 GB RAM heap limits.

.EXAMPLE
    .\scripts\build-win.ps1 custominsta.apkm -Dev
    .\scripts\build-win.ps1 custominsta.apkm -Dev -PackageName com.instagram.android.focusgram.dev -AppName "Focus gram Dev" -ExcludeInstallPermission
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [string]$InputApk,

    [switch]$Clone,
    [switch]$Dev,
    [switch]$DebugBridge,
    [switch]$Install,
    [switch]$ExcludeInstallPermission,
    [switch]$NoDaemon,
    [string]$PackageName,
    [string]$AppName,
    [string]$OutApk,
    [string]$MaxHeap = "3g"
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

if ($Clone -and $Dev) {
    throw "-Clone and -Dev are mutually exclusive."
}

$RepoRoot = Split-Path -Parent $PSScriptRoot
$ResolvedInput = Resolve-Path -LiteralPath $InputApk
$InputPath = $ResolvedInput.Path

# Locate Java 21
$JavaHome = $env:JAVA_HOME
if (-not $JavaHome) {
    $JavaHome = [Environment]::GetEnvironmentVariable("JAVA_HOME", "Machine")
}
if (-not $JavaHome -or -not (Test-Path (Join-Path $JavaHome "bin\java.exe"))) {
    throw "JAVA_HOME not found. Install Temurin JDK 21 and set JAVA_HOME."
}
$env:JAVA_HOME = $JavaHome
$JavaExe = Join-Path $JavaHome "bin\java.exe"

# Locate Android SDK
$SdkRoot = $env:ANDROID_HOME
if (-not $SdkRoot) { $SdkRoot = [Environment]::GetEnvironmentVariable("ANDROID_HOME", "User") }
if (-not $SdkRoot) { $SdkRoot = Join-Path $env:LOCALAPPDATA "Android\Sdk" }
if (-not (Test-Path $SdkRoot)) {
    throw "Android SDK not found at $SdkRoot. Set ANDROID_HOME."
}
$env:ANDROID_HOME = $SdkRoot
$env:ANDROID_SDK_ROOT = $SdkRoot

$BuildToolsDir = Get-ChildItem (Join-Path $SdkRoot "build-tools") -Directory |
    Sort-Object Name -Descending | Select-Object -First 1
if (-not $BuildToolsDir) { throw "No Android build-tools installed under $SdkRoot\build-tools." }
$Aapt2Exe = Join-Path $BuildToolsDir.FullName "aapt2.exe"
$ApksignerBat = Join-Path $BuildToolsDir.FullName "apksigner.bat"
$AdbExe = Join-Path $SdkRoot "platform-tools\adb.exe"

# Locate Morphe CLI jar
$MorpheJar = Get-ChildItem (Join-Path $RepoRoot "tools") -File |
    Where-Object { $_.Name -match '^(morphe-cli|morphe-desktop)-.*\.jar$' } |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $MorpheJar) {
    throw "Morphe CLI jar not found under $RepoRoot\tools."
}

# Defaults for package / output
if (-not $OutApk) {
    $OutApk = if ($Dev) { Join-Path $RepoRoot "focusgram-dev.apk" } else { Join-Path $RepoRoot "focusgram.apk" }
}
$ReportPath = if ($Dev) { Join-Path $RepoRoot "build\patch-report-dev.json" } else { Join-Path $RepoRoot "build\patch-report.json" }

$TargetPackage = $PackageName
$TargetLabel = $AppName
if ($Dev) {
    if (-not $TargetPackage) { $TargetPackage = "com.instagram.android.focusgram.dev" }
    if (-not $TargetLabel) { $TargetLabel = "Focus gram Dev" }
} elseif ($Clone) {
    if (-not $TargetPackage) { $TargetPackage = "com.instagram.android.focusgram" }
    if (-not $TargetLabel) { $TargetLabel = "Focus gram" }
}

# Step 0: Merge split bundles if needed
$ApkToPatch = $InputPath
$Ext = [System.IO.Path]::GetExtension($InputPath).ToLowerInvariant()
if ($Ext -in @(".apkm", ".xapk", ".apks")) {
    $EditorJar = Get-ChildItem (Join-Path $RepoRoot "tools") -Filter "APKEditor-*.jar" |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $EditorJar) {
        throw "APKEditor-*.jar required under tools\ to merge $Ext bundle."
    }
    $MergedDir = Join-Path $RepoRoot "build\merged"
    New-Item -ItemType Directory -Force -Path $MergedDir | Out-Null
    $BaseName = [System.IO.Path]::GetFileNameWithoutExtension($InputPath)
    $MergedApk = Join-Path $MergedDir "$BaseName.apk"
    $InputInfo = Get-Item $InputPath
    if ((Test-Path $MergedApk) -and ((Get-Item $MergedApk).LastWriteTime -ge $InputInfo.LastWriteTime)) {
        Write-Host "==> [0/3] Reusing merged bundle: $MergedApk"
    } else {
        Write-Host "==> [0/3] Merging splits with $($EditorJar.Name) (-Xmx$MaxHeap)"
        $MergeLog = "$MergedApk.log"
        & $JavaExe "-Xmx$MaxHeap" -jar $EditorJar.FullName m -f -i $InputPath -o $MergedApk *> $MergeLog
        if ($LASTEXITCODE -ne 0 -or -not (Test-Path $MergedApk)) {
            throw "APKEditor merge failed. Check $MergeLog"
        }
    }
    $ApkToPatch = $MergedApk
}

# Step 1: Build patch bundle (.mpp)
Write-Host "==> [1/3] Building patch bundle (.mpp)"
$GradleArgs = @("-p", $RepoRoot, ":patches:build")
if ($NoDaemon) { $GradleArgs += "--no-daemon" }
& (Join-Path $RepoRoot "gradlew.bat") @GradleArgs
if ($LASTEXITCODE -ne 0) {
    throw "Gradle :patches:build failed (exit $LASTEXITCODE)."
}

$Mpp = Get-ChildItem (Join-Path $RepoRoot "patches\build\libs") -Filter "patches-*.mpp" |
    Where-Object { $_.Name -notmatch '-(sources|javadoc)\.mpp$' } |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $Mpp) {
    throw "No .mpp produced under patches\build\libs."
}
Write-Host "    bundle: $($Mpp.FullName)"

# Step 2: Patch APK
Write-Host "==> [2/3] Patching $(Split-Path -Leaf $ApkToPatch)"
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $ReportPath) | Out-Null

$MorpheArgs = @(
    "-Xmx$MaxHeap",
    "-jar", $MorpheJar.FullName,
    "patch",
    "-p", $Mpp.FullName,
    "-f",
    "-r", $ReportPath,
    "-o", $OutApk
)
if ($Clone -or $Dev) {
    if ($TargetPackage) { $MorpheArgs += @("-O", "packageName=$TargetPackage") }
    if ($TargetLabel) { $MorpheArgs += @("-O", "appName=$TargetLabel") }
    $MorpheArgs += @("-e", "Clone")
}
if ($DebugBridge) {
    $MorpheArgs += @("-e", "Debug bridge")
}
if ($ExcludeInstallPermission) {
    $MorpheArgs += @("-d", "Install-packages permission")
}

$Keystore = $env:FOCUSGRAM_KEYSTORE
if (-not $Keystore) { $Keystore = $env:FEURSTAGRAM_KEYSTORE }
$KeyPass = $env:FOCUSGRAM_KEYSTORE_PASS
if (-not $KeyPass) { $KeyPass = $env:FEURSTAGRAM_KEYSTORE_PASS }
$KeyAlias = $env:FOCUSGRAM_KEY_ALIAS
if (-not $KeyAlias) { $KeyAlias = $env:FEURSTAGRAM_KEY_ALIAS }

# Default to persistent local dev keystore outside Git (~/.focusgram/)
$DefaultKeyDir = Join-Path $env:USERPROFILE ".focusgram"
$DefaultKeystore = Join-Path $DefaultKeyDir "focusgram-dev.keystore"
$DefaultPassFile = Join-Path $DefaultKeyDir "focusgram-dev.pass"
if ((-not $Keystore) -and (-not $KeyPass) -and (Test-Path $DefaultKeystore) -and (Test-Path $DefaultPassFile)) {
    $Keystore = $DefaultKeystore
    $KeyPass = (Get-Content -LiteralPath $DefaultPassFile -Raw).Trim()
    if (-not $KeyAlias) { $KeyAlias = "focusgram-dev" }
}
if (-not $KeyAlias) { $KeyAlias = "focusgram" }

$SignWithApksigner = $false
if ($KeyPass -and $Keystore -and (Test-Path $Keystore)) {
    $SignWithApksigner = $true
    $MorpheArgs += "--unsigned"
}
$MorpheArgs += $ApkToPatch

& $JavaExe @MorpheArgs
if ($LASTEXITCODE -ne 0) {
    throw "Morphe CLI patching failed (exit $LASTEXITCODE)."
}

if ($SignWithApksigner) {
    Write-Host "    signing with apksigner ($(Split-Path -Leaf $Keystore), alias $KeyAlias)"
    $EntryKeyPass = $env:FOCUSGRAM_KEY_PASS
    if (-not $EntryKeyPass) { $EntryKeyPass = $env:FEURSTAGRAM_KEY_PASS }
    if (-not $EntryKeyPass) { $EntryKeyPass = $KeyPass }
    # Pass passwords via environment variables so they never appear in command-line logs
    $env:_FG_KS_PASS = $KeyPass
    $env:_FG_KEY_PASS = $EntryKeyPass
    try {
        & $ApksignerBat sign `
            --ks $Keystore `
            --ks-key-alias $KeyAlias `
            --ks-pass "env:_FG_KS_PASS" `
            --key-pass "env:_FG_KEY_PASS" `
            --v1-signing-enabled true `
            --v2-signing-enabled true `
            --v3-signing-enabled true `
            --v4-signing-enabled false `
            $OutApk
        if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed." }
    } finally {
        Remove-Item Env:\_FG_KS_PASS -ErrorAction SilentlyContinue
        Remove-Item Env:\_FG_KEY_PASS -ErrorAction SilentlyContinue
    }
    if (Test-Path "$OutApk.idsig") { Remove-Item -Force "$OutApk.idsig" }
}

# Verify package & print cert summary
if ((Test-Path $Aapt2Exe) -and (Test-Path $OutApk)) {
    $ActualPkg = (& $Aapt2Exe dump packagename $OutApk).Trim()
    Write-Host "    package: $ActualPkg"
    if ($TargetPackage -and ($Clone -or $Dev) -and ($ActualPkg -ne $TargetPackage)) {
        throw "Expected package $TargetPackage, got $ActualPkg."
    }
}
if ((Test-Path $ApksignerBat) -and (Test-Path $OutApk)) {
    & $ApksignerBat verify --print-certs $OutApk | Select-String "SHA-256" | Select-Object -First 1 | ForEach-Object {
        Write-Host "    cert $_"
    }
}

# Print patch report summary if Python is available
if ((Test-Path $ReportPath) -and (Get-Command python -ErrorAction SilentlyContinue)) {
    python -c "import json,sys; r=json.load(open(sys.argv[1])); [print('    ok  ', p if isinstance(p,str) else p.get('name')) for p in r.get('appliedPatches',[])]; [print('    FAIL', p if isinstance(p,str) else (p.get('name'), p.get('exception') or p.get('error') or '')) for p in r.get('failedPatches',[])]" $ReportPath
}

Write-Host "==> [3/3] Output: $OutApk"
if ($DebugBridge) {
    Write-Warning "Debug build: settings are drivable over ADB broadcasts — do not release."
}
if ($Install) {
    Write-Host "    installing via adb..."
    & $AdbExe install -r $OutApk
    if ($LASTEXITCODE -ne 0) { throw "adb install failed." }
}
