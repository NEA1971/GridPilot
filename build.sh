#!/usr/bin/env bash
# GridPilot – APKs (Standard und Lite) bauen und (falls ein Handy per USB verbunden ist) installieren
set -euo pipefail

cd "$(dirname "$(readlink -f "$0")")"
PROJ="$(basename "$PWD")"                      # z. B. GridPilot_2026-12-07a
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"

if [ ! -d "$ANDROID_HOME/platforms" ]; then
    echo "Android-SDK nicht gefunden unter $ANDROID_HOME – bitte zuerst ./setup_debian.sh ausführen."
    exit 1
fi

# Gradle 8.11 braucht Java 17–23; das System-Java (z. B. Java 25) wird deshalb nicht verwendet
J21=""
for d in /usr/lib/jvm/java-21-openjdk-amd64 /usr/lib/jvm/java-21-openjdk /usr/lib/jvm/java-17-openjdk-amd64; do
    if [ -x "$d/bin/java" ]; then J21="$d"; break; fi
done
if [ -z "$J21" ]; then
    echo "Java 21 nicht gefunden – bitte zuerst ./setup_debian.sh ausführen."
    exit 1
fi
export JAVA_HOME="$J21"
echo "Verwende Java aus $JAVA_HOME"

echo "sdk.dir=$ANDROID_HOME" > local.properties
chmod +x gradlew

echo "== APK bauen (beim ersten Mal werden ca. 1 GB Bausteine geladen, das dauert) =="
./gradlew --no-daemon assembleDebug

# Zwei Ausgaben: Standard (mit Benachrichtigungs-Plaketten) und Lite (ohne)
VER="$(grep -m1 'versionName' app/build.gradle.kts | sed 's/.*"\(.*\)".*/\1/')"
APK="app/build/outputs/apk/standard/debug/app-standard-debug.apk"
APK_LITE="app/build/outputs/apk/lite/debug/app-lite-debug.apk"
OUT="GridPilot-$VER.apk"
OUT_LITE="GridPilot-$VER-lite.apk"
cp "$APK" "$OUT"
cp "$APK_LITE" "$OUT_LITE"
echo "APKs fertig (diese beiden an das GitHub-Release hängen):"
echo "  $PWD/$OUT"
echo "  $PWD/$OUT_LITE"

# Optional: Kopie der APKs in einen Ordner (z. B. einen synchronisierten Cloud-Ordner)
#   GRIDPILOT_COPY_DIR=/pfad/zum/ordner ./build.sh
if [ -n "${GRIDPILOT_COPY_DIR:-}" ] && [ -d "$GRIDPILOT_COPY_DIR" ]; then
    for f in "$OUT" "$OUT_LITE"; do
        if [ -e "$GRIDPILOT_COPY_DIR/$f" ]; then
            echo "In $GRIDPILOT_COPY_DIR liegt schon $f – nicht überschrieben."
        else
            cp "$f" "$GRIDPILOT_COPY_DIR/$f"
            echo "Kopie abgelegt: $GRIDPILOT_COPY_DIR/$f"
        fi
    done
fi

ADB="$ANDROID_HOME/platform-tools/adb"
STATE="$("$ADB" get-state 2>/dev/null || true)"
if [ "$STATE" = "device" ]; then
    echo "== Handy gefunden – installiere die Standard-Ausgabe =="
    "$ADB" install -r "$APK"
    echo "Installiert."
else
    echo "Kein freigegebenes Handy per USB gefunden – nichts installiert."
    echo "Handy anschließen, USB-Debugging-Abfrage bestätigen und dann installieren mit:"
    echo "  $ADB wait-for-device && $ADB install -r $PWD/$OUT"
fi
