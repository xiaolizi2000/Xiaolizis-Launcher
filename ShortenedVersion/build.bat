@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

if not exist "lib\gson-2.15.0.jar" (
    echo [错误] 缺少 lib\gson-2.15.0.jar
    exit /b 1
)
if not exist bin mkdir bin

javac -encoding UTF-8 -cp "lib\gson-2.15.0.jar" -d bin ShortCore.java ShortenedLauncher.java
if errorlevel 1 exit /b 1

echo 精简版启动器编译成功。
