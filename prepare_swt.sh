#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")"

SWT_VERSION=3.135.0
OS="$(uname -s)"
ARCH="$(uname -m)"
case "$OS:$ARCH" in
  Linux:x86_64|Linux:amd64) SWT_ARTIFACT=org.eclipse.swt.gtk.linux.x86_64 ;;
  Linux:aarch64|Linux:arm64) SWT_ARTIFACT=org.eclipse.swt.gtk.linux.aarch64 ;;
  Darwin:x86_64) SWT_ARTIFACT=org.eclipse.swt.cocoa.macosx.x86_64 ;;
  Darwin:arm64|Darwin:aarch64) SWT_ARTIFACT=org.eclipse.swt.cocoa.macosx.aarch64 ;;
  *)
    echo "Unsupported SWT target: $OS $ARCH" >&2
    exit 1
    ;;
esac

SWT_DIR=build-deps/swt
SWT_JAR="$SWT_DIR/$SWT_ARTIFACT-$SWT_VERSION.jar"
SWT_URL="https://repo.maven.apache.org/maven2/org/eclipse/platform/$SWT_ARTIFACT/$SWT_VERSION/$SWT_ARTIFACT-$SWT_VERSION.jar"
mkdir -p "$SWT_DIR"
if [ -s "$SWT_JAR" ] && ! jar tf "$SWT_JAR" >/dev/null 2>&1; then
  rm -f "$SWT_JAR"
fi
if [ ! -s "$SWT_JAR" ]; then
  curl --fail --location --silent --show-error --output "$SWT_JAR" "$SWT_URL" || {
    rm -f "$SWT_JAR"
    echo "Unable to download SWT from Maven Central." >&2
    exit 1
  }
fi
jar tf "$SWT_JAR" >/dev/null
printf '%s\n' "$SWT_JAR"
