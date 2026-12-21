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
- **Notification badges** (number or dot) on desktop, dock and folders – standard edition only
- **Update check** against the GitHub releases (once a day, can be switched off)

## Editions

Each release has two APKs:

- `GridPilot-x.y.z.apk` – **standard**, with notification badges (needs access to notifications)
- `GridPilot-x.y.z-lite.apk` – **lite**, without notification badges. Use this one where Play Protect
  blocks apps that request access to notifications (e.g. managed or company phones).

Both are the same app; one can be installed over the other.

## Building

Requirements: JDK 17 or 21, Android SDK (platform 35, build-tools 35.0.0).

```bash
./gradlew assembleStandardRelease   # unsigned release APK, standard edition
./gradlew assembleLiteRelease       # unsigned release APK, lite edition
./gradlew assembleDebug             # debug APKs of both editions
```

On Debian/Ubuntu, `setup_debian.sh` installs JDK 21 and the Android command line tools to
`~/Android/Sdk`; `build.sh` builds both debug APKs and installs the standard edition via adb if a
device is connected.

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
- **Benachrichtigungs-Plaketten** (Zahl oder Punkt) auf Desktop, Dock und Ordnern – nur Standard-Ausgabe
- **Update-Prüfung** über die GitHub-Releases (einmal täglich, abschaltbar)

## Ausgaben

Jedes Release enthält zwei APKs:

- `GridPilot-x.y.z.apk` – **Standard**, mit Benachrichtigungs-Plaketten (braucht Zugriff auf Benachrichtigungen)
- `GridPilot-x.y.z-lite.apk` – **Lite**, ohne Plaketten. Für Geräte, auf denen Play Protect Apps mit
  Zugriff auf Benachrichtigungen sperrt (z. B. verwaltete Firmenhandys).

Beide sind dieselbe App und lassen sich übereinander installieren.

## Bauen

Voraussetzungen: JDK 17 oder 21, Android-SDK (Plattform 35, Build-Tools 35.0.0).

```bash
./gradlew assembleStandardRelease   # unsignierte Release-APK, Standard-Ausgabe
./gradlew assembleLiteRelease       # unsignierte Release-APK, Lite-Ausgabe
./gradlew assembleDebug             # Debug-APKs beider Ausgaben
```

Unter Debian/Ubuntu richtet `setup_debian.sh` JDK 21 und die Android-Kommandozeilentools in
`~/Android/Sdk` ein; `build.sh` baut beide Debug-APKs und installiert die Standard-Ausgabe per adb,
wenn ein Gerät angeschlossen ist.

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
