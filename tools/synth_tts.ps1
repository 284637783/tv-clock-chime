param(
  [Parameter(Mandatory = $true)][string]$ListPath,
  [Parameter(Mandatory = $true)][string]$OutDir
)

# ASCII-only script (Windows PowerShell reads .ps1 as ANSI, so no non-ASCII here).
# Reads a UTF-8 list file, one "id|text" record per line, and renders each text
# to <OutDir>\<id>.wav with the offline Chinese SAPI voice.

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Speech

$voice = 'Microsoft Huihui Desktop'
$synth = New-Object System.Speech.Synthesis.SpeechSynthesizer
$found = $false
foreach ($v in $synth.GetInstalledVoices()) {
  if ($v.VoiceInfo.Name -eq $voice) { $found = $true }
}
if (-not $found) {
  $synth.Dispose()
  throw ('voice not found: ' + $voice)
}
$synth.SelectVoice($voice)
$synth.Rate = -1
$synth.Volume = 100

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$lines = Get-Content -Path $ListPath -Encoding UTF8
$count = 0
foreach ($line in $lines) {
  if ($null -eq $line) { continue }
  $line = $line.Trim()
  if ($line.Length -eq 0) { continue }
  $idx = $line.IndexOf('|')
  if ($idx -lt 1) { continue }
  $id = $line.Substring(0, $idx).Trim()
  $text = $line.Substring($idx + 1)
  $out = Join-Path $OutDir ($id + '.wav')
  $synth.SetOutputToWaveFile($out)
  $synth.Speak($text)
  $synth.SetOutputToNull()
  $count++
  Write-Output ('OK ' + $id)
}
$synth.Dispose()
Write-Output ('DONE ' + $count)
