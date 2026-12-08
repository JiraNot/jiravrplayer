# Run on a Windows computer on the same LAN as the phone.
# Example: .\install-s23-wifi.ps1 -DeviceSerial 'PHONE_IP:PORT' -Apk '.\player.apk'
# Use the connection port shown on the Wireless debugging main page.
# Pairing codes are entered separately through adb; this script never requests or logs them.
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateNotNullOrEmpty()]
    [string]$DeviceSerial,
    [string]$Apk
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'
$script:InstallLog = Join-Path $PSScriptRoot 'install-s23-wifi.log'
$script:CanWriteLog = $true

function Write-InstallMessage {
    param([string]$Message)
    Write-Host $Message
    if ($script:CanWriteLog) {
        try {
            Add-Content -LiteralPath $script:InstallLog -Value ('[{0}] {1}' -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $Message) -Encoding UTF8
        } catch {
            $script:CanWriteLog = $false
            Write-Host 'The log file cannot be written; results will remain visible in this window.'
        }
    }
}

# ProcessStartInfo.ArgumentList is unavailable in Windows PowerShell 5.1.
# Quote arguments using Windows command-line rules; do not invoke a command shell.
function ConvertTo-WindowsArgument {
    param([AllowEmptyString()][string]$Value)
    $quoted = New-Object System.Text.StringBuilder
    [void]$quoted.Append('"')
    $slashes = 0
    foreach ($character in $Value.ToCharArray()) {
        if ($character -eq '\') {
            $slashes++
        } elseif ($character -eq '"') {
            [void]$quoted.Append(('\' * (2 * $slashes + 1)))
            [void]$quoted.Append('"')
            $slashes = 0
        } else {
            [void]$quoted.Append(('\' * $slashes))
            [void]$quoted.Append($character)
            $slashes = 0
        }
    }
    [void]$quoted.Append(('\' * (2 * $slashes)))
    [void]$quoted.Append('"')
    return $quoted.ToString()
}

function Find-Adb {
    $onPath = Get-Command 'adb.exe' -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($null -ne $onPath) { return $onPath.Source }
    $sdkRoots = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)
    if ($env:LOCALAPPDATA) { $sdkRoots += (Join-Path $env:LOCALAPPDATA 'Android\Sdk') }
    foreach ($sdkRoot in $sdkRoots) {
        if ([string]::IsNullOrWhiteSpace($sdkRoot)) { continue }
        $candidate = Join-Path $sdkRoot 'platform-tools\adb.exe'
        if (Test-Path -LiteralPath $candidate -PathType Leaf) { return (Get-Item -LiteralPath $candidate).FullName }
    }
    return $null
}

function Invoke-Adb {
    param(
        [string[]]$AdbArguments,
        [ValidateRange(1, 600)][int]$TimeoutSeconds = 30
    )
    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = New-Object System.Diagnostics.ProcessStartInfo
    $process.StartInfo.FileName = $script:AdbPath
    $process.StartInfo.Arguments = (($AdbArguments | ForEach-Object { ConvertTo-WindowsArgument $_ }) -join ' ')
    $process.StartInfo.UseShellExecute = $false
    $process.StartInfo.CreateNoWindow = $true
    $process.StartInfo.RedirectStandardOutput = $true
    $process.StartInfo.RedirectStandardError = $true
    try {
        if (-not $process.Start()) { throw 'Could not start adb.' }
        # Drain both streams asynchronously so a full output pipe cannot block adb.
        $stdoutTask = $process.StandardOutput.ReadToEndAsync()
        $stderrTask = $process.StandardError.ReadToEndAsync()
        $timedOut = -not $process.WaitForExit($TimeoutSeconds * 1000)
        if ($timedOut) {
            try { $process.Kill() } catch { }
            [void]$process.WaitForExit(5000)
        }
        $exitCode = -1
        if ($process.HasExited) { $exitCode = $process.ExitCode }
        $stdout = ''
        $stderr = ''
        # Bound output collection too, including when an adb daemon inherits a pipe.
        if ($stdoutTask.Wait(3000)) { $stdout = $stdoutTask.Result.Trim() }
        if ($stderrTask.Wait(3000)) { $stderr = $stderrTask.Result.Trim() }
        if ($stdout) { Write-InstallMessage $stdout }
        if ($stderr) { Write-InstallMessage $stderr }
        if ($timedOut) { Write-InstallMessage ('adb timed out after {0} seconds. No automatic retry will be made.' -f $TimeoutSeconds) }
        return [pscustomobject]@{ ExitCode = $exitCode; TimedOut = $timedOut; Stdout = $stdout; Stderr = $stderr }
    } finally {
        $process.Dispose()
    }
}

function Show-ConnectionHelp {
    Write-InstallMessage 'Keep the Windows computer and phone on the same LAN. Enable Developer options > Wireless debugging on the phone.'
    Write-InstallMessage 'Check the current IP address and connection port on the Wireless debugging main page; they can change.'
    Write-InstallMessage 'If pairing is required, open Pair device with pairing code on the phone, then run this separately:'
    Write-InstallMessage ('  & "{0}" pair PHONE_IP:PAIRING_PORT' -f $script:AdbPath)
    Write-InstallMessage 'Enter the six-digit code only when adb asks for it. The pairing port is different from the connection port.'
    Write-InstallMessage 'After pairing, rerun this helper with -DeviceSerial PHONE_IP:CONNECTION_PORT. Do not use the pairing port for installation.'
}

try {
    if ($env:OS -ne 'Windows_NT') { throw 'This helper must run on Windows, on the same LAN as the phone.' }
    # Accept a host/IPv4 address or bracketed IPv6 address followed by an explicit port.
    $endpointMatch = [regex]::Match($DeviceSerial, '^(?:[A-Za-z0-9][A-Za-z0-9.-]*|\[[0-9A-Fa-f:]+\]):([0-9]{1,5})$')
    if (-not $endpointMatch.Success) {
        throw 'Use -DeviceSerial PHONE_IP:PORT from the Wireless debugging main page.'
    }
    $connectionPort = [int]$endpointMatch.Groups[1].Value
    if ($connectionPort -lt 1 -or $connectionPort -gt 65535) { throw 'The connection port must be between 1 and 65535.' }

    Write-InstallMessage 'Jira VR Player Wi-Fi installation started.'
    $script:AdbPath = Find-Adb
    if ([string]::IsNullOrWhiteSpace($script:AdbPath)) {
        Write-InstallMessage 'adb.exe was not found in PATH or the standard Android SDK platform-tools folders.'
        Write-InstallMessage 'Official Windows download: https://dl.google.com/android/repository/platform-tools-latest-windows.zip'
        Write-InstallMessage 'Official instructions: https://developer.android.com/tools/releases/platform-tools'
        throw 'Extract Android Platform-Tools, add its folder to PATH for this session, and rerun this helper.'
    }

    if ([string]::IsNullOrWhiteSpace($Apk)) {
        $apkCandidates = @(
            (Join-Path $PSScriptRoot 'JiraVRPlayer-v0.1.3-alpha-debug.apk'),
            (Join-Path $PSScriptRoot 'app-debug.apk'),
            (Join-Path $PSScriptRoot 'app\build\outputs\apk\debug\app-debug.apk'),
            (Join-Path (Get-Location).Path 'JiraVRPlayer-v0.1.3-alpha-debug.apk'),
            (Join-Path $PSScriptRoot 'JiraVRPlayer-v0.1.2-alpha-debug.apk'),
            (Join-Path (Get-Location).Path 'JiraVRPlayer-v0.1.2-alpha-debug.apk'),
            (Join-Path $PSScriptRoot 'JiraVRPlayer-v0.1.1-alpha-debug.apk'),
            (Join-Path (Get-Location).Path 'JiraVRPlayer-v0.1.1-alpha-debug.apk')
        )
        $Apk = $apkCandidates | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
    }
    if ([string]::IsNullOrWhiteSpace($Apk) -or -not (Test-Path -LiteralPath $Apk -PathType Leaf)) {
        throw 'APK not found. Put JiraVRPlayer-v0.1.3-alpha-debug.apk beside this script, build the project, or supply -Apk "C:\path\player.apk".'
    }
    $apkFile = Get-Item -LiteralPath $Apk
    if ($apkFile.Extension -ine '.apk') { throw 'The -Apk path must point to an .apk file.' }
    Write-InstallMessage ('APK: {0}' -f $apkFile.FullName)
    Write-InstallMessage 'Connecting to the specified phone...'
    $connect = Invoke-Adb -AdbArguments @('connect', $DeviceSerial) -TimeoutSeconds 25
    $connectOutput = $connect.Stdout + "`n" + $connect.Stderr
    if ($connect.TimedOut -or $connect.ExitCode -ne 0 -or $connectOutput -notmatch '(?m)^\s*(already connected to|connected to)\s+') {
        Show-ConnectionHelp
        throw 'adb did not confirm a connection. No installation was attempted.'
    }
    $state = Invoke-Adb -AdbArguments @('-s', $DeviceSerial, 'get-state') -TimeoutSeconds 15
    if ($state.TimedOut -or $state.ExitCode -ne 0 -or $state.Stdout -ne 'device') {
        Show-ConnectionHelp
        throw 'The selected phone is offline, unauthorized, or unavailable. No installation was attempted.'
    }

    Write-InstallMessage 'Installing on the selected phone with adb install -r; existing app data is retained.'
    $install = Invoke-Adb -AdbArguments @('-s', $DeviceSerial, 'install', '-r', $apkFile.FullName) -TimeoutSeconds 180
    if ($install.TimedOut -or $install.ExitCode -ne 0 -or $install.Stdout -notmatch '(?m)^\s*Success\s*$') {
        if (($install.Stdout + $install.Stderr) -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE') {
            Write-InstallMessage 'The existing app uses a different signing key. It was not uninstalled; retain a backup before deciding how to replace it.'
        }
        throw 'Installation was not confirmed. Review the adb result above. This helper will not uninstall the app or retry automatically.'
    }
    Write-InstallMessage 'Installation succeeded. Starting Jira VR Player...'
    $launchArgs = @('-s', $DeviceSerial, 'shell', 'am', 'start', '-W', '-n', 'com.jira.vrplayer/.MainActivity')
    $launch = Invoke-Adb -AdbArguments $launchArgs -TimeoutSeconds 35
    for ($retry = 0; $retry -lt 3 -and $launch.ExitCode -eq 0 -and
        $launch.Stdout -match '(?m)^\s*Activity:.*PackageUpdateActivity\s*$'; $retry++) {
        Start-Sleep -Seconds 1
        $launch = Invoke-Adb -AdbArguments $launchArgs -TimeoutSeconds 35
    }
    if ($launch.TimedOut -or $launch.ExitCode -ne 0 -or
        $launch.Stdout -notmatch '(?m)^\s*Status:\s*ok\s*$' -or
        $launch.Stdout -notmatch '(?m)^\s*Activity:\s*com\.jira\.vrplayer/(?:com\.jira\.vrplayer)?\.MainActivity\s*$') {
        throw 'The APK was installed, but app launch was not confirmed. Open Jira VR Player from the phone launcher and check the result.'
    }
    Write-InstallMessage 'Done: Android confirmed installation and activity launch. Check playback and headset controls on the phone.'
    Write-InstallMessage ('Log: {0}' -f $script:InstallLog)
    exit 0
} catch {
    Write-InstallMessage ('ERROR: {0}' -f $_.Exception.Message)
    exit 1
}
