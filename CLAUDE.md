# Cologne Navigator – Hinweise für die Arbeit am Projekt

App-Name „DBakel“ (Wortspiel, früher „KVBesser“; Projekt, Paket und User-Agent heißen weiter „Cologne Navigator“).
Keine Bahn-Optik (kein Rot, kein „DB“-Kasten), damit es klar ein Wortspiel bleibt.
Persönliche Android-App (Kotlin, Jetpack Compose) für den ÖPNV in Köln. Nur für den Eigengebrauch.
Plan und Stand: `docs/PROJEKTPLAN.md`. Aufbau, Bauen, Datenquellen: `README.md`.
Kommunikation mit dem Nutzer auf Deutsch; Texte in der App auf Deutsch.

## Bauen und testen

- Android SDK erwartet unter `/opt/android-sdk` (`local.properties` mit `sdk.dir`), Plattform 35.
  In Cloud-Sessions installiert das Setup-Skript der Umgebung „cologne-navigator“ beides.
- Alles lokal Mögliche:
  ```bash
  ./gradlew assembleDebug assembleRelease :core:model:test :core:network:testDebugUnitTest \
    :core:ui:testDebugUnitTest :core:data:testDebugUnitTest :core:map:testDebugUnitTest :feature:departures:testDebugUnitTest \
    :feature:journey:testDebugUnitTest :feature:lines:testDebugUnitTest :feature:alerts:testDebugUnitTest \
    :feature:home:testDebugUnitTest :feature:settings:testDebugUnitTest :app:compileDebugUnitTestKotlin -x :app:hiltAggregateDepsDebugUnitTest
  ```
- **Die UI-Tests der App (`app/src/test/.../NavigationTest.kt`, Robolectric + Hilt) laufen nur auf
  GitHub Actions.** Lokal liefert Maven Central `nativeruntime-dist-compat` (158 MB) über den Proxy
  mit HTTP 429. Ein lokaler Spiegel per Gradle-Init-Skript wurde als Umgehung abgelehnt; nicht erneut versuchen.
  Nach jedem Push den Lauf „Android CI“ prüfen (Jobs „Debug-APK“ und „Tests“).
- Optionale Live-Tests gegen das echte Transitous-API: `TRANSITOUS_LIVE=1` (siehe README).
- Configuration Cache ist aus (KSP 2.1.0-1.0.29 nicht kompatibel).

## Stolperstellen (bereits gelöst – so lassen)

- **Robolectric-Looper:** Unter Robolectric läuft die Uhr des Main-Loopers nicht von selbst. Warten im
  UI-Test nur mit `waitFor { … }` aus `NavigationTest` (lässt den Looper in 100-ms-Schritten laufen),
  nicht mit `composeRule.waitUntil`. Sonst laufen z. B. Debounces nie ab.
- **Dialoge mit Textfeld** (`AlertDialog`) hängen unter Robolectric (`AppNotIdleException`). UI-Tests meiden
  sie; die Logik dahinter wird in ViewModel-Tests geprüft.
- **Navigationsargumente:** ViewModels lesen sie direkt aus `SavedStateHandle` (z. B. `boardStop()`,
  `journeyQuery()`, `lineId()`), nicht mit `toRoute()` – das braucht Android-Klassen und bricht JVM-Tests.
- **Karte (MapLibre)** im TextureView-Modus (`textureMode(true)`), damit sie bei Seitenwechseln mit ausblendet
  (SurfaceView blieb kurz stehen). Läuft nicht unter Robolectric: Tests setzen `LocalMapsEnabled provides false`.
  Kartenverhalten (Gesten, Zoom, Etiketten) kann nur der Nutzer auf dem Handy prüfen – so auch sagen.
- **Signatur:** `app/debug.keystore` ist bewusst eingecheckt (fester Debug-Schlüssel), damit lokale und
  GitHub-APKs sich gegenseitig updaten lassen. `versionCode` = Minuten seit 1.1.2026. Debug-APK nur `arm64-v8a`.
