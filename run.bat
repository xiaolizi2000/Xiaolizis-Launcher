@echo off
cd /d "%~dp0"

echo =========================================
echo  正在编译代码...
echo =========================================

if exist bin rmdir /s /q bin 2>nul
if not exist bin mkdir bin
call prepare_swt.bat
if errorlevel 1 (
    echo [错误] 无法准备现代浏览器运行依赖。
    pause
    exit /b 1
)
javac -encoding UTF-8 -cp "lib/*;%SWT_JAR%" -d bin src\*.java
if errorlevel 1 (
    echo.
    echo [错误] 编译失败了！
    pause
    exit /b
)

echo 编译成功！正在启动...
set "LAUNCH_RETRY="
:launch
java --enable-native-access=ALL-UNNAMED -cp "bin;lib/*;%SWT_JAR%" MinimalLauncher
if errorlevel 1 if not defined LAUNCH_RETRY (
    set "LAUNCH_RETRY=1"
    echo [提示] 首次启动异常，正在自动重试一次...
    goto launch
)
pause
