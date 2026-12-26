# Cologne Navigator – Projektplan

Persönliche Android-App für den ÖPNV in Köln: KVB-Stadtbahn und -Bus, S-Bahn der DB und Fußwege.
Die App ist nur für den Eigengebrauch gedacht, deshalb dürfen kostenlose, nicht-kommerzielle Dienste wie Transitous genutzt werden.

---

## 1. Ziele

### Grundfunktionen (Version 1)
1. **Routing** mit KVB-Bussen und -Stadtbahnen, S-Bahnen und Fußwegen
2. **Live-Abfahrten** an einer Haltestelle
3. **Linieninfo**: Haltestellen in Reihenfolge und Verlauf auf der Karte
4. **Aktuelle Meldungen** von KVB und DB
5. **Gespeicherte Suchen**, mit einem Tippen erneut ausführbar

### Ergänzungen in Version 1
- Haltestellen in der Nähe (GPS)
- Favoriten-Haltestellen
- Suchverlauf (automatisch, getrennt von gespeicherten Suchen)

### Später (Version 2 und danach)
- Home-Screen-Widget mit Abfahrten bzw. der nächsten Verbindung
- Benachrichtigungen bei Verspätungen auf gespeicherten Strecken
- Fahrtbegleitung („Nächster Halt“, „Jetzt aussteigen“)

---

## 2. Datenquellen (geprüft am 28.11.2026)

| Zweck | Quelle | Status |
|---|---|---|
| Routing inkl. Fußwege und Echtzeit | **Transitous** `api.transitous.org/api/v5/plan` | ✅ getestet, Neumarkt → Ehrenfeld liefert sinnvolle Routen |
| Live-Abfahrten | **Transitous** `/api/v5/stoptimes` | ✅ getestet: Neumarkt 88 % Echtzeit, S-Bahn am Hbf 100 % |
| Haltestellensuche | **Transitous** `/api/v1/geocode` | ✅ getestet |
| Halte und Verlauf einer Fahrt | **Transitous** `/api/v5/trip` | ✅ getestet: Zwischenhalte und Streckenverlauf |
| Linienliste und Haltestellenreihenfolge | **gtfs.de Fahrplandaten** (`download.gtfs.de/germany/free/latest.zip`) | ✅ KVB enthalten (als „Verkehrsverbund Rhein-Sieg“), aber ohne `shapes.txt` |
| Meldungen DB | Link auf zuginfo.nrw (kein frei nutzbares API mit Zuordnung zu Kölner Linien) | ✅ als Link |
| Meldungen KVB | KVB-Website „Betriebslage“ auslesen | ✅ umgesetzt (kein offizielles API) |
| Karte | MapLibre mit freien OSM-Vektorkacheln (z. B. OpenFreeMap) | 🟡 Kachelquelle noch festlegen |

**Hinweise**
- Zeiten liefert Transitous in UTC; in der App immer in `Europe/Berlin` umrechnen.
- Für S-Bahn und Regionalzüge fehlt bei Transitous teilweise das Gleis. Ergänzung über das DB Timetables API ist möglich (kostenlos, 60 Anfragen pro Minute), aber erst später.
- Haltestellen-IDs von Transitous haben die Form `de-DELFI_de:05315:11111:1:11`. Der Teil nach `de-DELFI_` ist die bundesweite Haltestellen-ID (DHID) und passt zu den Fahrplandaten von gtfs.de.

---

## 3. Technik

| Bereich | Wahl |
|---|---|
| Sprache | Kotlin |
| UI | Jetpack Compose, Material 3, Dark Mode |
| Architektur | MVVM mit einseitigem Datenfluss (ViewModel + `StateFlow`), Repository-Schicht pro Datenquelle |
| Abhängigkeiten | Hilt |
| Netzwerk | Ktor Client oder Retrofit + kotlinx.serialization |
| Lokale Daten | Room (gespeicherte Suchen, Favoriten, Verlauf, Linien-Datenbank) |
| Einstellungen | DataStore |
| Karte | MapLibre Android SDK |
| Standort | Fused Location Provider |
| Hintergrundarbeit (später) | WorkManager (Widget, Benachrichtigungen) |
| Widget (später) | Jetpack Glance |
| Mindestversion | Android 8.0 (API 26) |