- **Gradle-Skripte:** `java.time` ist dort von der `java`-Erweiterung verdeckt – oben importieren.
- **Fehler und Leerzustände** über `ErrorMessage`/`StatusMessage` aus `core:ui`; `LocalIsOnline` (aus dem
  `NetworkMonitor`) entscheidet zwischen „Keine Internetverbindung“ und „… nicht erreichbar“.
- **Farben für Verspätungen** (`DelayColors`) hängen vom Design ab und sind daher nur in Composables lesbar.
- **„Wohin?“** auf dem Startscreen ist eine Schnellsuche nur fürs Ziel (Vorschläge, kein Standort/keine Nähe).
  Die Suchmaske von „Route“ erscheint dabei nie: Der Startscreen bleibt stehen, bis der Standort da ist
  (`HomeViewModel.quickQuery`, Standort schon beim Antippen des Felds per `prefetchLocation`), dann öffnet sich
  direkt die Ergebnisliste (wie bei gespeicherten Suchen). Feldtext über `TextFieldValue` (Cursor am Ende).
- **Ziel auf der Karte** (Kartensymbol im Feld „Wohin?“, `StopPickerRoute` in `feature:home`): Halte aus
  ganz Deutschland, unabhängig von der Region (vom Nutzer so gewünscht): `StopMapRepository`, Dateien `assets/stops` aus `tools/gtfs-import/build_stops.py`
  (Bahnhalte in einer Datei, Bushalte in Kacheln von 0,25°). Geladen wird nur der sichtbare Ausschnitt (`RouteMap(onViewportChange = …)`):
  Bahnhalte immer klein sichtbar, ihre Namen und die Bushalte ab Zoom 12, Namen der Bushalte erst ab 12,7 (`subtle` + `lateLabel`). Blass das Stadtbahnnetz der gewählten Region.
  `RouteMap(onMarkerClick = …)` wählt den nächsten Halt in Fingerbreite (über `MapMarker.id`). „Verbindung suchen“ sucht die
  Transitous-Haltestelle zur Lage (sonst Koordinaten), gibt das Ziel per `setPickedDestination` an den Startscreen
  zurück und startet dort die Schnellsuche.
  Dieselbe Karte in der Ortsauswahl von „Route“ („Auf der Karte wählen“, `JourneyStopPickerRoute(from)`): trägt den Halt per
  `setPickedPlace` in das offene Feld ein, ohne gleich zu suchen.
  Und in der Abfahrtssuche (Kartensymbol im Suchfeld, `DepartureStopPickerRoute`): öffnet direkt die Abfahrtstafel; ohne
  Transitous-Haltestelle steht der Grund auf der Karte (`confirmStop`).
- **Uhrzeit der Suche** (`DateTimeDialog`): nur Ziffernblatt (Material `TimePicker`), im Querformat die Zeit daneben.
  Eintippen wurde auf Wunsch entfernt.
- **Home** (`AppSettings.home`, nur Koordinaten): `Place.Kind.HOME`, Name „Home“. Festlegen auf `HomeLocationRoute`
  (`feature:settings`, Karte mit festem Pin in der Mitte, `RouteMap(onCameraIdle = …)`), erreichbar aus den Einstellungen,
  aus der Ortsauswahl von „Route“ und dem Home-Knopf im Feld „Wohin?“, solange nichts festgelegt ist. Danach wird Home
  automatisch eingetragen bzw. die Schnellsuche gestartet. Suchen mit Home nutzen immer die aktuellen Koordinaten.
