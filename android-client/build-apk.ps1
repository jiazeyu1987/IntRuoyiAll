param(
    [Parameter(Mandatory=$true)][string]$SdkRoot,
    [string]$AndroidBuildHome = $env:ANDROID_BUILD_HOME
)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
if ([string]::IsNullOrWhiteSpace($AndroidBuildHome)) { throw 'ANDROID_BUILD_HOME is required. Start the Android terminal on E: or pass -AndroidBuildHome.' }
$key = Join-Path $AndroidBuildHome 'signing/IntRuoyiAndroidBuild/android-debug.keystore'
if (!(Test-Path -LiteralPath $key -PathType Leaf)) { throw "Original signing key missing: $key" }
$env:TEMP = Join-Path $AndroidBuildHome 'temp'
$env:TMP = $env:TEMP
New-Item -ItemType Directory -Path $env:TEMP -Force | Out-Null
$platform = Join-Path $SdkRoot 'platforms/android-36/android.jar'
$tools = Join-Path $SdkRoot 'build-tools/35.0.0'
if (!(Test-Path -LiteralPath $platform)) { throw "Required SDK platform missing: $platform" }
foreach ($tool in @('aapt2.exe', 'd8.bat', 'zipalign.exe', 'apksigner.bat')) {
    if (!(Test-Path -LiteralPath (Join-Path $tools $tool))) { throw "Required tool missing: $tool" }
}
foreach ($tool in @('java', 'javac', 'jar', 'keytool')) {
    if (!(Get-Command $tool -ErrorAction SilentlyContinue)) { throw "Required command missing: $tool" }
}
function Run-Checked([string]$Executable, [string[]]$Arguments) {
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Command failed ($LASTEXITCODE): $Executable" }
}
$version = [TimeZoneInfo]::ConvertTimeBySystemTimeZoneId([DateTime]::UtcNow, 'China Standard Time').ToString('yyyy-MM-dd-HH-mm-ss')
$build = Join-Path $PSScriptRoot ('build/' + $version + '-' + [Guid]::NewGuid().ToString('N'))
$classes = Join-Path $build 'classes'
$dex = Join-Path $build 'dex'
New-Item -ItemType Directory -Force -Path $classes,$dex | Out-Null
$resources = Join-Path $build 'resources.zip'
Run-Checked (Join-Path $tools 'aapt2.exe') @('compile', '--dir', (Join-Path $PSScriptRoot 'res'), '-o', $resources)
$unsigned = Join-Path $build 'unsigned.apk'
Run-Checked (Join-Path $tools 'aapt2.exe') @('link', '-o', $unsigned, '--manifest', (Join-Path $PSScriptRoot 'AndroidManifest.xml'), '-I', $platform, '--min-sdk-version', '30', '--target-sdk-version', '35', '--version-name', $version, $resources)
$sources = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java' | ForEach-Object FullName)
Run-Checked 'javac' (@('-J-Dfile.encoding=UTF-8', '-J-Duser.language=en', '-encoding', 'UTF-8', '--release', '8', '-classpath', $platform, '-d', $classes) + $sources)
$classesJar = Join-Path $build 'classes.jar'
Run-Checked 'jar' @('cf', $classesJar, '-C', $classes, '.')
Run-Checked (Join-Path $tools 'd8.bat') @('--lib', $platform, '--min-api', '30', '--output', $dex, $classesJar)
Run-Checked 'jar' @('uf', $unsigned, '-C', $dex, 'classes.dex')
$aligned = Join-Path $build 'aligned.apk'
Run-Checked (Join-Path $tools 'zipalign.exe') @('-f', '4', $unsigned, $aligned)
$output = Join-Path (Split-Path -Parent $PSScriptRoot) 'output/android'
New-Item -ItemType Directory -Force -Path $output | Out-Null
$apk = Join-Path $output "IntRuoyi-$version-debug.apk"
Run-Checked (Join-Path $tools 'apksigner.bat') @('sign', '--ks', $key, '--ks-key-alias', 'androiddebugkey', '--ks-pass', 'pass:android', '--key-pass', 'pass:android', '--out', $apk, $aligned)
Run-Checked (Join-Path $tools 'apksigner.bat') @('verify', '--verbose', $apk)
Run-Checked (Join-Path $tools 'aapt2.exe') @('dump', 'badging', $apk)
Get-FileHash -LiteralPath $apk -Algorithm SHA256
Write-Output "APK: $apk"
