package de.cologne.navigator.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class StopNamesTest {
    @Test
    fun `Koeln und Stadtteil fallen weg, wenn der Rest fuer sich steht`() {
        assertEquals("Wiener Platz", mapStopName("Köln Mülheim Wiener Platz"))
        assertEquals("Neumarkt", mapStopName("Köln Neumarkt"))
        assertEquals("Venloer Str./Gürtel", mapStopName("Köln Ehrenfeld Venloer Str./Gürtel"))
        assertEquals("Görlinger-Zentrum", mapStopName("Köln Bocklemünd Görlinger-Zentrum"))
        assertEquals("Röttgensweg", mapStopName("Köln Rath/Heumar Röttgensweg"))
        assertEquals("Feldbergstr.", mapStopName("Köln Humboldt/Gremberg Feldbergstr."))
        assertEquals("Scheibenstr.", mapStopName("Köln Weidenpesch Scheibenstr."))
        assertEquals("Breslauer Platz/Hbf", mapStopName("Köln Breslauer Platz/Hbf"))
    }

    @Test
    fun `Stadtteil bleibt, wenn er zum Namen gehoert`() {
        assertEquals("Ehrenfeld Bf", mapStopName("Köln Ehrenfeld Bf"))
        assertEquals("Weiden West", mapStopName("Köln Weiden West"))
        assertEquals("Porz Markt", mapStopName("Köln Porz Markt"))
        assertEquals("Wahn Kirche", mapStopName("Köln Wahn Kirche"))
        assertEquals("Nippes S-Bahn", mapStopName("Köln Nippes S-Bahn"))
        assertEquals("Chorweiler", mapStopName("Köln Chorweiler"))
        assertEquals("Klettenbergpark", mapStopName("Köln Klettenberg Klettenbergpark"))
        assertEquals("Bf Lövenich", mapStopName("Köln Lövenich Bf Lövenich"))
        assertEquals("Seniorenzentrum Riehl", mapStopName("Köln Riehl Seniorenzentrum Riehl"))
    }

    @Test
    fun `Namen ausserhalb Koelns bleiben`() {
        assertEquals("Bonn Hbf", mapStopName("Bonn Hbf"))
        assertEquals("Bergisch Gladbach Bensberg", mapStopName("Bergisch Gladbach Bensberg"))
        assertEquals("Kölner Str.", mapStopName("Kölner Str."))
    }
}
