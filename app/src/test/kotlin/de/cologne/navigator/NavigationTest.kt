package de.cologne.navigator

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import de.cologne.navigator.core.ui.theme.CologneNavigatorTheme
import de.cologne.navigator.navigation.CologneNavigatorAppUi
import de.cologne.navigator.navigation.TopLevelDestination
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class NavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setContent(dark: Boolean = false) = composeRule.setContent {
        CologneNavigatorTheme(darkTheme = dark) { CologneNavigatorAppUi() }
    }

    @Test
    fun `alle fuenf Bereiche sind ueber die untere Leiste erreichbar`() {
        setContent()
        composeRule.onNodeWithText("Cologne Navigator").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("screenshots/01_start.png")

        val expectedTitles = mapOf(
            TopLevelDestination.JOURNEY to "Verbindung",
            TopLevelDestination.DEPARTURES to "Abfahrten",
            TopLevelDestination.LINES to "Linien",
            TopLevelDestination.ALERTS to "Meldungen",
        )
        expectedTitles.entries.forEachIndexed { index, (destination, title) ->
            composeRule.onNodeWithText(destination.label, useUnmergedTree = true).performClick()
            composeRule.onNodeWithTag("placeholder:$title").assertIsDisplayed()
            composeRule.onRoot().captureRoboImage("screenshots/0${index + 2}_${destination.name.lowercase()}.png")
        }
    }

    @Test
    fun `Einstellungen oeffnen und zurueck`() {
        setContent()
        composeRule.onNodeWithContentDescription("Einstellungen").performClick()
        composeRule.onNodeWithTag("placeholder:Einstellungen").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("screenshots/06_settings.png")
        composeRule.onNodeWithContentDescription("Zurück").performClick()
        composeRule.onNodeWithText("Cologne Navigator").assertIsDisplayed()
    }

    @Test
    fun `Startscreen im Dark Mode`() {
        setContent(dark = true)
        composeRule.onRoot().captureRoboImage("screenshots/07_start_dark.png")
    }
}
