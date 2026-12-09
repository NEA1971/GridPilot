# GridPilot

A classic Android home screen launcher inspired by Nova Launcher – free and open source (GPLv3),
without ads, tracking or Google services.

*Deutsch: siehe unten.*

## Features

- **Home screen & dock:** freely definable grid (2–12 × 2–12), up to 9 pages, dock with 0–9 slots,
  drag & drop with swapping and page flipping at the edge, folders (drop an app onto another app),
  optional drawer button
- **App drawer:** own column count for portrait and landscape, search, tabs by category or custom,
  drawer folders, hide apps
- **Widgets:** all Android widgets with drag & drop and resize handles; built-in toggle widget
  (torch, rotation, sound/vibrate/silent, brightness, two-keyboard switch; Wi-Fi, Bluetooth,
  internet and location open the Android panel)
- **Main orientation:** portrait on phones, landscape on tablets (automatic); the other orientation
  is calculated rotated
- **Backup & restore** to a file of your choice, including widgets; missing apps appear as
  greyed-out placeholders
- **Languages:** English, German (selectable in the app on Android 13+)

## Building

Requirements: JDK 17 or 21, Android SDK (platform 35, build-tools 35.0.0).

```bash
./gradlew assembleRelease   # unsigned release APK in app/build/outputs/apk/release/
./gradlew assembleDebug     # debug APK
```

On Debian/Ubuntu, `setup_debian.sh` installs JDK 21 and the Android command line tools to
`~/Android/Sdk`; `build.sh` builds a debug APK and installs it via adb if a device is connected.

### Optional permission

Direct keyboard switching in the toggle widget needs a one-time grant:

```bash
adb shell pm grant io.github.nea1971.gridpilot android.permission.WRITE_SECURE_SETTINGS
```

Without it, the keyboard toggle opens the system keyboard picker.

## About the development

GridPilot was written with the help of an AI assistant (Claude by Anthropic). Every version is
reviewed, built and tested on real devices by the author before release.

## License

GNU General Public License v3.0 – see [LICENSE](LICENSE).

---

# GridPilot (Deutsch)

Klassischer Android-Startbildschirm nach dem Vorbild von Nova Launcher – frei und quelloffen
(GPLv3), ohne Werbung, Tracking oder Google-Dienste.

## Funktionen

- **Desktop & Dock:** frei einstellbares Raster (2–12 × 2–12), bis zu 9 Seiten, Dock mit 0–9 Plätzen,
  Drag & Drop mit Tauschen und Umblättern am Rand, Ordner (App auf App ziehen), optionaler Drawer-Button
- **App-Drawer:** eigene Spaltenzahl hochkant und quer, Suche, Reiter nach Kategorie oder
  benutzerdefiniert, Drawer-Ordner, Apps ausblenden
- **Widgets:** alle Android-Widgets mit Drag & Drop und Größen-Anfassern; eigenes Schalter-Widget
  (Taschenlampe, Drehung, Ton/Vibration/Lautlos, Helligkeit, Umschalten zwischen zwei Tastaturen;
  WLAN, Bluetooth, Internet und Standort öffnen das Android-Fenster)
- **Hauptausrichtung:** Handy hochkant, Tablet quer (automatisch); die andere Ausrichtung wird
  gedreht berechnet
- **Sichern & Wiederherstellen** in eine Datei Deiner Wahl, inklusive Widgets; fehlende Apps
  erscheinen als ausgegraute Platzhalter
- **Sprachen:** Deutsch, Englisch (ab Android 13 in der App wählbar)

## Bauen

Voraussetzungen: JDK 17 oder 21, Android-SDK (Plattform 35, Build-Tools 35.0.0).

```bash
./gradlew assembleRelease   # unsignierte Release-APK in app/build/outputs/apk/release/
./gradlew assembleDebug     # Debug-APK
```

Unter Debian/Ubuntu richtet `setup_debian.sh` JDK 21 und die Android-Kommandozeilentools in
`~/Android/Sdk` ein; `build.sh` baut eine Debug-APK und installiert sie per adb, wenn ein Gerät
angeschlossen ist.

### Optionale Berechtigung

Für direktes Umschalten der Tastatur im Schalter-Widget einmalig:

```bash
adb shell pm grant io.github.nea1971.gridpilot android.permission.WRITE_SECURE_SETTINGS
```

Ohne Freigabe öffnet der Tastatur-Schalter die Tastaturauswahl von Android.

## Zur Entwicklung

GridPilot wurde mit Hilfe eines KI-Assistenten (Claude von Anthropic) geschrieben. Jede Version wird
vor der Veröffentlichung vom Autor geprüft, gebaut und auf echten Geräten getestet.

## Lizenz

GNU General Public License v3.0 – siehe [LICENSE](LICENSE).
