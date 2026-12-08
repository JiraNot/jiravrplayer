$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (-not $env:JAVA_HOME) {
  $jbr = "$env:ProgramFiles\Android\Android Studio\jbr"
  if (Test-Path "$jbr\bin\javac.exe") { $env:JAVA_HOME = $jbr }
}
if ($env:JAVA_HOME -and -not (Test-Path "$env:JAVA_HOME\bin\javac.exe")) {
  throw 'JAVA_HOME must point to a JDK, not a Java runtime. Use JDK 17 or 21.'
}
if (-not $env:JAVA_HOME -and -not (Get-Command javac -ErrorAction SilentlyContinue)) {
  throw 'A JDK is required. Install Android Studio or set JAVA_HOME to JDK 17 or 21.'
}
if (-not $env:ANDROID_HOME -and -not $env:ANDROID_SDK_ROOT) {
  $sdk = "$env:LOCALAPPDATA\Android\Sdk"
  if (Test-Path $sdk) { $env:ANDROID_HOME = $sdk }
  elseif (-not (Test-Path '.\local.properties')) { throw 'Install Android SDK Platform 35 and Build Tools 35.0.0 in Android Studio first.' }
}
if (-not (Test-Path '.\gradle\wrapper\gradle-wrapper.jar')) {
  throw 'The Gradle wrapper is missing. Extract the complete JiraVRPlayer source ZIP.'
}
& .\gradlew.bat ':app:assembleDebug' ':app:testDebugUnitTest' '--stacktrace'
if ($LASTEXITCODE -ne 0) { throw 'Build failed. See output above.' }
Write-Host 'APK: app\build\outputs\apk\debug\app-debug.apk'
