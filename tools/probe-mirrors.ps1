$ErrorActionPreference = 'Continue'
$ProgressPreference = 'SilentlyContinue'
$mirrors = @(
    'https://mirrors.huaweicloud.com/androidrepository/repository2-3.xml',
    'https://mirrors.cloud.tencent.com/AndroidSDK/repository2-3.xml',
    'https://mirrors.aliyun.com/android/repository/repository2-3.xml'
)
$pattern = '<url>([^<]*(build-tools_r34[^<]*|platform-34[^<]*|platform-tools_r3[^<]*|commandlinetools-win[^<]*)</url>'
foreach ($m in $mirrors) {
    Write-Output "=== $m ==="
    try {
        $x = (Invoke-WebRequest -Uri $m -TimeoutSec 60 -UseBasicParsing).Content
        Write-Output ("len=" + $x.Length)
        $hits = [regex]::Matches($x, $pattern)
        $seen = @{}
        foreach ($h in $hits) {
            $u = $h.Groups[1].Value
            if (-not $seen.ContainsKey($u)) {
                $seen[$u] = $true
                Write-Output $u
            }
        }
    } catch {
        Write-Output ("ERR " + $_.Exception.Message)
    }
}
