@echo off
setlocal
title Stop SmartVault
cd /d "%~dp0"

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\stop-smartvault.ps1"
set "EXIT_CODE=%ERRORLEVEL%"

echo.
timeout /t 3 >nul
exit /b %EXIT_CODE%