### Modulstruktur
```
app/                 Navigation, Theme, Einstiegspunkt
core/model/          Datenmodelle (Haltestelle, Linie, Abfahrt, Verbindung, Meldung)
core/network/        Transitous-Client, später KVB- und DB-Clients
core/database/       Room: Favoriten, gespeicherte Suchen, Verlauf, Linien
core/ui/             gemeinsame Compose-Bausteine (Linien-Badge, Zeitanzeige, Karte)
feature/home/
feature/journey/     Verbindungssuche, Ergebnisse, Details
feature/departures/  Haltestellensuche, Abfahrtstafel
feature/lines/       Linienübersicht, Liniendetail
feature/alerts/      Meldungen
feature/settings/
tools/gtfs-import/   Skript (Python + DuckDB): bereitet die Fahrplandaten für Köln auf
```

### Linien-Datenbank
Die Fahrplandaten von gtfs.de sind 350 MB groß und decken ganz Deutschland ab. Sie werden nicht in der App verarbeitet, sondern vorab mit einem Skript in `tools/gtfs-import/`:
1. Fahrplandaten herunterladen
2. Linien im Kölner Netz auswählen: KVB-Stadtbahn, KVB-Bus, S-Bahn
3. Pro Linie und Richtung die typische Haltestellenfolge bestimmen (häufigste Fahrt)
4. Ergebnis als kleine SQLite-Datei in die App packen (Ziel: unter 5 MB)

Den Streckenverlauf für die Karte holt die App bei Bedarf live über `/api/v5/trip` und speichert ihn zwischen. Fallback: Haltestellen mit geraden Linien verbinden.

---

## 4. Screens

Navigation über eine untere Leiste mit fünf Bereichen: **Start · Route · Abfahrten · Linien · Infos** (Beschriftungen auf Wunsch gekürzt). Einstellungen über das Menü oben rechts auf dem Startscreen.

### 4.1 Start
Der Einstieg für den Alltag, alles mit einem Tippen erreichbar.
- **Gespeicherte Suchen** als Karten, z. B. „Zuhause → Arbeit“. Ein Tippen startet die Suche mit „Jetzt“ als Zeit; jede Karte zeigt schon die nächste Abfahrt.
- **Favoriten-Haltestellen** mit ihren Linien in einer Zeile (auf Wunsch ohne Abfahrten)
- **In der Nähe**: die 3–5 nächsten Haltestellen per GPS mit Entfernung und nächsten Abfahrten
- **Meldungs-Hinweis** oben, falls eine Störung eine gespeicherte Strecke oder Favoriten-Linie betrifft
- Suchfeld „Wohin?“ springt direkt in die Verbindungssuche

### 4.2 Verbindungssuche
- Felder **Von** und **Nach** mit Vorschlägen beim Tippen. Vorschläge kommen aus Haltestellen, Adressen, Favoriten und dem Verlauf; dazu „Aktueller Standort“.
- Knopf zum Tauschen von Start und Ziel
- **Zeit**: „Jetzt“, oder Datum und Uhrzeit mit Umschalter Abfahrt/Ankunft
- **Optionen** (einklappbar): Verkehrsmittel (Stadtbahn, Bus, S-Bahn, Regionalzug), maximale Fußweglänge, nur barrierefreie Verbindungen
- Darunter: **zuletzt gesucht** als Liste

