package com.wizytowki.ui.mycard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wizytowki.data.ContactQueries
import com.wizytowki.data.MyCardStore
import com.wizytowki.data.db.entities.BusinessCardEntity
import com.wizytowki.data.export.ContactExport
import com.wizytowki.domain.ContactDraft
import com.wizytowki.domain.QrCode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface MyCardState {
    data object Loading : MyCardState

    /** No card marked, or the marked one was deleted. */
    data object NotSet : MyCardState

    /** The card's photos and its person's data as a vCard QR code. */
    class Ready(val card: BusinessCardEntity, val contact: ContactDraft) : MyCardState {
        val vCard: String = ContactExport.shareVCard(contact)
        val qr: QrCode = QrCode.encode(vCard)

        /** Front, then back when the card has one. */
        val photos: List<String> = listOf(card.frontPhotoPath, card.backPhotoPath).filter { it.isNotBlank() }
    }
}

/** "Moja wizytówka" (#151): the marked card, kept up to date with the database. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MyCardViewModel @Inject constructor(store: MyCardStore, private val queries: ContactQueries) : ViewModel() {
    val state: StateFlow<MyCardState> = store.cardId
        .flatMapLatest { id -> if (id == null) flowOf(null) else queries.card(id) }
        .flatMapLatest { card -> if (card == null || card.personId == 0L) flowOf(MyCardState.NotSet) else ready(card) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MyCardState.Loading)

    /** The person's current data: edits on the contact show up in the QR code. */
    private fun ready(card: BusinessCardEntity): Flow<MyCardState> = queries.contact(card.personId)
        .map { details -> details?.let { MyCardState.Ready(card, it.contact) } ?: MyCardState.NotSet }
}
