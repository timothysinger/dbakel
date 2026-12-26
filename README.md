# DBakel (Projekt „Cologne Navigator“)

Persönliche Android-App für den ÖPNV in Köln: Verbindungen mit KVB, S-Bahn und Fußwegen,
Live-Abfahrten, Linieninfo, Meldungen und gespeicherte Suchen.

Der Plan steht in [`docs/PROJEKTPLAN.md`](docs/PROJEKTPLAN.md).

## Nur für den Eigengebrauch

DBakel ist ein privates Hobbyprojekt. Die App wird nicht im Play Store oder anderswo angeboten,
hat keine Nutzerbasis und wird nicht kommerziell genutzt. Der Quellcode ist offen, damit er
nachvollziehbar ist und die Bedingungen der genutzten Dienste erfüllt sind – nicht als Produkt.

- Keine Gewähr für Fahrplan- und Echtzeitdaten. Verbindlich sind die Angaben von KVB, VRS und DB.
- Kein offizielles Angebot der KVB, des VRS oder der Deutschen Bahn AG und mit ihnen nicht verbunden.
  Der Name „DBakel“ ist ein Wortspiel (Debakel) über das tägliche Chaos im Nahverkehr, keine Marke der Bahn.
- Wer den Code für eine eigene App nutzt, muss sich selbst um die Bedingungen der Datenquellen kümmern
  (siehe unten), insbesondere um die von Transitous.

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
signiert, damit lokale und GitHub-Builds sich gegenseitig updaten können.
Der Schlüssel ist bewusst öffentlich (Passwort „android“) und taugt damit nur für den Eigengebrauch,
nicht zum Signieren einer veröffentlichten App. Die Versionsnummer
(`versionCode`) steigt automatisch mit jedem Build.
Bei jedem Push baut GitHub Actions die App und stellt die APK als Download bereit.

## Liniendaten aktualisieren

`app/src/main/assets/regions/` enthält je Region (Verkehrsverbund oder Kreis ohne Verbund) die Linien mit
Haltestellenfolgen, dazu `index.json`. `app/src/main/assets/stops/` fasst daraus alle
Haltestellen Deutschlands für die Karte „Ziel wählen“ zusammen (`tools/gtfs-import/build_stops.py`, läuft beim Import mit).
Die Regionen stehen als Kreislisten in `tools/gtfs-import/regions.json`.
Erzeugt werden die Dateien aus den Fahrplandaten von gtfs.de; der Kreis jeder Haltestelle kommt aus dem
Zentralen Haltestellenverzeichnis (npm-Paket `zhv-json`), die Kreisnamen von Destatis (npm-Paket `landkreise-deutschland`):

```bash
pip install duckdb
curl -o latest.zip https://download.gtfs.de/germany/free/latest.zip && unzip latest.zip -d gtfs
python3 tools/gtfs-import/import_regions.py --gtfs-dir gtfs --work-dir /tmp/regionen --label <Stand der Daten>
```

Das Skript schreibt auch den Bericht `docs/regionen-entwurf.md` (Linien je Region). Farben und Streckenverläufe aus
den bisherigen Dateien bleiben erhalten. Weitere Verläufe lädt die App bei Bedarf von Transitous und speichert sie.

**Monatlich automatisch:** Der GitHub-Lauf „Liniendaten“ (`.github/workflows/liniendaten.yml`) macht das am 5. jedes
Monats und öffnet einen Pull Request mit den neuen Daten; nach `main` schreibt er nie. Vorher vergleicht
`tools/gtfs-import/check_regions.py` neu mit bisher. Verliert z. B. eine Region über 30 % ihrer Linien, schlägt der Lauf
fehl und es entsteht kein Pull Request. Ist der Rückgang echt: Lauf von Hand starten und „trotzdem“ ankreuzen.
Nötig ist die Einstellung Settings → Actions → General → „Allow GitHub Actions to create and approve pull requests“.
GitHub schaltet Zeitpläne nach 60 Tagen ohne Aktivität im Repository ab (dann unter „Actions“ wieder einschalten).

## Test gegen das echte Transitous-API

Standardmäßig ausgeschaltet, damit Tests ohne Netz laufen:

```bash
TRANSITOUS_LIVE=1 ./gradlew :core:network:testDebugUnitTest --tests '*LiveTransitousTest*' -i
TRANSITOUS_LIVE=1 ./gradlew :core:data:testDebugUnitTest --tests '*LiveLinesTest*' -i
```

## Datenquellen

- [Transitous](https://transitous.org) – Routing, Abfahrten, Haltestellensuche.
  Daten der [hier aufgeführten Quellen](https://transitous.org/sources/) und © OpenStreetMap-Mitwirkende (ODbL)
- [GTFS für Deutschland](https://gtfs.de) / DELFI e.V. – Fahrplandaten
- [KVB Betriebslage](https://www.kvb.koeln/fahrtinfo/betriebslage/) – Störungsmeldungen (Webseite, kein API)
- [OpenFreeMap](https://openfreemap.org) – Kartenkacheln, © OpenStreetMap-Mitwirkende
- [zuginfo.nrw](https://www.zuginfo.nrw) – Meldungen zu S-Bahn und Regionalverkehr (nur als Link)

Die Quellen stehen auch in der App unter Einstellungen → „Datenquellen und Lizenzen“.

### Nutzung von Transitous

Transitous ist ein freiwillig betriebener Dienst für freie, nicht-kommerzielle Software
([Nutzungsbedingungen](https://transitous.org/api/)). DBakel hält sich daran:

- Quellcode offen (GPL-3.0), keine kommerzielle Nutzung.
- Wenig Last: ein Nutzer, Anfragen nur auf Knopfdruck bzw. für eigene gemerkte Fahrten.
- Jede Anfrage trägt einen User-Agent mit App-Name, Version und Kontakt
  (`core/network/.../HttpClientFactory.kt`, Version aus `cn.versionName` in `gradle.properties`).
- Link auf die Datenquellen von Transitous in der App.
- Nur `api.transitous.org`, kein Staging und keine internen Server.

## Lizenz

Der Quellcode steht unter der [GNU General Public License v3.0 oder neuer](LICENSE) (GPL-3.0-or-later).
Für die Daten gelten die Lizenzen der jeweiligen Quellen, z. B. CC BY 4.0 für die Fahrplandaten von
gtfs.de/DELFI in `app/src/main/assets/regions/` und die ODbL für OpenStreetMap.
