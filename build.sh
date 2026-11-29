#!/bin/bash
# Yayın APK'sını derler. "./build.sh install" USB ile bağlı telefona da kurar.
set -e
cd "$(dirname "$0")"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"

./gradlew assembleRelease

APK="app/build/outputs/apk/release/sade-lite-release.apk"
echo "APK: $PWD/$APK"

# İmzayı denetle: debug anahtarıyla imzalı APK yayınlanmamalı.
APKSIGNER="$(ls "$ANDROID_HOME"/build-tools/*/apksigner 2>/dev/null | sort | tail -1)"
if [ -n "$APKSIGNER" ]; then
    CERT="$("$APKSIGNER" verify --print-certs "$APK" | grep "certificate DN" | head -1)"
    echo "İmza: $CERT"
    case "$CERT" in
        *"Android Debug"*) echo "UYARI: Bu APK debug anahtarıyla imzalı. Yayınlamadan önce keystore.properties oluştur." ;;
    esac
fi

if [ "$1" = "install" ]; then
    "$ANDROID_HOME/platform-tools/adb" install -r "$APK"
fi
