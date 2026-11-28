package com.wizytowki.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ends the mode "Jestem na wydarzeniu" by itself (WF-37), checked when the app starts and before
 * a scan is saved: after the event's last day (the start day when it has no end date), or when the
 * event is no longer in the database. A finished event leaves a message for the home screen.
 */
@Singleton
class EventModeGuard @Inject constructor(
    private val events: EventQueries,
    private val active: ActiveEventStore,
) {
    private val _ended = MutableStateFlow<String?>(null)

    /** Name of the event whose mode just ended because it was over; null when there is nothing to say. */
    val ended: StateFlow<String?> = _ended.asStateFlow()

    /** Returns the id of the event whose mode was ended now, or null when the mode goes on or was off. */
    suspend fun check(today: LocalDate = LocalDate.now()): Long? {
        val id = active.activeEventId.value ?: return null
        val event = events.event(id).first()
        if (event == null) {
            active.stop()
            return id
        }
        if (!isOver(event.dateFrom, event.dateTo, today)) return null
        active.stop()
        _ended.value = event.name
        return id
    }

    fun dismiss() {
        _ended.value = null
    }

    companion object {
        /** Over after its last day; an event without dates never ends by itself. */
        fun isOver(dateFrom: LocalDate?, dateTo: LocalDate?, today: LocalDate): Boolean {
            val last = dateTo ?: dateFrom ?: return false
            return today.isAfter(last)
        }
    }
}
