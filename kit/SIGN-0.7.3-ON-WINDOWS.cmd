@echo off
rem RBSB-Weather for Android: sign 0.7.3 and the 0.7.2.1 rollback on Windows. Double-click this file.
rem Runs sign-0.7.3-rc.ps1 in Windows PowerShell 5.1 for this run only (no system settings changed).
rem Created By Shane BlackbuRn
cd /d "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0sign-0.7.3-rc.ps1"
echo.
pause
