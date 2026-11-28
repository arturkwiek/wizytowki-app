package com.wizytowki.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class RecentDateTest {
    private val today = LocalDate.of(2026, 11, 28)

    @Test
    fun `today, yesterday, then day and month`() {
        assertEquals(RecentDate.Kind.TODAY, RecentDate.kind(today, today))
        assertEquals(RecentDate.Kind.YESTERDAY, RecentDate.kind(today.minusDays(1), today))
        assertEquals(RecentDate.Kind.OTHER, RecentDate.kind(today.minusDays(2), today))
        assertEquals("12 lis", RecentDate.short(LocalDate.of(2026, 11, 12), today, Locale.forLanguageTag("pl-PL")))
        assertEquals("12 Nov", RecentDate.short(LocalDate.of(2026, 11, 12), today, Locale.ENGLISH))
    }

    @Test
    fun `an older year is shown`() {
        assertEquals("3 Feb 2025", RecentDate.short(LocalDate.of(2025, 2, 3), today, Locale.ENGLISH))
    }
}
