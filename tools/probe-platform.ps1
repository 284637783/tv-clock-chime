$ErrorActionPreference = 'Continue'
$ProgressPreference = 'SilentlyContinue'
$base = 'https://mirrors.cloud.tencent.com/AndroidSDK/'
$xml = (Invoke-WebRequest -Uri ($base + 'repository2-3.xml') -TimeoutSec 90 -UseBasicParsing).Content
$names = $xml -split '<url>' | ForEach-Object { ($_ -split '</url>')[0] } |
    Where-Object { $_ -like 'platform-3*' } | Sort-Object -Unique
foreach ($n in $names) { Write-Output $n }
Write-Output '---- other repos ----'
foreach ($r in @('repository2-1.xml','repository2-2.xml','repository2-4.xml')) {
    try {
        $x2 = (Invoke-WebRequest -Uri ($base + $r) -TimeoutSec 60 -UseBasicParsing).Content
        $n2 = $x2 -split '<url>' | ForEach-Object { ($_ -split '</url>')[0] } |
            Where-Object { $_ -like 'platform-3*' } | Sort-Object -Unique
        Write-Output ("== " + $r)
        foreach ($n in $n2) { Write-Output $n }
    } catch {
        Write-Output ("ERR " + $r + " " + $_.Exception.Message)
    }
}
