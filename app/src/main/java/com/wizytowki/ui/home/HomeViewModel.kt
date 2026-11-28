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

@HiltViewModel
class HomeViewModel @Inject constructor(
    personDao: PersonDao,
    queries: ContactQueries,
    private val draftStore: DraftStore,
) : ViewModel() {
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
    }

    fun discardDraft() {
        viewModelScope.launch { draftStore.clear() }
    }
}
