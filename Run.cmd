@echo off
setlocal
cd /d "%~dp0"
if not exist "CampusReturn.jar" (
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0build.ps1"
    if errorlevel 1 goto failed
)
java -jar "CampusReturn.jar"
if errorlevel 1 goto failed
exit /b 0
:failed
echo Campus Return could not run. Check the message above and use Java 17 or later.
pause
exit /b 1