- **Verbindung hierher** (Abfahrtstafel, Knopf oben): Standort ermitteln, dann direkt `JourneyResultsRoute`.
- **Verbindungen durchwischen** (Detailseite): `JourneyDetailRoute(journeyIds, index)` trägt alle IDs der Ergebnisliste;
  `HorizontalPager` nur im Sheet (`MapWithSheetLayout`), eine Karte für alle Seiten (wechselt nach dem Einrasten).
  Unten wandernde Punkte (`PageDots`, max. 7). Zurück scrollt die Liste zur gezeigten Verbindung (`setShownJourney`).
  Kein Nachladen beim Wischen über das Listenende (vom Nutzer auf später verschoben).
- **Meine Fahrten** (Glocke in den Verbindungsdetails, Abschnitt auf dem Startscreen): mehrere Fahrten, in Room
  (`tracked_journeys`, Verbindung als JSON; `Journey` ist dafür `@Serializable`). Vergangene verschwinden (nach Ankunft).
  Logik ohne Android in `core:data/tracking`: `TripReminderEngine` (Durchlauf: aufräumen, Live-Daten per `trip(tripId)`,
  fällige Hinweise, nächster Weckzeitpunkt), Texte in `Reminders.kt`, Live-Abgleich in `LiveJourney.kt`.
  Erinnerung `reminderLeadMinutes` (Einstellungen, Regler 0–30 min, Standard 5) vor dem ersten Schritt, auch einem Fußweg;
  Hinweis „Nächster Halt: … – umsteigen/aussteigen“ bei Live-Abfahrt am Halt davor; Warnungen bei Ausfall oder
  verpasstem Umstieg. `app/reminders`: `TripReminderScheduler` (Benachrichtigung, genauer Wecker
  `setExactAndAllowWhileIdle`, `USE_EXACT_ALARM`), `TripReminderReceiver` (Wecker, Neustart, Update).
  Tippen auf die Benachrichtigung öffnet die Fahrt (`MainActivity.EXTRA_JOURNEY_ID`). Zuverlässigkeit der Wecker
  im Energiesparmodus kann nur der Nutzer auf dem Gerät prüfen.
- **Suche anpassen** (Ergebnisliste): frische `JourneyRoute`, Formular per `setJourneyPrefill` mit der Suche gefüllt.
- **Karte zentrieren:** Knopf oben rechts in jeder `RouteMap` (Linienkarte: „Linien“-Knopf daher oben links);
  nutzt `currentObscuredBottom` (aktuelle Listenhöhe). Tippen auf die verkleinerte Karte: Liste in die Ausgangsstellung
  und neu zentrieren (`recenterKey`). Bei der Zielauswahl sind auch Namen antippbar.
- **Eigener Standort** auf jeder `RouteMap` (MapLibre `LocationComponent`, Kompassmodus, Karte folgt nicht), sobald
  die Standortfreigabe da ist (bei jedem Fortsetzen neu geprüft).
- **Stationsnamen auf Karten** gekürzt (`mapStopName`: ohne „Köln“, ohne Stadtteil außer bei „Bf“, „West“, „Markt“ …).
- **Zeiten einer Verbindung** (Karte, Startscreen): `Journey.departure/arrival` inklusive Fußwege, Planzeit über
  `scheduledDeparture/scheduledArrival` – nicht die Zeit der ersten Fahrt.
- **Linienkarte** (Tab „Linien“, Umschalter Karte/Liste/Meldungen, Standard Karte; `LinesView`): Verläufe aus Regionsdatei bzw. `line_shapes` (`LineDirection.geometry`),
  ohne Verlauf geradlinig durch die Halte. Endhalte dort klein (`MapMarker.compact`), aber immer sichtbar. Auswahl je Region
  in `AppSettings.mapLines` (`null` = alle U-, Stadt- und Straßenbahnen, sonst S-Bahnen bzw. Regionalzüge). Gruppen über 150 Linien in der
  Auswahl erst auf Wunsch einzeln. Karten ohne Standort öffnen auf der Mitte der Region (`RouteMap(defaultCenter = …)`).
  `RouteMap(fitKey = regionId, avoidLines = false)`: je Region einmal einpassen, nach Regionswechsel neu (alte Linien zählen dann nicht mehr), keine Ausweich-Hindernisse (Leistung).
