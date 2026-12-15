$ErrorActionPreference = 'Continue'
$ProgressPreference = 'SilentlyContinue'
$base = 'https://mirrors.cloud.tencent.com/AndroidSDK/'
try {
    $xml = (Invoke-WebRequest -Uri ($base + 'repository2-3.xml') -TimeoutSec 90 -UseBasicParsing).Content
    Write-Output ('repo len=' + $xml.Length)
    $names = $xml -split '<url>' | ForEach-Object { ($_ -split '</url>')[0] } |
        Where-Object { $_ -match 'build-tools_r34' -or $_ -match 'platform-34' -or $_ -match 'platform-tools_r3' -or $_ -match 'commandlinetools-win' } |
        Sort-Object -Unique
    foreach ($n in $names) { Write-Output $n }
} catch {
    Write-Output ('ERR ' + $_.Exception.Message)
}
