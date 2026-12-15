$ErrorActionPreference = 'Continue'
# 扫描本机所在网段里开放 5555 端口（Android ADB）的设备
$local = Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
    Where-Object { $_.IPAddress -notlike '127.*' -and $_.PrefixOrigin -ne 'WellKnown' } |
    Select-Object -First 1
if (-not $local) {
    Write-Output 'no local ipv4 found'
    exit 1
}
Write-Output ('local ip: ' + $local.IPAddress + '/' + $local.PrefixLength)
$parts = $local.IPAddress.Split('.')
$base = $parts[0] + '.' + $parts[1] + '.' + $parts[2]
$found = @()
for ($i = 1; $i -le 254; $i++) {
    $ip = $base + '.' + $i
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $task = $client.ConnectAsync($ip, 5555)
        if ($task.Wait(250) -and $client.Connected) {
            Write-Output ("OPEN 5555: " + $ip)
            $found += $ip
        }
    } catch {
        # 未开放
    } finally {
        $client.Close()
    }
}
if ($found.Count -eq 0) {
    Write-Output 'no adb device found on port 5555 in this subnet'
} else {
    Write-Output ('ADB_CANDIDATES: ' + ($found -join ','))
}