- **Gewichtung der Suche** (`SearchWeighting.kt` in `core:data`): Transitous-`place` ist der Standort (`SearchOrigin`,
  10 min zwischengespeichert, höchstens 1,5 s Warten, sonst alter Standort, Regionsmitte, Köln). Danach zieht
  `rankByHistory` bekannte Orte nach oben: gewählte Orte (Room `searched_places`, `remember` in Stop-/PlaceRepository,
  Häufigkeit verblasst über Monate), Favoriten, gespeicherte und letzte Suchen. Standort und Home werden nicht gemerkt.
- **Abfahrtstafel zu einer Zeit:** `DepartureBoardRoute(stop, time, highlightTripId)`; aus dem Fahrtverlauf per
  Antippen eines Halts (Zeit der Fahrt dort, 2 min früher angefragt, Fahrt hervorgehoben, „Jetzt“ wechselt zurück).
- **Feature-Module** hängen nicht voneinander ab. Gemeinsames gehört nach `core:*`; Navigation zwischen
  Features verdrahtet `app` (`CologneNavigatorAppUi`). Linienboxen öffnen die Linie über `LocalLineNavigator`.

## Datenquellen und Entscheidungen

- **Transitous** (`api.transitous.org`, MOTIS 2): Routing, Abfahrten, Orte, Fahrten. Nicht-kommerziell,
  ohne Garantie – für den Eigengebrauch vom Nutzer akzeptiert, nicht erneut thematisieren.
  Zeiten kommen in UTC, Anzeige immer in `Europe/Berlin`. User-Agent nach Transitous-Regeln mit Name, Version
  (`cn.versionName` in `gradle.properties`, gilt auch für die APK) und Kontakt (Repo-URL github.com/timothysinger/dbakel, timsinger@gmx.net).
  Weitere Bedingungen (transitous.org/api): Quellcode offen (GPL-3.0, `LICENSE`), sichtbarer Link auf
  transitous.org/sources/ (Einstellungen → Datenquellen), keine kommerzielle Nutzung, wenig Last.
- **Linien nach Regionen** (deutschlandweit): je Region eine Datei `app/src/main/assets/regions/<id>.json` plus
  `index.json`, erzeugt mit `tools/gtfs-import/import_regions.py` aus gtfs.de (kompakt: Halte einmal, Richtungen als
  Indizes). Regionen = Verkehrsverbünde als Kreislisten in `tools/gtfs-import/regions.json` (vom Nutzer geprüft);
  Kreise ohne Verbund werden je eine Region. Kreis je Halt über das ZHV (DHID enthält den Kreisschlüssel; npm-Paket
  `zhv-json`), weil gtfs.de nur gekürzte IDs hat und seine „agency“ oft nur Datenlieferant ist (MVV enthält z. B.
  Landshut). Linie gehört zu einer Region ab 2 Halten dort, Züge ab 1 Halt; Fernverkehr fehlt. Bericht:
  `tools/gtfs-import/regions.py` → `docs/regionen-entwurf.md`. Gleichnamige Linien einer Region werden räumlich
  getrennt (`place`, ID dann `BUS:1@Essen`; Linienboxen öffnen solche nicht). Fähren werden ignoriert. Farben/Verläufe der bisherigen Dateien
  übernimmt das Skript beim Neuerzeugen (so bleiben die einmalig geholten Kölner Verläufe erhalten).
  Gewählte Region: `AppSettings.region` (Standard `vrs`), Auswahl `RegionPickerRoute` (Einstellungen und Linien-Tab).
  Die Transitous-Haltestelle zu einem Halt wird bei Bedarf über die Lage ermittelt (`LineRepository.resolveStop`).