### 4.3 Verbindungsergebnisse
- Liste der Verbindungen mit Abfahrt → Ankunft, Dauer, Zahl der Umstiege
- Pro Verbindung eine **Kette aus Linien-Badges** in KVB-Farben, z. B. `🚶 3 min › [3] › 🚶 2 min`
- **Echtzeit** hervorgehoben: grün pünktlich, orange/rot verspätet, durchgestrichen bei Ausfall
- „Früher“ und „Später“ zum Blättern
- Stern-Knopf oben: **Suche speichern**, mit Name, z. B. „Zur Arbeit“

### 4.4 Verbindungsdetail
- **Karte** oben mit dem ganzen Weg: Fahrten in Linienfarbe, Fußwege gestrichelt
- Darunter eine **Zeitleiste** der Abschnitte:
  - Fahrt: Linie, Richtung, Abfahrtsgleis, geplante und tatsächliche Zeit, aufklappbare Zwischenhalte
  - Fußweg: Dauer und Strecke
  - Umstieg: verfügbare Umstiegszeit, Warnung bei knappem Anschluss
- Meldungen, die eine Fahrt betreffen, direkt am Abschnitt
- Aktionen: Teilen, Teilstrecke in den Abfahrten öffnen

### 4.5 Abfahrten: Haltestellensuche
- Suchfeld mit Vorschlägen
- Darunter Favoriten und „In der Nähe“
- Umschalter Liste/Karte; die Karte zeigt Haltestellen im Umkreis

### 4.6 Abfahrtstafel
- Kopf: Haltestellenname, Stern für **Favorit**, Uhrzeit der letzten Aktualisierung
- Filterchips für Linien und Verkehrsmittel, z. B. nur Stadtbahn oder nur Linie 18
- Liste der Abfahrten: **Linien-Badge · Ziel · Gleis · Minuten bis zur Abfahrt** (z. B. „in 4 min“, später als Uhrzeit), Verspätung farbig, Ausfälle durchgestrichen
- Automatische Aktualisierung alle 30–60 Sekunden, solange der Screen sichtbar ist; dazu Ziehen zum Aktualisieren
- Tippen auf eine Abfahrt öffnet den **Fahrtverlauf** (4.8)

### 4.7 Linienübersicht
- Gruppiert nach **Stadtbahn**, **S-Bahn** und **Bus**
- Pro Linie: Badge in Linienfarbe, Endhaltestellen („Weiden West ↔ Königsforst“)
- Suche nach Liniennummer
- Hinweis-Symbol bei Linien mit aktueller Meldung

### 4.8 Liniendetail und Fahrtverlauf
- Umschalter für die **Richtung**
- **Karte** mit Linienverlauf und Haltestellen; Tippen auf eine Haltestelle öffnet deren Abfahrten
- **Haltestellenliste** als senkrechte Linie mit Punkten in Linienfarbe; Umsteigemöglichkeiten als kleine Badges der anderen Linien
- Meldungen zur Linie oben
- Als **Fahrtverlauf** (aus der Abfahrtstafel geöffnet) zeigt derselbe Screen eine konkrete Fahrt mit Echtzeit pro Halt; schon passierte Halte sind ausgegraut

### 4.9 Meldungen
- Tabs oder Filter: **Alle · KVB · DB**, dazu „Nur meine Linien“
- Pro Meldung: betroffene Linien als Badges, Titel, Zeitraum, aufklappbarer Text
- Tippen auf eine Linie öffnet das Liniendetail

### 4.10 Einstellungen
- Gespeicherte Suchen und Favoriten verwalten: umbenennen, sortieren, löschen
- Verlauf löschen
- Design: hell, dunkel oder wie das System
- Datenquellen und Lizenzen (Transitous, gtfs.de/DELFI, OpenStreetMap)

---

## 5. Phasen

