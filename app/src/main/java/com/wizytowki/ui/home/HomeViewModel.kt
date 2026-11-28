package com.wizytowki.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wizytowki.data.ContactQueries
import com.wizytowki.data.ContactSummary
import com.wizytowki.data.db.dao.PersonDao
import com.wizytowki.scan.DraftStore
import com.wizytowki.scan.ScanSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlinx.coroutines.flow.map
import com.wizytowki.data.ActiveEventStore
import com.wizytowki.data.EventQueries
import com.wizytowki.data.EventSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import com.wizytowki.data.EventModeGuard

@HiltViewModel
class HomeViewModel @Inject constructor(
    personDao: PersonDao,
    queries: ContactQueries,
    private val draftStore: DraftStore,
    events: EventQueries,
    private val activeEvent: ActiveEventStore,
    private val eventMode: EventModeGuard,
) : ViewModel() {
    /** Name of an event whose mode ended by itself (WF-37), for "Zakończono tryb: …". */
    val endedEvent: StateFlow<String?> = eventMode.ended

    fun dismissEndedEvent() = eventMode.dismiss()

    /** Event of the mode "Jestem na wydarzeniu" with its number of scans (WF-37); null when off. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val activeEventSummary: StateFlow<EventSummary?> = activeEvent.activeEventId
        .flatMapLatest { id -> if (id == null) flowOf(null) else events.event(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Ends the mode; later scans have no event unless one is chosen in the preview. */
    fun stopEvent() = activeEvent.stop()

    /** Recently added contacts, newest first by the date of adding (REQUIREMENTS 8a, screen 1). */
    val recent: StateFlow<List<ContactSummary>> = queries.newestContacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Number of saved contacts; collecting it opens (and on first run creates) the encrypted database. */
    val contactCount: StateFlow<Int> = personDao.countPersons()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Number of saved companies, shown next to the contacts (docs/UI_REDESIGN.md, section 2). */
    val companyCount: StateFlow<Int> = queries.companies().map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Interrupted scan that can be resumed (UI-09). */
    val draft: StateFlow<ScanSession?> = draftStore.draft

    init {
        viewModelScope.launch { draftStore.load() }
        // At start: a finished or deleted event ends the mode (WF-37).
        viewModelScope.launch { eventMode.check() }
    }

    fun discardDraft() {
        viewModelScope.launch { draftStore.clear() }
    }
}
