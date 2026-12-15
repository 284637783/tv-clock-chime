$ErrorActionPreference = 'Continue'   # native tools write notes to stderr; every step checks $LASTEXITCODE
# ASCII-only script: paths are derived from the script location, because Windows
# PowerShell reads .ps1 files as ANSI and would mangle non-ASCII literals.
#
# aapt2 is a native tool and cannot open paths that contain non-ASCII characters,
# so the project root is mapped to a drive letter (subst) and every build step
# runs through that ASCII path.
$toolsReal = $PSScriptRoot
$rootReal = Split-Path -Parent $toolsReal

$root = 'T:\'
& subst T: $rootReal | Out-Null
$substList = (& subst) -join "`n"
if ($substList -notlike '*T:\*') {
    Write-Output ('subst failed: ' + $substList)
    $root = $rootReal
}

$tools = $root + 'tools'
$app = $root + 'app'
$sdk = $tools + '\android-sdk'
$bt = $sdk + '\build-tools\35.0.0'
$platform = $sdk + '\platforms\android-35'
$jdk = $tools + '\jdk17'

$env:JAVA_HOME = $jdk
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk
$env:PATH = (Join-Path $jdk 'bin') + ';' + $bt + ';' + $env:PATH

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$build = $root + 'build\' + $stamp
$dist = $root + 'dist'
New-Item -ItemType Directory -Force -Path $build, $dist | Out-Null

$aapt2 = Join-Path $bt 'aapt2.exe'
$androidJar = Join-Path $platform 'android.jar'
$java = Join-Path $jdk 'bin\java.exe'
$javac = Join-Path $jdk 'bin\javac.exe'
$keytool = Join-Path $jdk 'bin\keytool.exe'
$d8jar = Join-Path $bt 'lib\d8.jar'
$zipalign = Join-Path $bt 'zipalign.exe'
$apksigner = Join-Path $bt 'apksigner.bat'

foreach ($p in @($aapt2, $androidJar, $java, $javac, $keytool, $d8jar, $zipalign, $apksigner)) {
    if (-not (Test-Path $p)) { throw ('missing tool: ' + $p) }
}

Write-Output ('== build root: ' + $build)
Write-Output '== 1/7 aapt2 compile =='
& $aapt2 compile --dir (Join-Path $app 'src\main\res') -o (Join-Path $build 'res.zip')
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

Write-Output '== 2/7 aapt2 link =='
& $aapt2 link `
    -o (Join-Path $build 'base.apk') `
    -I $androidJar `
    --manifest (Join-Path $app 'src\main\AndroidManifest.xml') `
    --java (Join-Path $build 'gen') `
    --min-sdk-version 23 `
    --target-sdk-version 28 `
    --version-code 1 `
    --version-name 1.0 `
    (Join-Path $build 'res.zip')
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

Write-Output '== 3/7 javac =='
$sources = @()
$sources += (Get-ChildItem (Join-Path $app 'src\main\java') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName })
$sources += (Get-ChildItem (Join-Path $build 'gen') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName })
Write-Output ('sources: ' + $sources.Count)

$optSets = @(
    @('-encoding', 'UTF-8', '-source', '8', '-target', '8', '-bootclasspath', $androidJar, '-classpath', $androidJar),
    @('--release', '8', '-encoding', 'UTF-8', '-classpath', $androidJar),
    @('-source', '11', '-target', '11', '-encoding', 'UTF-8', '-classpath', $androidJar)
)
$classesDir = $null
for ($i = 0; $i -lt $optSets.Count; $i++) {
    $out = Join-Path $build ('classes' + $i)
    New-Item -ItemType Directory -Force -Path $out | Out-Null
    Write-Output ('  try javac option set #' + ($i + 1))
    & $javac @($optSets[$i]) -d $out $sources
    if ($LASTEXITCODE -eq 0) {
        $classesDir = $out
        break
    }
    Write-Output ('  option set #' + ($i + 1) + ' failed')
}
if (-not $classesDir) { throw 'javac failed with all option sets' }
Write-Output ('classes -> ' + $classesDir)

Write-Output '== 4/7 d8 =='
$dexDir = Join-Path $build 'dex'
New-Item -ItemType Directory -Force -Path $dexDir | Out-Null
$classFiles = (Get-ChildItem $classesDir -Recurse -Filter '*.class' | ForEach-Object { $_.FullName })
& $java -cp $d8jar com.android.tools.r8.D8 --release --min-api 23 --lib $androidJar --output $dexDir $classFiles
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }
if (-not (Test-Path (Join-Path $dexDir 'classes.dex'))) { throw 'classes.dex not produced' }

Write-Output '== 5/7 inject dex =='
& python (Join-Path $tools 'inject_dex.py') (Join-Path $build 'base.apk') (Join-Path $dexDir 'classes.dex') (Join-Path $build 'unsigned.apk')
if ($LASTEXITCODE -ne 0) { throw 'dex injection failed' }

Write-Output '== 6/7 zipalign =='
& $zipalign -f -p 4 (Join-Path $build 'unsigned.apk') (Join-Path $build 'aligned.apk')
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

Write-Output '== 7/7 sign =='
$keystore = Join-Path $tools 'tvclock.jks'
if (-not (Test-Path $keystore)) {
    & $keytool -genkeypair -v -keystore $keystore -alias tvclock -keyalg RSA -keysize 2048 `
        -validity 10950 -storepass tvclock2026 -keypass tvclock2026 `
        -dname 'CN=TV Clock, OU=Home, O=TVClock, L=Beijing, ST=Beijing, C=CN'
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed' }
}
$finalApk = Join-Path $dist 'tvclock-v1.0.apk'
& $apksigner sign --ks $keystore --ks-key-alias tvclock --ks-pass pass:tvclock2026 --key-pass pass:tvclock2026 `
    --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true `
    --out $finalApk (Join-Path $build 'aligned.apk')
if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }

Write-Output '== verify =='
& $apksigner verify --verbose --print-certs $finalApk
& python (Join-Path $tools 'verify_apk.py') $finalApk
& $aapt2 dump badging $finalApk | Select-Object -First 25
Write-Output ('BUILD_OK -> ' + $finalApk)
