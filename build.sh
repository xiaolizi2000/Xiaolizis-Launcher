#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")"

SWT_JAR="$(sh prepare_swt.sh)"
mkdir -p bin plugins plugins_src/META-INF/services dist/input dist/content/plugins

javac -encoding UTF-8 -cp "lib/*:$SWT_JAR" -d bin src/*.java
printf 'FabricPlugin\nForgePlugin\nNeoForgePlugin\n' > 'plugins_src/META-INF/services/MinimalLauncher$LauncherPlugin'
javac -encoding UTF-8 -cp "lib/*:$SWT_JAR:bin" -d plugins_src plugins_src/*.java
jar cf plugins/LoaderPlugins.jar \
  -C plugins_src FabricPlugin.class \
  -C plugins_src ForgePlugin.class \
  -C plugins_src NeoForgePlugin.class \
  -C plugins_src META-INF/services

cp lib/*.jar dist/input/
cp "$SWT_JAR" dist/input/swt.jar
cp plugins/LoaderPlugins.jar dist/content/plugins/
cp launcher.properties dist/content/
for resource in img res; do
  if [ -d "$resource" ]; then cp -R "$resource" dist/content/; fi
done

printf 'Manifest-Version: 1.0\nMain-Class: MinimalLauncher\nClass-Path: flatlaf-3.4.1.jar gson-2.15.0.jar\n swt.jar\n\n' > dist/MANIFEST.MF
jar cfm dist/input/XiaoliziLauncher.jar dist/MANIFEST.MF -C bin .
jpackage --type app-image --dest dist --name XiaoliziLauncher --app-version 1.4.1 \
  --vendor Xiaolizi --input dist/input --main-jar XiaoliziLauncher.jar \
  --main-class MinimalLauncher --java-options "--enable-native-access=ALL-UNNAMED" \
  --app-content dist/content
