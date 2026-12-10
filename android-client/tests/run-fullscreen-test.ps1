param(
    [Parameter(Mandatory=$true)][string]$SdkRoot,
    [Parameter(Mandatory=$true)][string]$Serial,
    [string]$AndroidBuildHome = $env:ANDROID_BUILD_HOME
)
$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($AndroidBuildHome)) { throw 'ANDROID_BUILD_HOME is required. Start the Android terminal on E: or pass -AndroidBuildHome.' }
$key = Join-Path $AndroidBuildHome 'signing/IntRuoyiAndroidBuild/android-debug.keystore'
if (!(Test-Path -LiteralPath $key -PathType Leaf)) { throw "Original signing key missing: $key" }
$env:TEMP = Join-Path $AndroidBuildHome 'temp'
$env:TMP = $env:TEMP
New-Item -ItemType Directory -Path $env:TEMP -Force | Out-Null
function Run-Checked([string]$Executable, [string[]]$Arguments) {
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Command failed ($LASTEXITCODE): $Executable" }
}
$platform = Join-Path $SdkRoot 'platforms/android-36/android.jar'
$tools = Join-Path $SdkRoot 'build-tools/35.0.0'
$adb = Join-Path $SdkRoot 'platform-tools/adb.exe'
$build = Join-Path (Split-Path -Parent $PSScriptRoot) ('build/test-' + [Guid]::NewGuid().ToString('N'))
$classes = Join-Path $build 'classes'
$dex = Join-Path $build 'dex'
New-Item -ItemType Directory -Force -Path $classes,$dex | Out-Null
$unsigned = Join-Path $build 'unsigned.apk'
Run-Checked (Join-Path $tools 'aapt2.exe') @('link', '-o', $unsigned, '--manifest', (Join-Path $PSScriptRoot 'AndroidManifest.xml'), '-I', $platform)
Run-Checked 'javac' @('-J-Duser.language=en', '-encoding', 'UTF-8', '--release', '8', '-classpath', $platform, '-d', $classes, (Join-Path $PSScriptRoot 'FullscreenTest.java'))
$jar = Join-Path $build 'tests.jar'
Run-Checked 'jar' @('cf', $jar, '-C', $classes, '.')
Run-Checked (Join-Path $tools 'd8.bat') @('--lib', $platform, '--min-api', '30', '--output', $dex, $jar)
Run-Checked 'jar' @('uf', $unsigned, '-C', $dex, 'classes.dex')
$aligned = Join-Path $build 'aligned.apk'
Run-Checked (Join-Path $tools 'zipalign.exe') @('-f', '4', $unsigned, $aligned)
$apk = Join-Path $build 'fullscreen-tests.apk'
Run-Checked (Join-Path $tools 'apksigner.bat') @('sign', '--ks', $key, '--ks-key-alias', 'androiddebugkey', '--ks-pass', 'pass:android', '--key-pass', 'pass:android', '--out', $apk, $aligned)
Run-Checked $adb @('-s', $Serial, 'install', '-r', $apk)
$result = & $adb -s $Serial shell am instrument -w com.intruoyi.tablet.tests/.FullscreenTest
if ($LASTEXITCODE -ne 0) { throw 'Instrumentation command failed' }
$result
if (($result -join "`n") -notmatch 'result=PASS:') { throw 'Fullscreen integration test failed' }
