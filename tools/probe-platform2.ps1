$ErrorActionPreference = 'Continue'
$ProgressPreference = 'SilentlyContinue'
$base = 'https://mirrors.cloud.tencent.com/AndroidSDK/'
$xml = (Invoke-WebRequest -Uri ($base + 'repository2-3.xml') -TimeoutSec 90 -UseBasicParsing).Content
$bt = $xml -split '<url>' | ForEach-Object { ($_ -split '</url>')[0] } |
    Where-Object { $_ -like 'build-tools_*windows.zip' } | Sort-Object -Unique
Write-Output '---- build-tools windows ----'
foreach ($b in $bt) { Write-Output $b }

Write-Output '---- head probes ----'
foreach ($f in @('platform-34_r03.zip', 'platform-34_r02.zip', 'platform-34_r01.zip', 'platform-35_r02.zip', 'platform-33_r03.zip', 'platform-32_r01.zip')) {
    try {
        $r = Invoke-WebRequest -Uri ($base + $f) -Method Head -TimeoutSec 30 -UseBasicParsing
        Write-Output ('OK  ' + $f + '  ' + $r.Headers['Content-Length'])
    } catch {
        Write-Output ('ERR ' + $f + '  ' + $_.Exception.Message)
    }
}
