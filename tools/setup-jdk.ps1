$ErrorActionPreference = 'Stop'
# Paths are derived from the script location so the file stays ASCII-only
# (Windows PowerShell reads .ps1 as ANSI and would corrupt non-ASCII literals).
$tools = $PSScriptRoot
$root = Split-Path -Parent $tools
$jdk = Join-Path $tools 'jdk17'
$zip = Join-Path $tools 'jdk17.zip'

if (-not (Test-Path $zip)) {
    throw 'jdk17.zip not found in tools'
}

if (-not (Test-Path (Join-Path $jdk 'bin\java.exe'))) {
    $tmp = Join-Path $tools 'jdk-tmp'
    if (-not (Test-Path $tmp)) {
        Expand-Archive -Path $zip -DestinationPath $tmp -Force
    }
    $inner = Get-ChildItem $tmp -Directory | Select-Object -First 1
    if (-not $inner) { throw 'no extracted jdk dir' }
    Move-Item -Path $inner.FullName -Destination $jdk -Force
    Write-Output ('jdk extracted to ' + $jdk)
}

& (Join-Path $jdk 'bin\java.exe') -version 2>&1 | Out-String | Write-Output
& (Join-Path $jdk 'bin\javac.exe') -version 2>&1 | Out-String | Write-Output
Write-Output 'JDK_OK'
