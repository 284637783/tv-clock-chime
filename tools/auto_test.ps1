$ErrorActionPreference = 'Continue'
#
# 全自动诊断：授权 -> 模拟按电源键熄屏 -> 等报时 -> 截屏。
#
# 用法（在 tools 目录下执行）：
#   .\auto_test.ps1 -Ip 192.168.1.123
#
# 前置条件：
#   电视：设置 -> 关于本机 -> 连点"版本号"7 次 -> 开发者选项 -> 开启 ADB 调试
#   电视和电脑同一个 Wi-Fi
#   应用已安装，且"报时间隔"建议先设成 1 分钟
#
$tools = $PSScriptRoot
$adb = Join-Path $tools 'android-sdk\platform-tools\adb.exe'
$pkg = 'com.tvclock.chime'
$Ip = ''
$WaitSeconds = 75
$OutDir = Join-Path (Split-Path -Parent $tools) 'diagnostics'

foreach ($arg in $args) {
    if ($arg -like '-Ip=*') { $Ip = $arg.Split('=')[1] }
    if ($arg -like '-Wait=*') { $WaitSeconds = [int]$arg.Split('=')[1] }
}
if (-not $Ip) {
    Write-Output 'usage: .\auto_test.ps1 -Ip <电视IP> [-Wait=秒]'
    exit 1
}
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'

Write-Output '== 1/6 连接 =='
& $adb connect ($Ip + ':5555')
& $adb devices
if ((& $adb devices) -notmatch 'device$') {
    Write-Output '连接失败：请确认电视已开启 ADB 调试、IP 正确、同一 Wi-Fi。'
    exit 1
}

Write-Output '== 2/6 授权（悬浮窗 / 电池优化 / 后台） =='
& $adb shell appops set $pkg SYSTEM_ALERT_WINDOW allow
& $adb shell appops set $pkg SYSTEM_ALERT_WINDOW 19 allow
& $adb shell dumpsys deviceidle whitelist +$pkg
& $adb shell am set-inactive $pkg false
Write-Output ('appops: ' + ((& $adb shell appops get $pkg SYSTEM_ALERT_WINDOW) -join ' '))

Write-Output '== 3/6 安装最新包 =='
$apk = Join-Path (Split-Path -Parent $tools) 'dist\tvclock-v1.0.apk'
if (Test-Path $apk) {
    & $adb install -r $apk
}

Write-Output '== 4/6 启动应用（会重新登记闹钟） =='
& $adb shell am start -n "$pkg/.MainActivity"

Write-Output '== 5/6 模拟按电源键熄屏，然后等待 ' + $WaitSeconds + ' 秒 =='
Start-Sleep -Seconds 4
& $adb shell input keyevent 26
& $adb logcat -c
Start-Sleep -Seconds $WaitSeconds

Write-Output '== 6/6 截屏 + 抓日志 =='
$remote = '/sdcard/tvclock-screen.png'
& $adb shell screencap -p $remote
$png = Join-Path $OutDir ("screen-" + $stamp + ".png")
& $adb pull $remote $png
Write-Output ('screenshot -> ' + $png)

$log = Join-Path $OutDir ("logcat-" + $stamp + ".txt")
(& $adb logcat -d -s TVClock:V) | Out-File -FilePath $log -Encoding utf8
Write-Output ('logcat -> ' + $log)
Get-Content $log

Write-Output ''
Write-Output '== 闹钟登记情况 =='
(& $adb shell dumpsys alarm) | Select-String -Pattern 'tvclock' -Context 1,4 | Select-Object -First 30

Write-Output ''
Write-Output '== 当前屏幕状态 =='
(& $adb shell dumpsys power) | Select-String -Pattern 'mWakefulness=|Display Power|mScreenOn|mHoldingDisplaySuspendBlocker' | Select-Object -First 10
Write-Output 'AUTO_TEST_DONE'
