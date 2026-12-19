package de.cologne.navigator.feature.settings

import de.cologne.navigator.core.model.Region
import org.junit.Assert.assertEquals
import org.junit.Test

class RegionPickerTest {
    @Test
    fun `nach Bundesland, erst Verbuende, dann Kreise ohne Verbund`() {
        val groups = groupRegions(
            listOf(
                Region("kreis-09372", "Cham", "BY", withoutAssociation = true),
                Region("vrs", "Rhein-Sieg (VRS)", "NW"),
                Region("mvv", "München (MVV)", "BY"),
                Region("avv-augsburg", "Augsburg (AVV)", "BY"),
            ),
        )
        assertEquals(listOf("Bayern", "Nordrhein-Westfalen"), groups.map { it.first })
        assertEquals(listOf("avv-augsburg", "mvv", "kreis-09372"), groups[0].second.map { it.id })
    }
}