- **U-Bahn, Stadtbahn, Straßenbahn** (`urbanRailMode` in `core:model`): nur nach Name und Lage, weil die Art in den Daten nicht stimmt
  (U2/U3 Nürnberg als `TRAM`, Bochumer Straßenbahn als `SUBWAY`). „U“ + Nummer = `SUBWAY`; Köln/Bonn, Hannover, Bielefeld = `LIGHT_RAIL`
  (außer Bonn 61, 62, 65); sonst `TRAM`. `Line.key` und IDs heißen für alle drei `TRAM:…` (stecken in gespeicherten Daten).
  In den Suchoptionen steht `TRAM` für alle drei („U-Bahn & Tram“).
- **Streckenverläufe** (vom Nutzer so gewünscht): Standard gerade von Halt zu Halt, keine Massenabfrage. Gespeichert
  in Room (`line_shapes`, Schlüssel Verkehrsmittel+Name+erster+letzter Halt, regionsübergreifend) aus Liniendetail
  (`liveTrip`), Fahrtverlauf (`trip`) und Verbindungsdetails (`rememberLegs`, nur Linien der Region ohne frischen Verlauf).
  Schalter „Genaue Verläufe“ je Region (`AppSettings.preciseShapeRegions`, Einstellungen und Linienauswahl der Karte):
  Linienkarte lädt für eingeblendete Linien nur fehlende oder ältere als 7 Tage (`refreshShapes`, 300 ms Pause).
- **Meldungen je Verbund** (geprüft 12/2026): keine einheitliche Quelle. Transitous (`alerts` in `stoptimes`) und der Feed von
  gtfs.de (22 MB) enthalten Meldungen nur lückenhaft (v. a. Stuttgart/BW, vieles nur Ausstattungshinweise; KVB fehlt).
  Tab „Linien“ → „Meldungen“ zeigt `AlertsScreen` (von `app` eingesetzt), außerhalb des VRS einen Hinweis mit Knopf für die KVB.
  Der Hinweis auf dem Startscreen führt dorthin (`openLineAlerts`).
- **Meldungen:** KVB von der Webseite „Betriebslage“ (windows-1252, Jsoup). DB nur als Link auf zuginfo.nrw:
  verkehrslage.db.info und zuginfo.nrw laden ihre Daten über interne, geschützte Schnittstellen – nicht anzapfen.
- Fernverkehr ist in der Verbindungssuche standardmäßig aus (Deutschlandticket/VRS).

## Vom Nutzer gewünschte Gestaltung (nicht zurückdrehen)

