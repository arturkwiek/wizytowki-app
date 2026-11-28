package com.wizytowki.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class EventNamesTest {
    @Test
    fun `WF-36 names differing only in case and spaces are one event`() {
        assertEquals(EventNames.key("Targi Infosystem"), EventNames.key("  targi   INFOSYSTEM "))
        assertEquals(EventNames.key("Łódź Meetup"), EventNames.key("łódź meetup"))
        assertEquals("Targi Infosystem", EventNames.clean("  Targi \t Infosystem "))
    }
}
