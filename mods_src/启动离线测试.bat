@echo off
setlocal
set "SCRIPT=%~dp0launch-offline.ps1"
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT%"
if errorlevel 1 (
    echo.
    echo Offline test launch failed. Check the error above.
    pause
)
endlocal
