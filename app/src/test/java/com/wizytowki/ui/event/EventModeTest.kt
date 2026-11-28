package com.wizytowki.ui.event

import com.wizytowki.data.ActiveEventStore
import com.wizytowki.data.EventQueries
import com.wizytowki.data.EventSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class EventModeTest {
    private val created = mutableListOf<Triple<String, LocalDate?, LocalDate?>>()
    private val queries = object : EventQueries {
        override fun events(): Flow<List<EventSummary>> = flowOf(emptyList())
        override fun event(id: Long): Flow<EventSummary?> = flowOf(null)
        override suspend fun create(name: String, dateFrom: LocalDate?, dateTo: LocalDate?, place: String): Long {
            created += Triple(name, dateFrom, dateTo)
            return 42
        }
    }
    private val active = object : ActiveEventStore {
        override val activeEventId = MutableStateFlow<Long?>(null)
        override fun start(eventId: Long) { activeEventId.value = eventId }
        override fun stop() { activeEventId.value = null }
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `WF-37 a new event starts the mode, the end date is never before the start`() {
        var started = false
        val vm = ChooseEventViewModel(queries, active)
        val day = LocalDate.of(2026, 11, 28)
        vm.createAndStart("Targi Infosystem", day, day.minusDays(3), "Poznań") { started = true }

        assertTrue(started)
        assertEquals(42L, active.activeEventId.value)
        assertEquals(Triple("Targi Infosystem", day, day), created.single())
    }

    @Test
    fun `WF-37 an existing event starts the mode`() {
        ChooseEventViewModel(queries, active).start(7)
        assertEquals(7L, active.activeEventId.value)
    }

    @Test
    fun `event dates are short`() {
        val pl = Locale.forLanguageTag("pl-PL")
        val d = LocalDate.of(2026, 11, 13)
        assertEquals("13 lis 2026", EventDates.format(d, d, pl))
        assertEquals("13–14 lis 2026", EventDates.format(d, d.plusDays(1), pl))
        assertEquals("30 lis – 2 gru 2026", EventDates.format(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 2), pl))
        assertEquals("13 Nov 2026", EventDates.format(d, null, Locale.ENGLISH))
        assertEquals("", EventDates.format(null, null, pl))
    }
}
