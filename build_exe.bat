@echo off
rem ============================================================
rem  Build XiaoliziLauncher (app image + MSI)
rem  ASCII ONLY. cmd.exe reads this file in the console code page,
rem  so any non-ASCII byte here turns into broken commands.
rem ============================================================
setlocal
cd /d "%~dp0"

echo [1/6] Preparing SWT runtime...
call prepare_swt.bat
if errorlevel 1 goto fail

echo [2/6] Cleaning previous output...
if exist dist rmdir /s /q dist
if exist bin rmdir /s /q bin 2>nul
if not exist bin mkdir bin
if not exist dist\input mkdir dist\input
if not exist dist\content\plugins mkdir dist\content\plugins

echo [3/6] Compiling launcher sources...
javac -encoding UTF-8 -cp "lib/*;%SWT_JAR%" -d bin src\*.java
if errorlevel 1 goto fail

echo [4/6] Compiling loader plugins...
if not exist plugins_src\META-INF\services mkdir plugins_src\META-INF\services
> plugins_src\META-INF\services\MinimalLauncher$LauncherPlugin echo FabricPlugin
>> plugins_src\META-INF\services\MinimalLauncher$LauncherPlugin echo ForgePlugin
>> plugins_src\META-INF\services\MinimalLauncher$LauncherPlugin echo NeoForgePlugin
javac -encoding UTF-8 -cp "lib/*;%SWT_JAR%;bin" -d plugins_src plugins_src\*.java
if errorlevel 1 goto fail
if not exist plugins mkdir plugins
jar cvf plugins\LoaderPlugins.jar -C plugins_src FabricPlugin.class -C plugins_src ForgePlugin.class -C plugins_src NeoForgePlugin.class -C plugins_src META-INF\services

copy /y lib\*.jar dist\input >nul
copy /y "%SWT_JAR%" dist\input\swt.jar >nul
copy /y plugins\*.jar dist\content\plugins >nul
copy /y launcher.properties dist\content\launcher.properties >nul
if exist img xcopy /e /i /y img dist\content\img >nul
if exist res xcopy /e /i /y res dist\content\res >nul

> dist\MANIFEST.MF echo Manifest-Version: 1.0
>> dist\MANIFEST.MF echo Main-Class: MinimalLauncher
>> dist\MANIFEST.MF echo Class-Path: flatlaf-3.4.1.jar gson-2.15.0.jar
>> dist\MANIFEST.MF echo  swt.jar
>> dist\MANIFEST.MF echo.
jar cfm dist\input\XiaoliziLauncher.jar dist\MANIFEST.MF -C bin .

echo [5/6] Packaging app image...
rem jpackage switches to WiX 4+ syntax as soon as it sees wix.exe on PATH.
rem This machine has a dotnet global-tool wix.exe that is NOT compatible with
rem the WiX v3 project JDK generates, so PATH is rebuilt from scratch: JDK
rem bin, WiX v3.14 bin, system dirs only.
rem Also: where javac resolves to the Oracle javapath shim (no jpackage), so
rem locate jpackage.exe instead of javac.exe.
set "JDKBIN="
if defined JAVA_HOME set "JDKBIN=%JAVA_HOME%\bin"
if exist "%JDKBIN%\jpackage.exe" goto :havejdk
for /f "delims=" %%J in ('where jpackage 2^>nul') do set "JDKBIN=%%~dpJ"
:havejdk
if "%JDKBIN:~-1%"=="\" set "JDKBIN=%JDKBIN:~0,-1%"
if not exist "%JDKBIN%\jpackage.exe" (
    echo [ERROR] jpackage.exe not found. Install a full JDK, set JAVA_HOME to it.
    goto fail
)
set "WIXBIN=C:\Program Files (x86)\WiX Toolset v3.14\bin"
set "PATH=%JDKBIN%;%WIXBIN%;%SystemRoot%\system32;%SystemRoot%;%SystemRoot%\System32\Wbem"
if not exist "%WIXBIN%\candle.exe" echo [WARN] WiX v3.14 not found, the MSI step will fail.

jpackage --type app-image --dest dist --name XiaoliziLauncher --app-version 1.4.1 --vendor "Xiaolizi" --input dist\input --main-jar XiaoliziLauncher.jar --main-class MinimalLauncher --icon launcher.ico --java-options "--enable-native-access=ALL-UNNAMED" --app-content dist\content
if errorlevel 1 goto fail

echo [6/6] Building MSI...
if not exist dist\installer mkdir dist\installer
jpackage --type msi --app-image dist\XiaoliziLauncher --dest dist\installer --name XiaoliziLauncher --vendor "Xiaolizi" --app-version 1.4.1 --icon launcher.ico --win-menu --win-menu-group "Xiaolizi Launcher" --win-shortcut --win-dir-chooser
if errorlevel 1 goto fail

echo.
echo Build OK.
echo   app : dist\XiaoliziLauncher\XiaoliziLauncher.exe
echo   msi : dist\installer\XiaoliziLauncher-1.4.1.msi
pause
exit /b 0

:fail
echo.
echo [ERROR] Build failed, see output above.
pause
exit /b 1
