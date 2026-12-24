@echo off
setlocal
title SmartVault Launcher
cd /d "%~dp0"

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\start-smartvault.ps1"
set "EXIT_CODE=%ERRORLEVEL%"

echo.
if not "%EXIT_CODE%"=="0" (
    echo SmartVault could not be started. Review the error above.
    pause
    exit /b %EXIT_CODE%
)

timeout /t 5 >nul
exit /b 0
