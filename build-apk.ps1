$ErrorActionPreference = 'Stop'

$sourceDir = 'c:\PickleMafia\android-app'
$buildDir = 'C:\DevBuilds\picklemafia-android'
$gradleHome = 'C:\DevBuilds\gradle-home'
$javaHome = 'C:\DevTools\jdk-17\jdk-17.0.21.1+2'
$gradleBat = 'C:\DevTools\gradle-8.10.2\bin\gradle.bat'
$sdkDir = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$distDir = 'c:\PickleMafia\dist'

if (-not (Test-Path -LiteralPath $javaHome)) { throw "JDK 17 not found at $javaHome" }
if (-not (Test-Path -LiteralPath $gradleBat)) { throw "Gradle 8.10.2 not found at $gradleBat" }
if (-not (Test-Path -LiteralPath $sdkDir)) { throw "Android SDK not found at $sdkDir" }

New-Item -ItemType Directory -Force -Path $buildDir | Out-Null
New-Item -ItemType Directory -Force -Path $gradleHome | Out-Null
New-Item -ItemType Directory -Force -Path $distDir | Out-Null

robocopy $sourceDir $buildDir /MIR /XD .gradle build app\build .idea /NFL /NDL /NJH /NJS | Out-Null
if ($LASTEXITCODE -ge 8) { throw "Robocopy failed with exit code $LASTEXITCODE" }

$escapedSdk = $sdkDir.Replace('\', '\\').Replace(':', '\:')
[System.IO.File]::WriteAllText(
    (Join-Path $buildDir 'local.properties'),
    "sdk.dir=$escapedSdk`n",
    [System.Text.UTF8Encoding]::new($false)
)

$env:JAVA_HOME = $javaHome
$env:ANDROID_HOME = $sdkDir
$env:ANDROID_SDK_ROOT = $sdkDir
$env:GRADLE_USER_HOME = $gradleHome
$env:PATH = "$javaHome\bin;$env:PATH"

Push-Location -LiteralPath $buildDir
try {
    & $gradleBat assembleRelease --no-daemon --stacktrace
    if ($LASTEXITCODE -ne 0) { throw "Gradle assembleRelease failed with exit code $LASTEXITCODE" }
} finally {
    Pop-Location
}

$gradleKts = [System.IO.File]::ReadAllText((Join-Path $sourceDir 'app\build.gradle.kts'), [System.Text.UTF8Encoding]::new($false))
$verMatch = [regex]::Match($gradleKts, 'versionName\s*=\s*"([^"]+)"')
$verName = if ($verMatch.Success) { $verMatch.Groups[1].Value } else { 'dev' }
$apkSrc = Join-Path $buildDir 'app\build\outputs\apk\release\app-release.apk'
$apkDst = Join-Path $distDir "PickleMafia-v$verName.apk"
Copy-Item -LiteralPath $apkSrc -Destination $apkDst -Force

$apkInfo = Get-Item -LiteralPath $apkDst
Write-Output "BUILD_SUCCESS=true"
Write-Output "APK_PATH=$($apkInfo.FullName)"
Write-Output "APK_SIZE_MB=$([Math]::Round($apkInfo.Length / 1MB, 2))"
