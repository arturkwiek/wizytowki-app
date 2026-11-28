package com.wizytowki.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** WF-37: the mode "Jestem na wydarzeniu" ends by itself. */
class EventModeGuardTest {
    private val today = LocalDate.of(2026, 11, 28)
    private val saved = mutableMapOf<Long, EventSummary>()
    private val events = object : EventQueries {
        override fun events(): Flow<List<EventSummary>> = flowOf(saved.values.toList())
        override fun event(id: Long): Flow<EventSummary?> = flowOf(saved[id])
        override suspend fun create(name: String, dateFrom: LocalDate?, dateTo: LocalDate?, place: String): Long = error("unused")
    }
    private val active = object : ActiveEventStore {
        override val activeEventId = MutableStateFlow<Long?>(null)
        override fun start(eventId: Long) { activeEventId.value = eventId }
        override fun stop() { activeEventId.value = null }
    }
    private val guard = EventModeGuard(events, active)

    @Test
    fun `after the last day the mode ends with a message`() = runBlocking {
        saved[1] = EventSummary(1, "Targi Infosystem", today.minusDays(2), today.minusDays(1))
        active.start(1)

        assertEquals(1L, guard.check(today))
        assertNull(active.activeEventId.value)
        assertEquals("Targi Infosystem", guard.ended.value)
        guard.dismiss()
        assertNull(guard.ended.value)
    }

    @Test
    fun `on the last day the mode goes on`() = runBlocking {
        saved[1] = EventSummary(1, "Targi", today.minusDays(1), today)
        active.start(1)

        assertNull(guard.check(today))
        assertEquals(1L, active.activeEventId.value)
        assertNull(guard.ended.value)
    }

    @Test
    fun `without an end date the event ends after its start day`() {
        assertFalse(EventModeGuard.isOver(today, null, today))
        assertTrue(EventModeGuard.isOver(today.minusDays(1), null, today))
        assertFalse(EventModeGuard.isOver(null, null, today))
    }

    @Test
    fun `an event no longer in the database ends the mode quietly`() = runBlocking {
        active.start(9)

        assertEquals(9L, guard.check(today))
        assertNull(active.activeEventId.value)
        assertNull(guard.ended.value)
    }

    @Test
    fun `nothing happens when the mode is off`() = runBlocking {
        assertNull(guard.check(today))
    }
}