**Stand 29.11.2026:** Phasen 0–4 fertig und auf GitHub grün. Phase 5 umgesetzt (Startscreen, Einstellungen,
Fehlerzustände, Barrierefreiheit); offen ist nur der Alltagstest („eine Woche ohne grobe Fehler“) durch den Nutzer.
Abweichungen vom ursprünglichen Plan, die schon umgesetzt sind:
- Favoriten und „In der Nähe“ stehen vorerst in der Haltestellensuche (Abfahrten) und in der Ortsauswahl der Verbindungssuche.
- Gespeicherte Suchen und Verlauf stehen in der Verbindungssuche.
- Karten mit hochziehbarer Liste (drei Stellungen), Stationsnamen beim Antippen.
- Linienboxen öffnen überall die Linie.
- DB-Meldungen nur als Link auf zuginfo.nrw; KVB-Meldungen in der App.
- Linienverläufe kommen live aus einer aktuellen Fahrt (Transitous) und werden gespeichert; Liniendaten fest in der App
  (`regions/<id>.json`, je Verkehrsverbund bzw. Kreis ohne Verbund, deutschlandweit).
- Startscreen: Meldungshinweis nur für Linien der nächsten Verbindung einer gespeicherten Suche (es gibt keine
  „Favoriten-Linien“); Favoriten und „In der Nähe“ zeigen nur noch Linien, ohne Meldungssymbol.
- Startscreen „Wohin?“: Schnellsuche nur fürs Ziel direkt auf dem Startscreen; „Verbindung suchen“ zeigt ab
  dem aktuellen Standort direkt die Ergebnisliste (Tab „Route“ markiert), ohne die Suchmaske.
- Einstellungen ohne Standard-Optionen für die Suche (auf Wunsch des Nutzers): Die Optionen stehen nur in der
  Verbindungssuche selbst; gespeicherte Suchen behalten ihre eigenen Optionen.
- Fehlerzustände: Leiste „Keine Internetverbindung“ über der Navigation; Fehlermeldungen unterscheiden
  „kein Internet“ und „Transitous bzw. KVB-Seite nicht erreichbar“ und bieten „Erneut versuchen“.


### Phase 0 – Projektgerüst (ca. 1–2 Tage)
- Android-Projekt mit Gradle (Kotlin DSL), Versionskatalog, Modulstruktur
- Compose, Material-3-Theme, Dark Mode, untere Navigation mit leeren Screens
- Hilt, Room und Netzwerk-Client einrichten
- GitHub Actions: Build und Unit-Tests bei jedem Push
- **Fertig, wenn:** die App startet und alle fünf Bereiche anwählbar sind

### Phase 1 – Haltestellen und Abfahrten (ca. 3–4 Tage)
- Transitous-Client: `geocode` und `stoptimes`
- Screens 4.5 und 4.6 mit automatischer Aktualisierung
- Linien-Badges in KVB-Farben (gemeinsamer Baustein)
- Favoriten-Haltestellen (Room)
- „In der Nähe“ mit Standortberechtigung
- **Fertig, wenn:** die Live-Abfahrten am Neumarkt mit Verspätungen angezeigt werden

### Phase 2 – Routing (ca. 4–5 Tage)
- Transitous `plan`: Suche, Ergebnisliste, Blättern mit früher/später
- Screens 4.2, 4.3 und 4.4, inklusive Karte (MapLibre)
- Verlauf und **gespeicherte Suchen** (Room)
- **Fertig, wenn:** eine gespeicherte Suche „Zuhause → Arbeit“ mit einem Tippen Verbindungen mit Echtzeit liefert

### Phase 3 – Linieninfo (ca. 3–4 Tage)
- Skript `tools/gtfs-import/` (Python + DuckDB) für die Linien-Datenbank
- Screens 4.7 und 4.8 inklusive Fahrtverlauf über `/api/v5/trip`
- Linienverlauf auf der Karte, zwischengespeichert
- **Fertig, wenn:** alle 12 Stadtbahnlinien und die S-Bahnen mit Haltestellen und Karte angezeigt werden

