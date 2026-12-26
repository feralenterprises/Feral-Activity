@echo off
setlocal EnableExtensions DisableDelayedExpansion
title Feral Activity - RuneLite playtest
if not exist "%~dp0Start-FeralActivity.ps1" (
    echo Extract the entire ZIP before launching Feral Activity.
    pause
    exit /b 1
)
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Start-FeralActivity.ps1"
set "result=%ERRORLEVEL%"
if not "%result%"=="0" (
    echo Feral Activity stopped. See the error above.
    pause
)
exit /b %result%
