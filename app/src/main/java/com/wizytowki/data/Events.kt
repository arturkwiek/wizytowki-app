package com.wizytowki.data

import android.content.Context
import com.wizytowki.data.db.WizytowkiDatabase
import com.wizytowki.data.db.entities.EventEntity
import com.wizytowki.domain.EventNames
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** One event on the lists (WF-36, WF-37): its data and how many cards were scanned there. */
data class EventSummary(
    val id: Long,
    val name: String,
    val dateFrom: LocalDate? = null,
    val dateTo: LocalDate? = null,
    val place: String = "",
    val cards: Int = 0,
    /** People met there: persons with a card from this event (WF-38). */
    val people: Int = 0,
)

/** Events for the screens (WF-36, WF-37). */
interface EventQueries {
    /** Newest first. */
    fun events(): Flow<List<EventSummary>>

    fun event(id: Long): Flow<EventSummary?>

    /**
     * A new event; an existing one with the same name (case and spaces aside, WF-36) is returned
     * instead of a duplicate. Returns its id.
     */
    suspend fun create(name: String, dateFrom: LocalDate?, dateTo: LocalDate?, place: String = ""): Long
}

class RoomEventQueries @Inject constructor(private val db: WizytowkiDatabase) : EventQueries {
    override fun events(): Flow<List<EventSummary>> = combine(
        db.eventDao().getAllEvents(),
        db.businessCardDao().getAllCards(),
    ) { events, cards ->
        val counts = cards.groupingBy { it.eventId }.eachCount()
        val people = cards.filter { it.personId != 0L }.groupBy { it.eventId }.mapValues { (_, c) -> c.map { it.personId }.distinct().size }
        events.map { it.toSummary(counts[it.id] ?: 0, people[it.id] ?: 0) }
    }

    override fun event(id: Long): Flow<EventSummary?> = events().map { all -> all.firstOrNull { it.id == id } }

    override suspend fun create(name: String, dateFrom: LocalDate?, dateTo: LocalDate?, place: String): Long {
        val clean = EventNames.clean(name)
        require(clean.isNotEmpty()) { "Event without a name" }
        val key = EventNames.key(clean)
        db.eventDao().getAllEvents().first().firstOrNull { EventNames.key(it.name) == key }?.let { return it.id }
        return db.eventDao().insert(
            EventEntity(name = clean, dateFrom = dateFrom, dateTo = dateTo, place = place.trim(), createdAt = LocalDateTime.now()),
        )
    }

    private fun EventEntity.toSummary(cards: Int, people: Int) = EventSummary(id, name, dateFrom, dateTo, place, cards, people)
}

/**
 * Mode "Jestem na wydarzeniu" (WF-37): the event every new scan is assigned to, until the user
 * ends it. Kept on the phone between launches.
 */
interface ActiveEventStore {
    val activeEventId: StateFlow<Long?>

    fun start(eventId: Long)

    fun stop()
}

@Singleton
class PrefsActiveEventStore @Inject constructor(@ApplicationContext context: Context) : ActiveEventStore {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(prefs.getLong(KEY, NONE).takeIf { it != NONE })
    override val activeEventId: StateFlow<Long?> = state.asStateFlow()

    override fun start(eventId: Long) {
        prefs.edit().putLong(KEY, eventId).apply()
        state.value = eventId
    }

    override fun stop() {
        prefs.edit().remove(KEY).apply()
        state.value = null
    }

    companion object {
        /** Also written by a restored backup (#146) at start, before this store exists. */
        const val PREFS = "active_event"
        const val KEY = "event_id"
        private const val NONE = -1L
    }
}