### Phase 4 – Meldungen (ca. 3–5 Tage, mit Klärung vorab)
- Klären: Liefert Transitous Meldungen (bei einer aktiven Störung testen)? Wie ist die Störungsseite der KVB aufgebaut?
- DB-Meldungen einbinden, entweder über Transitous oder direkt aus dem Echtzeitfeed von gtfs.de über eine eigene Komponente
- KVB-Meldungen über die Website auslesen, robust gegen Änderungen (bei Fehlern Hinweis statt Absturz)
- Screen 4.9, Hinweise an Linien, Abfahrten und Verbindungen
- **Fertig, wenn:** eine aktuelle Störung bei KVB und bei DB in der App erscheint

### Phase 5 – Startscreen und Feinschliff (ca. 2–3 Tage) ✅ umgesetzt, Alltagstest offen
- Screen 4.1 mit allen Karten
- Screen 4.10
- Fehlerzustände (kein Netz, Transitous nicht erreichbar), Ladezustände, leere Zustände
- Barrierefreiheit: Kontraste, TalkBack-Beschriftungen, große Schrift
- **Fertig, wenn:** die App im Alltag eine Woche lang ohne grobe Fehler genutzt werden kann

### Danach (Version 2)
- Widget (Glance)
- Benachrichtigungen für gespeicherte Strecken (WorkManager)
- Gleise für S-Bahn und Regionalzüge über das DB Timetables API
- Eventuell eigener MOTIS-Server, falls Transitous nicht zuverlässig genug ist

---

## 6. Risiken

| Risiko | Auswirkung | Gegenmaßnahme |
|---|---|---|
| Transitous ändert das API | Routing und Abfahrten gehen nicht | Datenquelle hinter einer Schnittstelle kapseln, damit später ein eigener MOTIS-Server oder eine andere Quelle eingesetzt werden kann |
| Echtzeit fehlt zeitweise (z. B. nach Fahrplanwechsel bei DELFI) | Nur Planzeiten | Planzeiten klar als solche kennzeichnen |
| KVB-Website ändert sich | KVB-Meldungen fallen aus | Fehler abfangen, Hinweis anzeigen, Parser einfach anpassbar halten |
| Kein offizielles KVB-Meldungs-API | Lücke bei Funktion 4 | Bei VRS nachfragen, ob der eigene Echtzeitfeed Meldungen enthält (api@vrs.de) |
| Fahrplandaten ändern sich | Linieninfo veraltet | Import-Skript regelmäßig neu ausführen, z. B. per GitHub Action monatlich |

---

## 7. Offene Punkte
- ~~Kachelquelle für die Karte festlegen~~ → OpenFreeMap (Positron)
- ~~Liefert Transitous Störungsmeldungen?~~ → derzeit nicht
- ~~Aufbau der KVB-Störungsseite untersuchen~~ → umgesetzt
- ~~KVB-Linienfarben~~ → von Transitous, beim Import gespeichert (Köln); andere Regionen bekommen Farben mit den gespeicherten Verläufen
- App-Name und Icon
- ~~Suche am Standort statt am Kölner Dom gewichten~~ → Standort (sonst Regionsmitte), dazu schon gewählte Orte
- ~~U-Bahn als eigenes Verkehrsmittel~~ → U-Bahn, Stadtbahn und Straßenbahn getrennt, nach Name und Lage (`UrbanRail.kt`).
  Vorschlag, vom Nutzer noch zu bestätigen: Stadtbahnen ohne „U“ im Namen (Köln/Bonn, Hannover, Bielefeld) behalten das U-Symbol
- Deutschlandweit, noch offen: Nürnberger Buslinien stehen in den Daten als Straßenbahn (z. B. 36, N6); Meldungen von Transitous an Verbindungen/Abfahrten;
  Linienboxen außerhalb der gewählten Region öffnen nicht die gleichnamige Linie der Region (Abgleich über Halte)
