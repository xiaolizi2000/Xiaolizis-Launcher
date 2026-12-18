@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"
call build.bat
if errorlevel 1 (
    pause
    exit /b 1
)
java -cp "bin;lib\gson-2.15.0.jar" ShortenedLauncher
pause
