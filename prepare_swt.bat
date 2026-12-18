@echo off
cd /d "%~dp0"

set "SWT_VERSION=3.135.0"
set "SWT_ARTIFACT=org.eclipse.swt.win32.win32.x86_64"
if /i "%PROCESSOR_ARCHITECTURE%"=="ARM64" set "SWT_ARTIFACT=org.eclipse.swt.win32.win32.aarch64"
set "SWT_DIR=build-deps\swt"
set "SWT_JAR=%SWT_DIR%\%SWT_ARTIFACT%-%SWT_VERSION%.jar"
set "SWT_URL=https://repo.maven.apache.org/maven2/org/eclipse/platform/%SWT_ARTIFACT%/%SWT_VERSION%/%SWT_ARTIFACT%-%SWT_VERSION%.jar"

rem ---------------------------------------------------------------------------
rem Locate a real JDK and prepend its bin to PATH.
rem On machines that only have the JRE on PATH, jar.exe is missing, so the old
rem "jar tf" check returned 9009 and got mistaken for a corrupt download.
rem This also makes javac / jpackage available for run.bat and build_exe.bat.
rem ---------------------------------------------------------------------------
call :locate_jdk
if not defined JAVA_BIN (
    echo [ERROR] No usable JDK found. Install JDK 21+ or set JAVA_HOME.
    exit /b 1
)
set "PATH=%JAVA_BIN%;%PATH%"
echo [INFO] Using JDK at "%JAVA_BIN%"

if not exist "%SWT_DIR%" mkdir "%SWT_DIR%"
if exist "%SWT_JAR%" (
    call :valid_jar "%SWT_JAR%"
    if not errorlevel 1 (
        if not exist "%SWT_DIR%\swt.jar" copy /y "%SWT_JAR%" "%SWT_DIR%\swt.jar" >nul
        exit /b 0
    )
    del /q "%SWT_JAR%" 2>nul
)
where curl.exe >nul 2>nul
if errorlevel 1 (
    echo [ERROR] curl.exe is required to download the SWT browser dependency.
    exit /b 1
)
echo Downloading the verified SWT native browser dependency...
curl.exe --fail --location --silent --show-error --output "%SWT_JAR%" "%SWT_URL%"
if errorlevel 1 (
    del /q "%SWT_JAR%" 2>nul
    echo [ERROR] Unable to download SWT from Maven Central. Check network or proxy.
    exit /b 1
)
call :valid_jar "%SWT_JAR%"
if errorlevel 1 (
    del /q "%SWT_JAR%" 2>nul
    echo [ERROR] Downloaded SWT archive is invalid.
    exit /b 1
)

rem Keep a copy named swt.jar: build scripts and older layout refer to it.
copy /y "%SWT_JAR%" "%SWT_DIR%\swt.jar" >nul
exit /b 0

rem ===========================================================================
rem :valid_jar <file> -- return 0 when the file is a readable jar/zip
rem Uses jar.exe when available, otherwise falls back to the PK magic bytes.
rem ===========================================================================
:valid_jar
if not exist "%~1" exit /b 1
where jar.exe >nul 2>nul
if errorlevel 1 goto valid_jar_magic
jar tf "%~1" >nul 2>nul
if errorlevel 1 exit /b 1
exit /b 0

:valid_jar_magic
powershell -NoProfile -Command "$p='%~1'; try { $s=[IO.File]::OpenRead($p); $b=New-Object byte[] 2; $null=$s.Read($b,0,2); $s.Close(); if($b[0] -eq 80 -and $b[1] -eq 75){exit 0}else{exit 1} } catch { exit 1 }"
if errorlevel 1 exit /b 1
exit /b 0

rem ===========================================================================
rem :locate_jdk -- find a JDK bin directory that contains jar.exe
rem ===========================================================================
:locate_jdk
set "JAVA_BIN="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\jar.exe" set "JAVA_BIN=%JAVA_HOME%\bin"
if defined JAVA_BIN goto :eof

for %%V in (26 25 24 23 22 21 20 19 18 17) do (
    for /d %%D in ("C:\Program Files\Java\jdk-%%V*") do (
        if not defined JAVA_BIN if exist "%%~fD\bin\jar.exe" set "JAVA_BIN=%%~fD\bin"
    )
    for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk-%%V*") do (
        if not defined JAVA_BIN if exist "%%~fD\bin\jar.exe" set "JAVA_BIN=%%~fD\bin"
    )
    for /d %%D in ("C:\Program Files\Microsoft\jdk-%%V*") do (
        if not defined JAVA_BIN if exist "%%~fD\bin\jar.exe" set "JAVA_BIN=%%~fD\bin"
    )
    for /d %%D in ("C:\Program Files\Zulu\zulu-%%V*") do (
        if not defined JAVA_BIN if exist "%%~fD\bin\jar.exe" set "JAVA_BIN=%%~fD\bin"
    )
)
if defined JAVA_BIN goto :eof

for /d %%D in ("%LOCALAPPDATA%\Programs\Eclipse Adoptium\jdk-*") do (
    if not defined JAVA_BIN if exist "%%~fD\bin\jar.exe" set "JAVA_BIN=%%~fD\bin"
)
if defined JAVA_BIN goto :eof

for /f "delims=" %%J in ('where java.exe 2^>nul') do (
    if not defined JAVA_BIN if exist "%%~dpJ..\bin\jar.exe" set "JAVA_BIN=%%~dpJ..\bin"
)
goto :eof