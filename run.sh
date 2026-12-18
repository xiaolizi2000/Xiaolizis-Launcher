#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")"

SWT_JAR="$(sh prepare_swt.sh)"
mkdir -p bin
javac -encoding UTF-8 -cp "lib/*:$SWT_JAR" -d bin src/*.java
java --enable-native-access=ALL-UNNAMED -cp "bin:lib/*:$SWT_JAR" MinimalLauncher
