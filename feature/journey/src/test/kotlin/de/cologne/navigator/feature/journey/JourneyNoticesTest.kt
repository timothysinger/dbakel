package de.cologne.navigator.feature.journey

import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.feature.journey.results.JourneyNotice
import de.cologne.navigator.feature.journey.results.journeyNotices
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class JourneyNoticesTest {

    private fun Journey.mapTransit(block: (Leg.Transit) -> Leg.Transit) =
        copy(legs = legs.map { if (it is Leg.Transit) block(it) else it })

    @Test
    fun `ohne Live-Daten ein gelber Hinweis, kein Alarm`() {
        val planned = journey("a", 0).mapTransit { it.copy(isRealtime = false) }
        assertEquals(listOf(JourneyNotice("Keine Live-Daten – Zeiten laut Fahrplan", isWarning = false)), journeyNotices(planned))
    }

    @Test
    fun `mit Live-Daten kein Hinweis`() {
        assertEquals(emptyList<JourneyNotice>(), journeyNotices(journey("a", 0)))
    }

    @Test
    fun `Ausfall und knapper Umstieg sind Warnungen`() {
        val first = journey("a", 0).legs.single() as Leg.Transit
        val second = (journey("b", 11).legs.single() as Leg.Transit) // Abfahrt 1 min nach Ankunft
        val tight = Journey("t", listOf(first, second.copy(isCancelled = true)))
        val notices = journeyNotices(tight)
        assertEquals(listOf("Fahrt fällt aus", "Knapper Umstieg: 1 min"), notices.map { it.text })
        assertEquals(listOf(true, true), notices.map { it.isWarning })
        assertEquals(1.minutes, tight.shortestTransfer)
    }
}
