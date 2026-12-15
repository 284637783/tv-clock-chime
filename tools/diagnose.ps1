$ErrorActionPreference = 'Continue'
# 用 ADB 连上电视，抓取本应用的运行日志，定位"为什么没反应"。
#
# 用法：
#   1) 电视上打开：设置 -> 关于本机 -> 连点"版本号"7 次 -> 开发者选项 -> 开启 ADB 调试
#   2) 电视和电脑连同一个 Wi-Fi，在电视设置里查一下 IP
#   3) 在本目录执行：  .\diagnose.ps1 -Ip 192.168.1.123
$tools = $PSScriptRoot
$adb = Join-Path $tools 'android-sdk\platform-tools\adb.exe'
if (-not (Test-Path $adb)) {
    Write-Output ('adb not found: ' + $adb)
    exit 1
}

$Ip = '192.168.1.123'
$Port = 5555
foreach ($arg in $args) {
    if ($arg -like '-Ip*') { $Ip = $arg.Split('=')[1] }
    if ($arg -like '-Port*') { $Port = $arg.Split('=')[1] }
}

Write-Output ('connecting to ' + $Ip + ':' + $Port)
& $adb connect ($Ip + ':' + $Port)
& $adb devices
Write-Output ''
Write-Output '== package check =='
& $adb shell pm list packages | Select-String 'tvclock'
Write-Output ''
Write-Output '== alarm dump (系统里登记的闹钟) =='
& $adb shell dumpsys alarm | Select-String -Pattern 'tvclock' -Context 2,6
Write-Output ''
Write-Output '== 清空日志，然后现在去电视上触发一次报时 =='
& $adb logcat -c
Write-Output '（在电视上按"立即试一次"，等它显示完，然后回到这里按回车）'
$null = Read-Host
Write-Output ''
Write-Output '== 本应用日志 =='
& $adb logcat -d -s TVClock:V
Write-Output ''
Write-Output '== TTS / 音频 / 窗口相关日志 =='
& $adb logcat -d | Select-String -Pattern 'TextToSpeech|ToneGenerator|AudioTrack|MediaPlayer|WindowManager.*tvclock|BadToken|full.?screen|SecurityException.*tvclock' |
    Select-Object -First 60
Write-Output ''
Write-Output '== 崩溃记录 =='
& $adb logcat -d -b crash | Select-String -Pattern 'tvclock' -Context 3,10
