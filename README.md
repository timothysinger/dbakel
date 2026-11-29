# KVBesser (Projekt „Cologne Navigator“)

Persönliche Android-App für den ÖPNV in Köln: Verbindungen mit KVB, S-Bahn und Fußwegen,
Live-Abfahrten, Linieninfo, Meldungen und gespeicherte Suchen.

Der Plan steht in [`docs/PROJEKTPLAN.md`](docs/PROJEKTPLAN.md).

## Stand

- Phase 0 (Projektgerüst): fertig
- Phase 1 (Haltestellen und Abfahrten): Haltestellensuche, „In der Nähe“, Favoriten, Live-Abfahrtstafel
- Phase 2 (Routing): Verbindungssuche mit Optionen, Ergebnisse mit früher/später, Details mit Karte, gespeicherte Suchen und Verlauf
- Phase 3 (Linieninfo): Linienübersicht, Liniendetail mit Karte und Umsteigelinien, Fahrtverlauf aus der Abfahrtstafel
- Phase 4 (Meldungen): KVB-Meldungen von der Seite „Betriebslage“, Hinweise an Linien und Abfahrten; DB-Meldungen als Link auf zuginfo.nrw
- Phase 5 (Feinschliff): Startscreen mit gespeicherten Suchen, Favoriten und „In der Nähe“, Einstellungen
  (Design, Verwalten, Verlauf, Lizenzen), Fehlerzustände mit „Erneut versuchen“, Offline-Hinweis,
  Kontraste und TalkBack-Beschriftungen
- Danach: Linienkarte mit Ein-/Ausblenden (einzeln, nach Verkehrsmittel, alle), Abfahrten an einem Halt zur Zeit
  einer Fahrt (aus dem Fahrtverlauf)

## Aufbau

```
app/                 Einstieg, Navigation
core/model/          Datenmodelle (reines Kotlin)
core/network/        HTTP-Client für Transitous
core/database/       Room-Datenbank (Favoriten usw.)
core/data/           Repositories und Standort, Schnittstelle zwischen Daten und Features
core/ui/             Theme und gemeinsame Compose-Bausteine
core/map/            Karte (MapLibre, Kacheln von OpenFreeMap)
feature/*            ein Modul pro Bereich
build-logic/         gemeinsame Gradle-Konfiguration
```

## Bauen

Voraussetzungen: JDK 17 oder neuer, Android SDK (Plattform 35).

```bash
./gradlew assembleDebug
```

Tests inklusive UI-Test mit Robolectric (läuft ohne Gerät):

```bash
./gradlew testDebugUnitTest :core:model:test
```

Screenshots der Screens neu aufnehmen (landen in `app/screenshots/`):

```bash
./gradlew :app:testDebugUnitTest -Proborazzi.test.record=true
```

Die fertige Debug-APK liegt unter `app/build/outputs/apk/debug/app-debug.apk`.
Sie enthält nur 64-Bit-ARM-Code (`arm64-v8a`) und wird mit dem festen Schlüssel `app/debug.keystore`
signiert, damit lokale und GitHub-Builds sich gegenseitig updaten können. Die Versionsnummer
(`versionCode`) steigt automatisch mit jedem Build.
Bei jedem Push baut GitHub Actions die App und stellt die APK als Download bereit.

## Liniendaten aktualisieren

`app/src/main/assets/lines.json` enthält Linien und Haltestellenfolgen (Stadtbahn, S-Bahn, VRS-Busse in Köln).
Sie wird aus den Fahrplandaten von gtfs.de erzeugt; die Linienfarben kommen von Transitous:

```bash
pip install duckdb
python3 tools/gtfs-import/import_lines.py
python3 tools/gtfs-import/fetch_shapes.py   # Streckenverläufe von Transitous (einige Minuten)
```

Ohne `--gtfs-dir` lädt das Skript die Fahrplandaten (~350 MB) selbst herunter.

## Test gegen das echte Transitous-API

Standardmäßig ausgeschaltet, damit Tests ohne Netz laufen:

```bash
TRANSITOUS_LIVE=1 ./gradlew :core:network:testDebugUnitTest --tests '*LiveTransitousTest*' -i
TRANSITOUS_LIVE=1 ./gradlew :core:data:testDebugUnitTest --tests '*LiveLinesTest*' -i
```

## Datenquellen

- [Transitous](https://transitous.org) – Routing, Abfahrten, Haltestellensuche
- [GTFS für Deutschland](https://gtfs.de) / DELFI e.V. – Fahrplandaten
- [KVB Betriebslage](https://www.kvb.koeln/fahrtinfo/betriebslage/) – Störungsmeldungen (Webseite, kein API)
- [OpenFreeMap](https://openfreemap.org) – Kartenkacheln, © OpenStreetMap-Mitwirkende
