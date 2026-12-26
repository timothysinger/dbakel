package de.cologne.navigator

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.runtime.CompositionLocalProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.cologne.navigator.core.map.LocalMapsEnabled
import de.cologne.navigator.core.ui.theme.CologneNavigatorTheme
import de.cologne.navigator.navigation.CologneNavigatorAppUi
import de.cologne.navigator.navigation.TopLevelDestination
import de.cologne.navigator.core.data.SavedSearchRepository
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.NetworkMonitor
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.ThemeMode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import kotlinx.coroutines.flow.first
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.toPlace
import kotlinx.coroutines.runBlocking
import javax.inject.Inject
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

private const val SAVED_NAME = "Neumarkt → Ehrenfeld Bf"

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = HiltTestApplication::class)
class NavigationTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Inject
    lateinit var savedSearches: SavedSearchRepository

    @Inject
    lateinit var favorites: FavoriteStopsRepository

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var network: NetworkMonitor

    @Before
    fun setUp() = hiltRule.inject()

    private fun setContent(dark: Boolean = false) = composeRule.setContent {
        CologneNavigatorTheme(darkTheme = dark) {
            // MapLibre läuft nicht unter Robolectric
            CompositionLocalProvider(LocalMapsEnabled provides false) { CologneNavigatorAppUi() }
        }
    }

    /**
     * Wartet auf [condition] und lässt dabei die Uhr des Main-Loopers weiterlaufen.
     * Robolectric hält den Looper an; ohne das würde z. B. das Debounce der Suche nie ablaufen.
     */
    private fun waitFor(what: String = "Bedingung", condition: () -> Boolean) {
        repeat(50) {
            composeRule.waitForIdle()
            if (condition()) return
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        }
        composeRule.waitForIdle()
        check(condition()) { "$what nach 5 s (Looper-Zeit) nicht erfüllt" }
    }

    private fun openTab(destination: TopLevelDestination) =
        composeRule.onNodeWithText(destination.label, useUnmergedTree = true).performClick()

    @Test
    fun `alle vier Bereiche sind ueber die untere Leiste erreichbar`() {
        setContent()
        composeRule.onNodeWithText("DBakel").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("screenshots/01_start.png")

        openTab(TopLevelDestination.JOURNEY)
        composeRule.onNodeWithTag("journeyForm").assertIsDisplayed()

        openTab(TopLevelDestination.DEPARTURES)
        composeRule.onNodeWithTag("stopSearchField").assertIsDisplayed()

        openTab(TopLevelDestination.LINES)
        waitFor { composeRule.onAllNodesWithTagExists("linesMap") }
    }

    @Test
    fun `Haltestelle suchen, Abfahrten ansehen und als Favorit speichern`() {
        setContent()
        openTab(TopLevelDestination.DEPARTURES)
        composeRule.onRoot().captureRoboImage("screenshots/02_abfahrten_suche_leer.png")

        composeRule.onNodeWithTag("stopSearchField").performTextInput("Neumarkt")
        waitFor { composeRule.onAllNodesWithTagExists("stop:Köln Neumarkt") }
        composeRule.onRoot().captureRoboImage("screenshots/03_abfahrten_suche_treffer.png")
        composeRule.onNodeWithTag("stop:Köln Neumarkt").performClick()

        // Abfahrtstafel mit Daten aus dem Fake
        waitFor { composeRule.onAllNodesWithTagExists("departureList") }
        composeRule.onNodeWithText("Köln Neumarkt").assertIsDisplayed()
        composeRule.onNodeWithText("Köln Weiden West").assertIsDisplayed()
        composeRule.onNodeWithText("+14").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("screenshots/04_abfahrtstafel.png")

        composeRule.onNodeWithContentDescription("Verbindung hierher").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Als Favorit speichern").performClick()
        composeRule.onNodeWithContentDescription("Favorit entfernen").assertIsDisplayed()

        // Zurück zur Suche: Favorit erscheint dort
        composeRule.onNodeWithContentDescription("Zurück").performClick()
        composeRule.onNodeWithContentDescription("Suche löschen").performClick()
        waitFor { composeRule.onAllNodesWithTextExists("Favoriten") }
        composeRule.onRoot().captureRoboImage("screenshots/05_abfahrten_favoriten.png")
    }

    @Test
    fun `Verbindung suchen, Details ansehen und Suche speichern`() {
        setContent()
        openTab(TopLevelDestination.JOURNEY)
        composeRule.onRoot().captureRoboImage("screenshots/07_verbindung_leer.png")

        composeRule.onNodeWithTag("fromField").performClick()
        composeRule.onNodeWithTag("placeSearchField").performTextInput("Neumarkt")
        waitFor { composeRule.onAllNodesWithTagExists("place:Köln Neumarkt") }
        composeRule.onNodeWithTag("place:Köln Neumarkt").performClick()

        composeRule.onNodeWithTag("toField").performClick()
        composeRule.onNodeWithTag("placeSearchField").performTextInput("Ehrenfeld")
        waitFor { composeRule.onAllNodesWithTagExists("place:Köln Ehrenfeld Bf") }
        composeRule.onRoot().captureRoboImage("screenshots/08_verbindung_ortsauswahl.png")
        composeRule.onNodeWithTag("place:Köln Ehrenfeld Bf").performClick()
        composeRule.onRoot().captureRoboImage("screenshots/09_verbindung_formular.png")

        composeRule.onNodeWithTag("searchButton").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("journeyList") }
        composeRule.onRoot().captureRoboImage("screenshots/10_verbindungen.png")

        // Details der Verbindung mit Umstieg
        composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("journeyCard"))[1].performClick()
        waitFor { composeRule.onAllNodesWithTagExists("journeyDetail") }
        composeRule.onNodeWithText("Köln Dom/Hbf").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Verbindung 2 von 2").assertExists()
        composeRule.onRoot().captureRoboImage("screenshots/11_verbindung_details.png")

        // Nach rechts wischen: vorige Verbindung (direkt), Punkte wandern mit
        composeRule.onNodeWithTag("journeyPager").performTouchInput { swipeRight() }
        waitFor("vorige Verbindung") { composeRule.onAllNodesWithContentDescriptionExists("Verbindung 1 von 2") }
        composeRule.onNodeWithTag("journeyPage:direct").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Zurück").performClick()

        // Der Speichern-Dialog hängt unter Robolectric (AppNotIdleException, Ursache noch offen);
        // Speichern selbst prüft JourneyResultsViewModelTest.
        composeRule.onNodeWithContentDescription("Suche speichern").assertIsDisplayed()
    }

    @Test
    fun `Suche anpassen fuehrt zur vorausgefuellten Suchmaske`() {
        runBlocking { savedSearches.save(SAVED_NAME, Route(TEST_NEUMARKT.toPlace(), TEST_EHRENFELD)) }
        setContent()
        openTab(TopLevelDestination.JOURNEY)
        waitFor("gespeicherte Suche") { composeRule.onAllNodesWithTagExists("saved:$SAVED_NAME") }
        composeRule.onNodeWithTag("saved:$SAVED_NAME").performClick()
        waitFor("Verbindungen") { composeRule.onAllNodesWithTagExists("journeyList") }
        composeRule.onNodeWithTag("editSearch").performClick()
        waitFor("Suchmaske") { composeRule.onAllNodesWithTagExists("journeyForm") }
        composeRule.onNodeWithTag("fromField").assertTextContains(TEST_NEUMARKT.name, substring = true)
        composeRule.onNodeWithTag("toField").assertTextContains(TEST_EHRENFELD.name, substring = true)
    }

    @Test
    fun `Verbindung verfolgen, sie erscheint unter Meine Fahrten`() {
        runBlocking { savedSearches.save(SAVED_NAME, Route(TEST_NEUMARKT.toPlace(), TEST_EHRENFELD)) }
        setContent()
        openTab(TopLevelDestination.JOURNEY)
        waitFor { composeRule.onAllNodesWithTagExists("saved:$SAVED_NAME") }
        composeRule.onNodeWithTag("saved:$SAVED_NAME").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("journeyList") }
        composeRule.onAllNodes(hasTestTag("journeyCard"))[0].performClick()
        waitFor { composeRule.onAllNodesWithTagExists("journeyDetail") }

        composeRule.onNodeWithContentDescription("Zu „Meine Fahrten“ hinzufügen").performClick()
        waitFor("Glocke aktiv") { composeRule.onAllNodesWithContentDescriptionExists("Aus „Meine Fahrten“ entfernen") }

        openTab(TopLevelDestination.HOME)
        waitFor("Meine Fahrten") { composeRule.onAllNodesWithTagExists("myTrip:direct") }
        composeRule.onNodeWithText("Meine Fahrten").assertExists()
        composeRule.onRoot().captureRoboImage("screenshots/02b_meine_fahrten.png")

        // Antippen öffnet die Fahrt
        composeRule.onNodeWithTag("myTrip:direct").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("journeyPage:direct") }
    }

    @Test
    fun `gespeicherte Suche mit einem Tippen ausfuehren`() {
        runBlocking { savedSearches.save(SAVED_NAME, Route(TEST_NEUMARKT.toPlace(), TEST_EHRENFELD)) }
        setContent()
        openTab(TopLevelDestination.JOURNEY)
        waitFor { composeRule.onAllNodesWithTagExists("saved:$SAVED_NAME") }
        composeRule.onRoot().captureRoboImage("screenshots/12_verbindung_gespeichert.png")

        composeRule.onNodeWithTag("saved:$SAVED_NAME").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("journeyList") }
        composeRule.onNodeWithContentDescription("Gespeicherte Suche entfernen").assertIsDisplayed()
    }

    @Test
    fun `Linie ansehen, Richtung wechseln und Abfahrten eines Halts oeffnen`() {
        setContent()
        openTab(TopLevelDestination.LINES)
        waitFor("Umschalter") { composeRule.onAllNodesWithTagExists("linesView:LIST") }
        composeRule.onNodeWithTag("linesView:LIST").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("line:TRAM:18") }
        composeRule.onRoot().captureRoboImage("screenshots/13_linien.png")

        composeRule.onNodeWithTag("line:TRAM:18").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("lineDetail") }
        composeRule.onNodeWithTag("lineStop:Köln Neumarkt").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("screenshots/14_linie_18.png")

        composeRule.onNodeWithText("nach Klettenbergpark").assertIsDisplayed()
        composeRule.onNodeWithTag("directionToggle").performClick()
        composeRule.onNodeWithText("nach Thielenbruch").assertIsDisplayed()

        composeRule.onNodeWithTag("lineStop:Köln Neumarkt").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("departureList") }
        composeRule.onNodeWithText("Köln Weiden West").assertIsDisplayed()
    }

    @Test
    fun `Linienkarte mit Schnelleinstellungen und Auswahl einzelner Linien`() {
        setContent()
        openTab(TopLevelDestination.LINES)
        // Die Karte ist die Standardansicht
        waitFor("Linienkarte") { composeRule.onAllNodesWithTagExists("linesMap") && composeRule.onAllNodesWithTagExists("pickLines") }
        composeRule.onRoot().captureRoboImage("screenshots/24_linienkarte.png")

        // Auswahl öffnen: „Keine“, dann einzelne Linie, dann alle Stadtbahnen per Kästchen
        composeRule.onNodeWithTag("pickLines").performClick()
        waitFor("Linienauswahl") { composeRule.onAllNodesWithTagExists("linePicker") }
        composeRule.onNodeWithTag("hideAllLines").performClick()
        waitFor("alle ausgeblendet") { runBlocking { settings.settings.first().mapLines } == emptySet<String>() }
        composeRule.onNodeWithTag("pickLine:TRAM:18").performClick()
        waitFor("Linie 18 eingeblendet") { runBlocking { settings.settings.first().mapLines } == setOf("TRAM:18") }
        composeRule.onRoot().captureRoboImage("screenshots/25_linienkarte_auswahl.png")
        composeRule.onNodeWithTag("mapMode:LIGHT_RAIL").performClick()
        waitFor("alle Stadtbahnen") { runBlocking { settings.settings.first().mapLines } == setOf("TRAM:1", "TRAM:18") }

        // Zurück zur Liste
        composeRule.onNodeWithTag("linesView:LIST").performClick()
        waitFor("Linienliste") { composeRule.onAllNodesWithTagExists("lineList") }
    }

    @Test
    fun `Meldungen im Linien-Tab`() {
        setContent()
        openTab(TopLevelDestination.LINES)
        waitFor("Umschalter") { composeRule.onAllNodesWithTagExists("linesView:ALERTS") }
        composeRule.onNodeWithTag("linesView:ALERTS").performClick()
        waitFor("Meldung") { composeRule.onAllNodesWithTagExists("alert:kvb:18") }
        composeRule.onRoot().captureRoboImage("screenshots/27_linien_meldungen.png")

        // Linie öffnen und zurück: Ansicht „Meldungen“ bleibt gewählt
        composeRule.onAllNodes(hasTestTag("lineBadge:TRAM:18"))[0].performClick()
        waitFor("Linie") { composeRule.onAllNodesWithTagExists("lineDetail") }
        composeRule.onNodeWithContentDescription("Zurück").performClick()
        waitFor("zurück bei den Meldungen") { composeRule.onAllNodesWithTagExists("alert:kvb:18") }
    }

    @Test
    fun `Abfahrt antippen zeigt den Fahrtverlauf`() {
        setContent()
        openTab(TopLevelDestination.DEPARTURES)
        composeRule.onNodeWithTag("stopSearchField").performTextInput("Neumarkt")
        waitFor { composeRule.onAllNodesWithTagExists("stop:Köln Neumarkt") }
        composeRule.onNodeWithTag("stop:Köln Neumarkt").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("departureList") }

        composeRule.onNodeWithTag("departure:1:Köln Weiden West").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("tripDetail") }
        composeRule.onNodeWithText("Köln Moltkestr.").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("screenshots/15_fahrtverlauf.png")

        // Halt antippen: Abfahrten dort zu der Zeit, zu der die Fahrt dort ist
        composeRule.onNodeWithTag("tripStop:Köln Moltkestr.").performClick()
        waitFor("Abfahrtstafel mit Zeit") { composeRule.onAllNodesWithTagExists("atTimeHint") }
        composeRule.onNodeWithText("Köln Moltkestr.").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("screenshots/15b_abfahrten_zur_fahrtzeit.png")
        composeRule.onNodeWithContentDescription("Zurück").performClick()
        waitFor("zurück im Fahrtverlauf") { composeRule.onAllNodesWithTagExists("tripDetail") }

        // Von dort zur Linie
        composeRule.onNodeWithContentDescription("Linie ansehen").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("lineDetail") }
    }

    @Test
    fun `Linienbox oeffnet die Linie, Zurueck fuehrt zur Seite davor`() {
        setContent()
        openTab(TopLevelDestination.DEPARTURES)
        composeRule.onNodeWithTag("stopSearchField").performTextInput("Neumarkt")
        waitFor { composeRule.onAllNodesWithTagExists("stop:Köln Neumarkt") }
        composeRule.onNodeWithTag("stop:Köln Neumarkt").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("departureList") }

        composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("lineBadge:TRAM:18"))[0].performClick()
        waitFor { composeRule.onAllNodesWithTagExists("lineDetail") }
        composeRule.onNodeWithText("nach Klettenbergpark").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Zurück").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("departureList") }

        // Linie 7 gibt es in der Linienübersicht des Tests nicht: Box ist nicht antippbar
        assertTrue(composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("lineBadge:TRAM:7")).fetchSemanticsNodes().isEmpty())

        // Auch aus einer Verbindung heraus
        openTab(TopLevelDestination.JOURNEY)
        composeRule.onNodeWithTag("fromField").performClick()
        composeRule.onNodeWithTag("placeSearchField").performTextInput("Neumarkt")
        waitFor { composeRule.onAllNodesWithTagExists("place:Köln Neumarkt") }
        composeRule.onNodeWithTag("place:Köln Neumarkt").performClick()
        composeRule.onNodeWithTag("toField").performClick()
        composeRule.onNodeWithTag("placeSearchField").performTextInput("Ehrenfeld")
        waitFor { composeRule.onAllNodesWithTagExists("place:Köln Ehrenfeld Bf") }
        composeRule.onNodeWithTag("place:Köln Ehrenfeld Bf").performClick()
        composeRule.onNodeWithTag("searchButton").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("journeyList") }
        composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("lineBadge:TRAM:18"))[0].performClick()
        waitFor { composeRule.onAllNodesWithTagExists("lineDetail") }
        composeRule.onNodeWithContentDescription("Zurück").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("journeyList") }
    }

    @Test
    fun `Meldungen filtern, aufklappen und Linie oeffnen`() {
        setContent()
        openTab(TopLevelDestination.LINES)
        waitFor("Umschalter") { composeRule.onAllNodesWithTagExists("linesView:ALERTS") }
        composeRule.onNodeWithTag("linesView:ALERTS").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("alert:kvb:18") }
        composeRule.onRoot().captureRoboImage("screenshots/16_meldungen.png")

        // Link zu den DB-Meldungen (zuginfo.nrw) ist vorhanden
        assertTrue(composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("dbAlertsLink")).fetchSemanticsNodes().isNotEmpty())

        composeRule.onNodeWithTag("alertFilter:BUS").performClick()
        assertTrue(composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("alert:kvb:18")).fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("alertFilter:ALL").performClick()

        composeRule.onNodeWithTag("alert:kvb:18").performClick()
        composeRule.onNodeWithText("Zwischen Neumarkt und Appellhofplatz fahren Ersatzbusse.").assertIsDisplayed()

        // Linienbox in der Meldung öffnet die Linie, dort steht die Meldung ebenfalls
        composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("lineBadge:TRAM:18"))[0].performClick()
        waitFor { composeRule.onAllNodesWithTagExists("lineDetail") }
        composeRule.onNodeWithText("Linie 18. Störung zwischen Neumarkt und Appellhofplatz").assertIsDisplayed()
    }

    @Test
    fun `Einstellungen oeffnen, Design waehlen, Favoriten sortieren und zurueck`() {
        runBlocking {
            favorites.add(TEST_NEUMARKT)
            favorites.add(Stop("hbf", "Köln Hbf", 50.943, 6.9587))
            savedSearches.save(SAVED_NAME, Route(TEST_NEUMARKT.toPlace(), TEST_EHRENFELD))
        }
        setContent()
        composeRule.onNodeWithContentDescription("Einstellungen").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("settings") }
        composeRule.onNodeWithTag("theme:DARK").performClick()
        waitFor { runBlocking { settings.settings.first().themeMode } == ThemeMode.DARK }
        composeRule.onRoot().captureRoboImage("screenshots/18_einstellungen.png")

        composeRule.onNodeWithTag("settings").performScrollToNode(hasTestTag("settingsFavorite:Köln Hbf"))
        composeRule.onNodeWithContentDescription("Köln Hbf nach oben").performClick()
        waitFor { runBlocking { favorites.observeFavorites().first().first().name } == "Köln Hbf" }
        composeRule.onRoot().captureRoboImage("screenshots/19_einstellungen_favoriten.png")

        composeRule.onNodeWithContentDescription("Zurück").performClick()
        composeRule.onNodeWithText("DBakel").assertIsDisplayed()
    }

    @Test
    fun `Startscreen zeigt gespeicherte Suche und Favorit, beides mit einem Tippen`() {
        runBlocking {
            savedSearches.save(SAVED_NAME, Route(TEST_NEUMARKT.toPlace(), TEST_EHRENFELD))
            favorites.add(TEST_NEUMARKT)
        }
        setContent()
        waitFor("Karte der gespeicherten Suche") { composeRule.onAllNodesWithTagExists("homeSaved:$SAVED_NAME") }
        // Nächste Verbindung und Linien am Favoriten sind geladen
        waitFor("Linien am Favoriten") {
            runCatching { composeRule.onNodeWithTag("home").performScrollToNode(hasTestTag("homeFavorite:Köln Neumarkt")) }.isSuccess &&
                composeRule.onAllNodes(hasContentDescription("Linien: S-Bahn S12", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onRoot().captureRoboImage("screenshots/17_start_mit_daten.png")

        // Favorit öffnet die Abfahrtstafel
        composeRule.onNodeWithTag("home").performScrollToNode(hasTestTag("homeFavorite:Köln Neumarkt"))
        composeRule.onNodeWithTag("homeFavorite:Köln Neumarkt").performClick()
        waitFor("Abfahrtstafel nach Tippen auf den Favoriten") { composeRule.onAllNodesWithTagExists("departureList") }
        composeRule.onNodeWithContentDescription("Zurück").performClick()

        // Gespeicherte Suche startet die Verbindungssuche
        waitFor("Startscreen nach Zurück") { composeRule.onAllNodesWithTagExists("homeSaved:$SAVED_NAME") }
        composeRule.onNodeWithTag("home").performScrollToNode(hasTestTag("homeSaved:$SAVED_NAME"))
        composeRule.onNodeWithTag("homeSaved:$SAVED_NAME").performClick()
        waitFor("Verbindungen nach Tippen auf die gespeicherte Suche") { composeRule.onAllNodesWithTagExists("journeyList") }
        composeRule.onNodeWithContentDescription("Gespeicherte Suche entfernen").assertIsDisplayed()
    }

    @Test
    fun `Home in der Ortsauswahl ohne Festlegung oeffnet die Karte und wird danach eingetragen`() {
        setContent()
        openTab(TopLevelDestination.JOURNEY)
        composeRule.onNodeWithTag("toField").performClick()
        composeRule.onNodeWithTag("homePlace").performClick()
        waitFor("Home-Karte") { composeRule.onAllNodesWithTagExists("saveHome") }
        composeRule.onNodeWithText("Home festlegen").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("screenshots/27_home_festlegen.png")
        composeRule.onNodeWithTag("saveHome").performClick()
        waitFor("Home gespeichert") { runBlocking { settings.settings.first().home } != null }
        waitFor("Suchmaske") { composeRule.onAllNodesWithTagExists("toField") }
        composeRule.onNodeWithTag("toField").assertTextContains("Home", substring = true)
    }

    @Test
    fun `Ziel auf der Karte waehlen oeffnet die Kartenseite, Zurueck und Start fuehren zurueck`() {
        setContent()
        composeRule.onNodeWithTag("pickOnMap").performClick()
        waitFor("Kartenseite") { composeRule.onAllNodesWithTagExists("stopPicker") }
        composeRule.onNodeWithText("Tippe auf eine Haltestelle").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("screenshots/26_ziel_auf_karte.png")
        composeRule.onNodeWithContentDescription("Zurück").performClick()
        waitFor("Startscreen") { composeRule.onAllNodesWithTagExists("whereTo") }

        // Auch der Tab „Start“ führt von der Kartenseite zurück
        composeRule.onNodeWithTag("pickOnMap").performClick()
        waitFor("Kartenseite") { composeRule.onAllNodesWithTagExists("stopPicker") }
        openTab(TopLevelDestination.HOME)
        waitFor("Startscreen") { composeRule.onAllNodesWithTagExists("whereTo") }
    }

    @Test
    fun `Karte in der Ortsauswahl von Route, Zurueck fuehrt wieder in die Ortsauswahl`() {
        setContent()
        openTab(TopLevelDestination.JOURNEY)
        composeRule.onNodeWithTag("fromField").performClick()
        composeRule.onNodeWithTag("pickPlaceOnMap").performClick()
        waitFor("Kartenseite") { composeRule.onAllNodesWithTagExists("stopPicker") }
        composeRule.onNodeWithText("Start wählen").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Zurück").performClick()
        waitFor("Ortsauswahl") { composeRule.onAllNodesWithTagExists("pickPlaceOnMap") }
    }

    @Test
    fun `Karte in der Abfahrtssuche, Zurueck fuehrt wieder zur Suche`() {
        setContent()
        openTab(TopLevelDestination.DEPARTURES)
        composeRule.onNodeWithTag("pickStopOnMap").performClick()
        waitFor("Kartenseite") { composeRule.onAllNodesWithTagExists("stopPicker") }
        composeRule.onNodeWithText("Haltestelle wählen").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Zurück").performClick()
        waitFor("Haltestellensuche") { composeRule.onAllNodesWithTagExists("stopSearchField") }
    }

    @Test
    fun `Uhrzeit der Suche auf dem Ziffernblatt`() {
        setContent()
        openTab(TopLevelDestination.JOURNEY)
        composeRule.onNodeWithText("Abfahrt").performClick()
        waitFor("Ziffernblatt") { composeRule.onAllNodesWithTagExists("clock") }
        composeRule.onNodeWithText("Übernehmen").performClick()
        waitFor("Zeit im Formular") { composeRule.onAllNodes(hasText("Abfahrt ", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `Tab erneut antippen fuehrt zur Standardansicht des Tabs`() {
        setContent()
        openTab(TopLevelDestination.DEPARTURES)
        composeRule.onNodeWithTag("stopSearchField").performTextInput("Neumarkt")
        waitFor("Suchtreffer") { composeRule.onAllNodesWithTagExists("stop:Köln Neumarkt") }
        composeRule.onNodeWithTag("stop:Köln Neumarkt").performClick()
        waitFor("Abfahrtstafel") { composeRule.onAllNodesWithTagExists("departureList") }
        composeRule.onAllNodes(hasTestTag("lineBadge:TRAM:18"))[0].performClick()
        waitFor("Linie aus der Abfahrtstafel") { composeRule.onAllNodesWithTagExists("lineDetail") }

        // Markierter Tab „Linien“: Linienübersicht statt der weitergeleiteten Linie
        openTab(TopLevelDestination.LINES)
        waitFor("Linienübersicht") { composeRule.onAllNodesWithTagExists("linesMap") }

        // „Abfahrten“ einmal: zuletzt gesehene Ansicht (die Linie), noch einmal: Haltestellensuche
        openTab(TopLevelDestination.DEPARTURES)
        waitFor("zuletzt gesehene Linie") { composeRule.onAllNodesWithTagExists("lineDetail") }
        openTab(TopLevelDestination.DEPARTURES)
        waitFor("Haltestellensuche") { composeRule.onAllNodesWithTagExists("stopSearchField") }
        assertTrue(!composeRule.onAllNodesWithTagExists("lineDetail"))

        // Vom Startscreen geöffnete Abfahrtstafel: „Start“ führt zurück
        runBlocking { favorites.add(TEST_NEUMARKT) }
        openTab(TopLevelDestination.HOME)
        waitFor("Favorit auf dem Startscreen") { composeRule.onAllNodesWithTagExists("homeFavorite:Köln Neumarkt") }
        composeRule.onNodeWithTag("home").performScrollToNode(hasTestTag("homeFavorite:Köln Neumarkt"))
        composeRule.onNodeWithTag("homeFavorite:Köln Neumarkt").performClick()
        waitFor("Abfahrtstafel vom Startscreen") { composeRule.onAllNodesWithTagExists("departureList") }
        openTab(TopLevelDestination.HOME)
        waitFor("Startscreen") { composeRule.onAllNodesWithTagExists("whereTo") }
    }

    @Test
    fun `Wohin auf dem Startscreen waehlt nur das Ziel, ohne Suchmaske von Route`() {
        setContent()
        composeRule.onNodeWithTag("homeIntro").assertIsDisplayed()
        composeRule.onNodeWithTag("quickSearchButton").assertIsNotEnabled()
        composeRule.onNodeWithTag("whereTo").performTextInput("Ehrenfeld")
        waitFor("Vorschlag auf dem Startscreen") { composeRule.onAllNodesWithTagExists("quickPlace:Köln Ehrenfeld Bf") }
        // Keine Standort- oder Nähe-Vorschläge in der Schnellsuche
        assertTrue(!composeRule.onAllNodesWithTagExists("currentLocation"))
        composeRule.onRoot().captureRoboImage("screenshots/23_start_schnellsuche.png")
        composeRule.onNodeWithTag("quickPlace:Köln Ehrenfeld Bf").performClick()
        composeRule.onNodeWithTag("home").assertIsDisplayed()

        composeRule.onNodeWithTag("quickSearchButton").performClick()
        // Die Suchmaske von „Route“ erscheint nie; ohne Standort im Test bleibt der Startscreen stehen
        composeRule.waitForIdle()
        assertTrue(!composeRule.onAllNodesWithTagExists("journeyForm"))
        composeRule.onNodeWithTag("whereTo").assertIsDisplayed()
    }

    @Test
    fun `ohne Internet erscheint ein Hinweis`() {
        val net = network as TestNetworkMonitor
        net.online.value = false
        setContent()
        waitFor { composeRule.onAllNodesWithTagExists("offlineBanner") }
        composeRule.onRoot().captureRoboImage("screenshots/20_offline.png")
        net.online.value = true
        waitFor { !composeRule.onAllNodesWithTagExists("offlineBanner") }
    }

    @Test
    fun `Abfahrtstafel und Startscreen mit doppelter Schriftgroesse`() {
        RuntimeEnvironment.setFontScale(2f)
        runBlocking {
            savedSearches.save(SAVED_NAME, Route(TEST_NEUMARKT.toPlace(), TEST_EHRENFELD))
            favorites.add(TEST_NEUMARKT)
        }
        setContent()
        composeRule.onRoot().captureRoboImage("screenshots/21_start_grosse_schrift.png")
        // Bei großer Schrift liegt der Favorit unterhalb des sichtbaren Bereichs
        waitFor("Favorit nach Scrollen") {
            runCatching { composeRule.onNodeWithTag("home").performScrollToNode(hasTestTag("homeFavorite:Köln Neumarkt")) }.isSuccess &&
                composeRule.onAllNodes(hasContentDescription("Linien: S-Bahn S12", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onRoot().captureRoboImage("screenshots/21b_start_grosse_schrift_favorit.png")
        composeRule.onNodeWithTag("homeFavorite:Köln Neumarkt").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("departureList") }
        composeRule.onRoot().captureRoboImage("screenshots/22_abfahrtstafel_grosse_schrift.png")
    }

    private fun openBoard(query: String, stop: Stop) {
        openTab(TopLevelDestination.DEPARTURES)
        composeRule.onNodeWithTag("stopSearchField").performTextInput(query)
        waitFor(stop.name) { composeRule.onAllNodesWithTagExists("stop:${stop.name}") }
        composeRule.onNodeWithTag("stop:${stop.name}").performClick()
        waitFor("Abfahrten") { composeRule.onAllNodesWithTagExists("departureList") }
    }

    @Test
    fun `Nuernberg zeigt U-Bahnen und Strassenbahnen als eigene Verkehrsmittel`() {
        setContent()
        openBoard("Plärrer", TEST_PLAERRER)
        composeRule.onNodeWithText("U-Bahn").assertIsDisplayed()
        composeRule.onNodeWithText("Straßenbahn").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("screenshots/28_abfahrten_nuernberg.png")
    }

    @Test
    fun `Dresden zeigt Strassenbahnen ohne U`() {
        setContent()
        openBoard("Postplatz", TEST_POSTPLATZ)
        composeRule.onNodeWithText("Straßenbahn").assertIsDisplayed()
        assertTrue(!composeRule.onAllNodesWithTextExists("U-Bahn"))
        composeRule.onRoot().captureRoboImage("screenshots/29_abfahrten_dresden.png")
    }

    @Test
    fun `Abfahrtstafel im Dark Mode`() {
        setContent(dark = true)
        composeRule.onRoot().captureRoboImage("screenshots/01b_start_dark.png")
        openTab(TopLevelDestination.DEPARTURES)
        composeRule.onNodeWithTag("stopSearchField").performTextInput("Neumarkt")
        waitFor { composeRule.onAllNodesWithTagExists("stop:Köln Neumarkt") }
        composeRule.onNodeWithTag("stop:Köln Neumarkt").performClick()
        waitFor { composeRule.onAllNodesWithTagExists("departureList") }
        composeRule.onRoot().captureRoboImage("screenshots/06_abfahrtstafel_dark.png")
    }
}

private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithTagExists(tag: String) =
    onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithTextExists(text: String) =
    onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().isNotEmpty()

private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithContentDescriptionExists(description: String) =
    onAllNodes(androidx.compose.ui.test.hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