- **Design** (`core:ui/theme`, 12/2026 auf Wunsch neu): Primärfarbe = Violett des Icons (#5B3FA8, `BrandColors.Violet`), Gelb des
  Schneckenhauses nur als Akzent („Verbindung suchen“ im Startscreen). Im dunklen Design ist `primary` (Schrift, Symbole) aufgehellt,
  gefüllte Flächen behalten das Icon-Violett. Schrift „Plus Jakarta Sans“ (variabel, OFL, gleich breite Ziffern). Hintergrund getönt, Karten und
  Sheets in `colorScheme.card`. Bausteine statt eigener Lösungen: `AppCard`, `groupedItem` + `groupedListColors` (Listen als Gruppe statt
  Trennlinien), `SearchField`, `PrimaryButton`, `IconBadge`, `Pill`, `ScreenTitle`, `SectionHeader`, `SheetShape`.
  Seitentitel dürfen nicht wie ein Tab heißen (UI-Tests suchen Tabs über ihren Text): „Wohin geht’s?“, „Wann fährt’s?“, Regionsname.
- Untere Leiste: Start, Route, Abfahrten, Linien (einzeilig). „Infos“ wurde auf Wunsch entfernt, Meldungen stehen unter „Linien“.
- Karten in Verbindung, Linie und Fahrtverlauf: Liste als Sheet mit drei Stellungen (120 dp Karte /
  260 dp Karte / 120 dp Liste), Tippen auf die Karte setzt nur zurück, wenn die Karte kleiner als in der
  Ausgangsstellung ist; Griff 40 × 5 dp. Nur der Griff verschiebt die Liste, Wischen in der Liste scrollt nur
  (Liste so hoch wie ihr sichtbarer Teil). Kein Tooltip beim Antippen einer Station (vom Nutzer entfernt).
- Karten-Beschriftung (`RouteMap`): Namen der Ein-/Ausstiege bzw. Linienenden immer als Text mit weißem Halo
  (kein Hintergrund); Zwischenhalte erst ab Zoom 10,5, ihre Namen ab Zoom 12. Ziel mit eigenem Namen (Vorrang, neben/unter dem Pin). Gleiche Namen am Umstieg nur einmal. Unsichtbare Hindernis-Ebenen auf
  Linien und Punkten liegen ganz oben, damit Namen nie Linien verdecken. Erstes Einpassen lässt Rand für die Namen.
  Verbindungen: Startpunkt als blauer Punkt, Ziel als roter Pin (`MapMarker.Kind`). Schrift „Noto Sans“ (OpenFreeMap).
- Linien tragen kleine Boxen mit der Liniennummer (Linienfarbe, weißer Rand, Schrift in der Textfarbe der Linie; `MapSegment.label`,
  fertig gezeichnetes Bild je Linie per `badgeBitmap` – keine per `iconTextFit` gedehnte SDF-Box, die wurde riesig;
  Ebene `cn-line-badges` unter den Hindernis-Ebenen der Halte, damit sie nie auf einem Halt oder Namen liegen).
  Auf der Linienkarte sind die Linien gedämpft (`MapSegment.muted`: schmaler, leicht transparent).
- App-Icon: Schnecke auf dem Gleis (Gleis von der Seite, Schiene auf Schwellen), Haus gelb mit Spirale, Hintergrund
  Violett #5B3FA8. Vektor in `drawable/ic_launcher_foreground.xml` (adaptives Icon). Das frühere KI-Icon lehnte sich an
  eine fremde App an und wurde samt Historie entfernt – nicht wieder einchecken.
- Linienboxen mit U-Symbol (U-Bahn und Stadtbahn, ohne doppeltes „U“; Straßenbahnen ohne Symbol) bzw. S-Symbol (S-Bahn, ohne doppeltes „S“) in der Box.
- Startscreen: gespeicherte Suchen nur mit Namen (ohne Start/Ziel) und nächster Verbindung. „Abfahrten (Favoriten)“ und
  „Abfahrten (In der Nähe)“ ohne Abfahrtsabfragen: nur Name und Linien (S-Bahn, Stadtbahn, Regionalzug, Bus) in genau einer Zeile,
  der Rest als „+N“ (`LineBadgeRow`, nicht antippbar). Linien offline über `StopMapRepository.linesAt`; „In der Nähe“ fragt
  Transitous nur nach 50 m Bewegung oder beim Aktualisieren von Hand neu.
- Hinweis ohne Echtzeit: gelb, Text „Keine Live-Daten“.
- Seiten reichen bis unter die Statusleiste (violetter Kopf im Startscreen): Der äußere `Scaffold` gibt oben keinen Abstand, das tun `TopAppBar`
  bzw. `statusBarsPadding` der Seite – genau einmal, damit alle Seiten auf derselben Höhe beginnen. Symbolfarbe der Statusleiste: `SystemBarIcons`.
- Nicht gewünscht: Aufzugsdaten, KVB-Rad, Standard-Optionen der Suche in den Einstellungen (Optionen nur in der Suche).

## Arbeitsweise

- Nach jeder Änderung: lokal bauen und testen, committen, pushen, CI prüfen, dem Nutzer die Debug-APK
  aus `app/build/outputs/apk/debug/` schicken.
- Ehrlich sagen, was nur der Nutzer auf dem Gerät prüfen kann.
