$ErrorActionPreference = 'Continue'
$ProgressPreference = 'SilentlyContinue'
$base = 'https://mirrors.cloud.tencent.com/AndroidSDK/'
$out = 'E:\MiniMaxCode\红米电视报时app\tools\sdk-dl'
New-Item -ItemType Directory -Force -Path $out | Out-Null

$files = @(
    'build-tools_r34-windows.zip',
    'platform-tools_r37.0.4-win.zip',
    'commandlinetools-win-17093898_latest.zip'
)
foreach ($f in $files) {
    $dest = Join-Path $out $f
    if (Test-Path $dest) {
        Write-Output ("skip (exists) " + $f)
        continue
    }
    Write-Output ("downloading " + $f)
    & curl.exe --ssl-no-revoke -L --retry 3 --retry-delay 3 --connect-timeout 30 -o $dest ($base + $f)
    if (Test-Path $dest) {
        $len = (Get-Item $dest).Length
        Write-Output ("done " + $f + " bytes=" + $len)
    } else {
        Write-Output ("FAILED " + $f)
    }
}
Write-Output 'SDK_DL_DONE'
