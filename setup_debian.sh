#!/usr/bin/env bash
# GridPilot – einmalige Einrichtung der Android-Build-Umgebung auf Debian 13
# Installiert: Java 21, Android-Kommandozeilentools, Android-SDK 35, platform-tools (adb)
# Ziel: ~/Android/Sdk   (außerhalb synchronisierter Cloud-Ordner)
set -euo pipefail

SDK="$HOME/Android/Sdk"
CLT_URL="https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"

echo "== 1/4  Debian-Pakete installieren (sudo-Passwort wird abgefragt) =="
sudo apt-get update
sudo apt-get install -y openjdk-21-jdk-headless unzip wget
# udev-Regeln, damit das Handy per USB erkannt wird (falls das Paket fehlt, geht es auch ohne)
sudo apt-get install -y android-sdk-platform-tools-common || true

echo "== 2/4  Android-Kommandozeilentools nach $SDK =="
mkdir -p "$SDK/cmdline-tools"
if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
    TMP="$(mktemp -d)"
    wget -q --show-progress -O "$TMP/clt.zip" "$CLT_URL"
    unzip -q "$TMP/clt.zip" -d "$TMP"
    rm -rf "$SDK/cmdline-tools/latest"
    mv "$TMP/cmdline-tools" "$SDK/cmdline-tools/latest"
    rm -rf "$TMP"
else
    echo "   schon vorhanden – übersprungen"
fi

echo "== 3/4  SDK-Pakete laden (Lizenzen werden automatisch akzeptiert) =="
export ANDROID_HOME="$SDK"
SDKM="$SDK/cmdline-tools/latest/bin/sdkmanager"
yes | "$SDKM" --sdk_root="$SDK" --licenses >/dev/null || true
"$SDKM" --sdk_root="$SDK" "platform-tools" "platforms;android-35" "build-tools;35.0.0"

echo "== 4/4  Umgebungsvariablen in ~/.bashrc eintragen =="
if ! grep -q 'ANDROID_HOME=' "$HOME/.bashrc"; then
    {
        echo ''
        echo '# Android-SDK (GridPilot)'
        echo 'export ANDROID_HOME="$HOME/Android/Sdk"'
        echo 'export PATH="$PATH:$ANDROID_HOME/platform-tools"'
    } >> "$HOME/.bashrc"
    echo "   eingetragen"
else
    echo "   schon vorhanden – übersprungen"
fi

echo
echo "Fertig. Java:  $(java -version 2>&1 | head -n1)"
echo "       adb:   $SDK/platform-tools/adb"
echo "Jetzt im Projektordner ./build.sh ausführen."
