$ErrorActionPreference = 'Stop'
$tools = $PSScriptRoot
$root = Split-Path -Parent $tools
$dl = Join-Path $tools 'sdk-dl'
$tmp = Join-Path $tools 'sdk-tmp'
$sdk = Join-Path $tools 'android-sdk'
$base = 'https://mirrors.cloud.tencent.com/AndroidSDK/'

New-Item -ItemType Directory -Force -Path $dl, $tmp, $sdk | Out-Null

$need = @('platform-35_r02.zip', 'build-tools_r35_windows.zip')
foreach ($f in $need) {
    $dest = Join-Path $dl $f
    if (-not (Test-Path $dest)) {
        Write-Output ('downloading ' + $f)
        & curl.exe --ssl-no-revoke -L --retry 3 --retry-delay 3 --connect-timeout 30 -o $dest ($base + $f)
        if (-not (Test-Path $dest)) { throw ('download failed: ' + $f) }
    }
}

# --- platform ---
$platDest = Join-Path $sdk 'platforms\android-35'
if (-not (Test-Path (Join-Path $platDest 'android.jar'))) {
    $stage = Join-Path $tmp 'platform'
    if (-not (Test-Path $stage)) {
        Expand-Archive -Path (Join-Path $dl 'platform-35_r02.zip') -DestinationPath $stage -Force
    }
    $jar = Get-ChildItem $stage -Recurse -Filter 'android.jar' | Select-Object -First 1
    if (-not $jar) { throw 'android.jar not found in platform zip' }
    $platSrc = $jar.Directory.FullName
    New-Item -ItemType Directory -Force -Path (Join-Path $sdk 'platforms') | Out-Null
    Move-Item -Path $platSrc -Destination $platDest -Force
    Write-Output ('platform installed: ' + $platDest)
}

# --- build-tools ---
$btDest = Join-Path $sdk 'build-tools\35.0.0'
if (-not (Test-Path (Join-Path $btDest 'aapt2.exe'))) {
    $stage = Join-Path $tmp 'bt'
    if (-not (Test-Path $stage)) {
        Expand-Archive -Path (Join-Path $dl 'build-tools_r35_windows.zip') -DestinationPath $stage -Force
    }
    $inner = Get-ChildItem $stage -Directory | Select-Object -First 1
    if (-not $inner) { throw 'build-tools dir not found' }
    New-Item -ItemType Directory -Force -Path (Join-Path $sdk 'build-tools') | Out-Null
    Move-Item -Path $inner.FullName -Destination $btDest -Force
    Write-Output ('build-tools installed: ' + $btDest)
}

# --- platform-tools ---
if (-not (Test-Path (Join-Path $sdk 'platform-tools\adb.exe'))) {
    $stage = Join-Path $tmp 'pt'
    if (-not (Test-Path $stage)) {
        Expand-Archive -Path (Join-Path $dl 'platform-tools_r37.0.4-win.zip') -DestinationPath $stage -Force
    }
    $inner = Get-ChildItem $stage -Directory | Select-Object -First 1
    New-Item -ItemType Directory -Force -Path $sdk | Out-Null
    Move-Item -Path $inner.FullName -Destination (Join-Path $sdk 'platform-tools') -Force
    Write-Output 'platform-tools installed'
}

# --- cmdline-tools ---
if (-not (Test-Path (Join-Path $sdk 'cmdline-tools\latest\bin\sdkmanager.bat'))) {
    $stage = Join-Path $tmp 'cmd'
    if (-not (Test-Path $stage)) {
        Expand-Archive -Path (Join-Path $dl 'commandlinetools-win-17093898_latest.zip') -DestinationPath $stage -Force
    }
    $inner = Get-ChildItem $stage -Directory | Select-Object -First 1
    New-Item -ItemType Directory -Force -Path (Join-Path $sdk 'cmdline-tools') | Out-Null
    Move-Item -Path $inner.FullName -Destination (Join-Path $sdk 'cmdline-tools\latest') -Force
    Write-Output 'cmdline-tools installed'
}

Write-Output '---- verify ----'
& (Join-Path $btDest 'aapt2.exe') version
foreach ($f in @('aapt2.exe', 'd8.bat', 'zipalign.exe', 'apksigner.bat', 'lib\d8.jar')) {
    $p = Join-Path $btDest $f
    Write-Output ($f + ' -> ' + (Test-Path $p))
}
$jarPath = Join-Path $platDest 'android.jar'
Write-Output ('android.jar -> ' + (Test-Path $jarPath) + ' size=' + (Get-Item $jarPath).Length)
Write-Output 'SDK_OK'
