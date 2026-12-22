package de.cologne.navigator.core.ui.component

import org.junit.Assert.assertEquals
import org.junit.Test

class LineBadgeRowTest {
    private fun fit(widths: List<Int>, available: Int, total: Int = widths.size) = badgesThatFit(widths, total, gap = 5, available = available) { 20 }

    @Test
    fun `alle Boxen, wenn sie genau passen, dann ohne Hinweis`() {
        assertEquals(3, fit(listOf(40, 40, 40), 130))
        assertEquals(0, fit(emptyList(), 130))
    }

    @Test
    fun `sonst bleibt Platz fuer den Hinweis auf die uebrigen`() {
        // 40+5+40 = 85, mit Hinweis 110
        assertEquals(2, fit(listOf(40, 40, 40), 129))
        assertEquals(1, fit(listOf(40, 40, 40), 109))
        // Nur die ersten wurden gemessen, insgesamt sind es mehr
        assertEquals(2, fit(listOf(40, 40, 40), 130, total = 30))
        assertEquals(0, fit(listOf(40, 40), 30))
    }
}
