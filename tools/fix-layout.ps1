$ErrorActionPreference = 'Stop'
# Relocate SDK/JDK archives that were unpacked under a mis-encoded path.
$tools = $PSScriptRoot
$parent = Split-Path -Parent $tools
$dl = Join-Path $tools 'sdk-dl'
New-Item -ItemType Directory -Force -Path $dl | Out-Null

$stray = Get-ChildItem $parent -Directory | Where-Object {
    (Test-Path (Join-Path $_.FullName 'tools\sdk-dl')) -and ($_.FullName -ne (Split-Path -Parent $tools))
} | Select-Object -First 1

if ($stray) {
    Write-Output ('stray dir: ' + $stray.FullName)
    $srcDl = Join-Path $stray.FullName 'tools\sdk-dl'
    Get-ChildItem $srcDl -Filter '*.zip' -ErrorAction SilentlyContinue | ForEach-Object {
        $dest = Join-Path $dl $_.Name
        if (-not (Test-Path $dest)) {
            Copy-Item $_.FullName $dest
            Write-Output ('copied ' + $_.Name)
        }
    }
    $srcJdk = Join-Path $stray.FullName 'tools\jdk17.zip'
    if ((Test-Path $srcJdk) -and (-not (Test-Path (Join-Path $tools 'jdk17.zip')))) {
        Copy-Item $srcJdk (Join-Path $tools 'jdk17.zip')
        Write-Output 'copied jdk17.zip'
    }
    Write-Output ('STRAY_DIR=' + $stray.FullName)
} else {
    Write-Output 'no stray dir found'
}
Write-Output 'FIX_DONE'
