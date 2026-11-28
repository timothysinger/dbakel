# Cologne Navigator

Persönliche Android-App für den ÖPNV in Köln: Verbindungen mit KVB, S-Bahn und Fußwegen,
Live-Abfahrten, Linieninfo, Meldungen und gespeicherte Suchen.

Der Plan steht in [`docs/PROJEKTPLAN.md`](docs/PROJEKTPLAN.md).

## Stand

- Phase 0 (Projektgerüst): fertig
- Phase 1 (Haltestellen und Abfahrten): Haltestellensuche, „In der Nähe“, Favoriten, Live-Abfahrtstafel
- Phase 2 (Routing): Verbindungssuche mit Optionen, Ergebnisse mit früher/später, Details mit Karte, gespeicherte Suchen und Verlauf
- Übrige Bereiche: noch Platzhalter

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

## Test gegen das echte Transitous-API

Standardmäßig ausgeschaltet, damit Tests ohne Netz laufen:

```bash
TRANSITOUS_LIVE=1 ./gradlew :core:network:testDebugUnitTest --tests '*LiveTransitousTest*' -i
```

## Datenquellen

- [Transitous](https://transitous.org) – Routing, Abfahrten, Haltestellensuche
- [GTFS für Deutschland](https://gtfs.de) / DELFI e.V. – Fahrplandaten
- [OpenFreeMap](https://openfreemap.org) – Kartenkacheln, © OpenStreetMap-Mitwirkende
