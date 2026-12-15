$ErrorActionPreference = 'Continue'
$tools = $PSScriptRoot
$root = Split-Path -Parent $tools
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null

$apk = Join-Path $dist 'tvclock-v1.0.apk'
if (-not (Test-Path $apk)) { throw 'apk missing' }

$zip = Join-Path $dist 'tvclock-v1.0.zip'
Compress-Archive -Path $apk, (Join-Path $root 'README.md') -DestinationPath $zip -Force

Get-ChildItem $dist | Select-Object Name, Length, LastWriteTime | Format-Table -AutoSize
Write-Output 'PACK_OK'
