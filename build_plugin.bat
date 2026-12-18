@echo off
cd /d "%~dp0"

echo =========================================
echo  正在编译所有 Mod 加载器插件...
echo =========================================

call prepare_swt.bat
if errorlevel 1 exit /b 1

if not exist plugins mkdir plugins
if not exist plugins_src mkdir plugins_src

rem ServiceLoader config
if not exist plugins_src\META-INF\services mkdir plugins_src\META-INF\services
echo FabricPlugin> plugins_src\META-INF\services\MinimalLauncher$LauncherPlugin
echo ForgePlugin>> plugins_src\META-INF\services\MinimalLauncher$LauncherPlugin
echo NeoForgePlugin>> plugins_src\META-INF\services\MinimalLauncher$LauncherPlugin

javac -encoding UTF-8 -cp "lib/*;%SWT_JAR%;bin" -d plugins_src plugins_src\*.java
if errorlevel 1 (
    echo.
    echo [错误] 编译失败了！
    pause
    exit /b
)

echo 编译成功，正在打包 jar...
jar cvf plugins\LoaderPlugins.jar -C plugins_src FabricPlugin.class -C plugins_src ForgePlugin.class -C plugins_src NeoForgePlugin.class -C plugins_src META-INF\services

echo.
echo 所有加载器插件生成完毕，已放入 plugins 文件夹！
pause
