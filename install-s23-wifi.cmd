@echo off
setlocal
rem Run on Windows on the same LAN as the phone. Not executed on Windows during development.
rem Example: install-s23-wifi.cmd -DeviceSerial PHONE_IP:PORT -Apk "C:\path\player.apk"
rem The PowerShell helper records results in install-s23-wifi.log; it never reads a pairing code.
where powershell.exe >nul 2>&1
if errorlevel 1 (
    echo ERROR: Windows PowerShell was not found. Run install-s23-wifi.ps1 in PowerShell 5.1 or newer.
    exit /b 1
)
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0install-s23-wifi.ps1" %*
set "JIRA_VR_INSTALL_EXIT=%ERRORLEVEL%"
echo.
echo Installer exit code: %JIRA_VR_INSTALL_EXIT%
echo Results log, when writable: "%~dp0install-s23-wifi.log"
exit /b %JIRA_VR_INSTALL_EXIT%
