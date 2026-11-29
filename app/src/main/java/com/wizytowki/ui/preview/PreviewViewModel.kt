package com.wizytowki.ui.preview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wizytowki.data.ContactRepository
import com.wizytowki.data.SavedChange
import com.wizytowki.data.ScanRecord
import com.wizytowki.domain.CardMerger
import com.wizytowki.domain.Choice
import com.wizytowki.domain.ContactComparison
import com.wizytowki.domain.ContactDraft
import com.wizytowki.domain.ContactField
import com.wizytowki.domain.DuplicateFinder
import com.wizytowki.domain.DuplicateMatch
import com.wizytowki.domain.FieldDiff
import com.wizytowki.scan.ScanSession
import com.wizytowki.domain.MergedCard
import com.wizytowki.extract.Entity
import com.wizytowki.extract.EntityExtractor
import com.wizytowki.ocr.CardOcr
import com.wizytowki.ocr.CardRecognizer
import com.wizytowki.scan.DraftStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.wizytowki.data.ActiveEventStore
import com.wizytowki.data.EventQueries
import com.wizytowki.data.EventSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import com.wizytowki.data.EventModeGuard
import kotlinx.coroutines.flow.first
import com.wizytowki.domain.CompanyNameSuggestion

sealed interface PreviewUiState {
    data object Analyzing : PreviewUiState

    /** No finished scan to analyze (e.g. the draft was discarded meanwhile). */
    data object NoScan : PreviewUiState

    data object Failed : PreviewUiState

    /** [card] is [entities] of both sides merged into one record (WF-14, WF-15). */
    data class Ready(
        val ocr: CardOcr,
        val entities: List<Entity> = emptyList(),
        val card: MergedCard = CardMerger.merge(entities),
        val save: SaveState = SaveState.IDLE,
        val review: DuplicateReview? = null,
        /** The contact as the user edits it before saving (WF-20); starts from the recognized [card]. */
        val draft: ContactDraft = ContactDraft.from(card),
        /** Photo URIs of the scanned sides, for the thumbnails (WF-20). */
        val photos: List<String> = emptyList(),
        /** Event where the card was scanned (WF-36, WF-37): the active event at first, then the user's choice. */
        val eventId: Long? = null,
        /** Fields filled in by the app, to be checked by the user (#135: company name from a domain). */
        val suggested: Set<ContactField> = emptySet(),
        /** [eventId] came from the mode "Jestem na wydarzeniu", not from the user's choice in the preview. */
        val eventFromMode: Boolean = false,
        /** Approximate place of the scan, "lat, lon" (WF-24), optional. */
        val location: String = "",
    ) : PreviewUiState {
        /** Fields whose recognized value is uncertain (WF-22); an edited value is no longer marked. */
        val lowConfidence: Set<ContactField>
            get() = ContactField.entries.filterTo(mutableSetOf()) { field ->
                field in suggested || ContactComparison.values(draft, field).any { value ->
                    card.all(field.type).any { it.lowConfidence && it.value == value }
                }
            }

        val editable: Boolean get() = save == SaveState.IDLE || save == SaveState.FAILED
    }
}

enum class SaveState { IDLE, SAVING, SAVED, SAVED_COMPANY, UPDATED, FAILED, UNDO_FAILED }

/**
 * The scanned person is already saved (WF-32): the saved and new values side by side with the
 * user's choice per field (WF-15, #98). Fields without a choice take [FieldDiff.default].
 */
data class DuplicateReview(
    val match: DuplicateMatch,
    val new: ContactDraft,
    val choices: Map<ContactField, Choice> = emptyMap(),
) {
    val diffs: List<FieldDiff> get() = ContactComparison.diff(match.saved.contact, new)

    fun choice(diff: FieldDiff): Choice = choices[diff.field] ?: diff.default

    val result: ContactDraft get() = ContactComparison.resolve(match.saved.contact, new, choices)
}

/**
 * Preview screen (REQUIREMENTS 8a, screen 4): analyzes the finished scan from the draft.
 * Etap 2 shows the recognized text; field editing arrives in Etap 3 (WF-20).
 */
@HiltViewModel
class PreviewViewModel @Inject constructor(
    private val draftStore: DraftStore,
    private val cardRecognizer: CardRecognizer,
    private val entityExtractor: EntityExtractor,
    private val contacts: ContactRepository,
    private val eventQueries: EventQueries,
    private val activeEvent: ActiveEventStore,
    private val eventMode: EventModeGuard,
) : ViewModel() {
    private val _state = MutableStateFlow<PreviewUiState>(PreviewUiState.Analyzing)
    val state: StateFlow<PreviewUiState> = _state.asStateFlow()

    /** Events to choose from in the preview (WF-37). */
    val events: StateFlow<List<EventSummary>> = eventQueries.events()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private var session: ScanSession? = null
    private var lastChange: SavedChange? = null

    init {
        analyze()
    }

    fun retry() = analyze()

    /**
     * Saves the recognized card (#98). When the person is already saved, shows the comparison
     * instead ([PreviewUiState.Ready.review]); otherwise saves a new contact and ends the scan.
     */
    fun save() = persist { ready, scan ->
        val new = ready.draft.cleaned().let { c ->
            // Phones typed by hand are stored like recognized ones, so duplicates still match (WF-13, WF-32).
            c.copy(phones = c.phones.map { entityExtractor.normalizePhone(it) ?: it }.distinct())
        }
        // No person on the card, only a company: the company is saved, not a nameless contact (#126).
        if (new.isCompanyOnly) return@persist finished(ready, SaveState.SAVED_COMPANY, contacts.saveCompanyCard(new, scan))
        val match = DuplicateFinder.find(new, contacts.savedContacts())
        if (match != null) {
            ready.copy(save = SaveState.IDLE, review = DuplicateReview(match, new))
        } else {
            finished(ready, SaveState.SAVED, contacts.saveNew(new, scan))
        }
    }

    /** The user's edit of one field before saving (WF-20); for lists, all its entries. */
    fun edit(field: ContactField, values: List<String>) {
        val ready = _state.value as? PreviewUiState.Ready ?: return
        if (!ready.editable || ready.review != null) return
        _state.value = ready.copy(draft = with(ContactComparison) { ready.draft.with(field, values) }, suggested = ready.suggested - field)
    }

    /** Another event for this scan, or none (WF-37); the mode "Jestem na wydarzeniu" stays as it is. */
    fun chooseEvent(eventId: Long?) = editReady { it.copy(eventId = eventId, eventFromMode = false) }

    /** A new event, dated today, chosen for this scan (WF-37). */
    fun createEvent(name: String) {
        val ready = _state.value as? PreviewUiState.Ready ?: return
        if (!ready.editable || ready.review != null || name.isBlank()) return
        viewModelScope.launch {
            val today = LocalDate.now()
            chooseEvent(eventQueries.create(name, today, today))
        }
    }

    /** Approximate place of the scan, or "" to remove it (WF-24). */
    fun setLocation(location: String) = editReady { it.copy(location = location) }

    private fun editReady(change: (PreviewUiState.Ready) -> PreviewUiState.Ready) {
        val ready = _state.value as? PreviewUiState.Ready ?: return
        if (!ready.editable || ready.review != null) return
        _state.value = change(ready)
    }

    /** Typed comment (WF-23, UI-08). */
    fun editComment(text: String) = editDraft { it.copy(comment = text) }

    /** Result of dictation, added to the comment (WF-23). */
    fun addDictation(text: String) = editDraft { it.withDictation(text) }

    private fun editDraft(change: (ContactDraft) -> ContactDraft) {
        val ready = _state.value as? PreviewUiState.Ready ?: return
        if (!ready.editable || ready.review != null) return
        _state.value = ready.copy(draft = change(ready.draft))
    }

    /** Choice for one field of the comparison. */
    fun choose(field: ContactField, choice: Choice) = updateReview { it.copy(choices = it.choices + (field to choice)) }

    /** "Keep saved" / "Take new" for the whole entry. */
    fun chooseAll(choice: Choice) = updateReview {
        it.copy(choices = ContactComparison.all(it.match.saved.contact, it.new, choice))
    }

    /** Updates the saved person with the chosen values and adds this card to them. */
    fun confirmUpdate() = persist { ready, scan ->
        val review = ready.review ?: return@persist ready
        finished(ready, SaveState.UPDATED, contacts.update(review.match.saved, review.result.copy(comment = review.new.comment), scan))
    }

    /** Not the same person after all: saves the scan as a separate contact. */
    fun saveAsNew() = persist { ready, scan ->
        val review = ready.review ?: return@persist ready
        finished(ready, SaveState.SAVED, contacts.saveNew(review.new, scan))
    }

    fun cancelReview() = updateReview { null }

    private fun updateReview(change: (DuplicateReview) -> DuplicateReview?) {
        val ready = _state.value as? PreviewUiState.Ready ?: return
        val review = ready.review ?: return
        _state.value = ready.copy(review = change(review))
    }

    private suspend fun finished(ready: PreviewUiState.Ready, result: SaveState, change: SavedChange): PreviewUiState.Ready {
        lastChange = change
        draftStore.clear()
        return ready.copy(save = result, review = null)
    }

    /**
     * Undoes the last save or update (#25): the database returns to its earlier state and the scan
     * goes back to the draft – restored from the kept photos – so it can be edited and saved again.
     */
    fun undo() {
        val ready = _state.value as? PreviewUiState.Ready ?: return
        val change = lastChange ?: return
        if (ready.save !in setOf(SaveState.SAVED, SaveState.SAVED_COMPANY, SaveState.UPDATED, SaveState.UNDO_FAILED)) return
        _state.value = ready.copy(save = SaveState.SAVING)
        viewModelScope.launch {
            _state.value = try {
                val photos = change.cardPhotos.mapIndexed { i, path ->
                    draftStore.importImage("file://$path", if (i == 0) "front" else "back")
                }
                val restored = ScanSession(frontUri = photos.first(), backUri = photos.getOrNull(1), backSkipped = photos.size < 2)
                draftStore.save(restored)
                contacts.undo(change)
                session = restored
                lastChange = null
                ready.copy(save = SaveState.IDLE, photos = photos)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ready.copy(save = SaveState.UNDO_FAILED, photos = ready.photos)
            }
        }
    }

    private fun persist(action: suspend (PreviewUiState.Ready, ScanRecord) -> PreviewUiState.Ready) {
        val ready = _state.value as? PreviewUiState.Ready ?: return
        val front = session?.frontUri ?: return
        if (ready.save != SaveState.IDLE && ready.save != SaveState.FAILED) return
        _state.value = ready.copy(save = SaveState.SAVING)
        viewModelScope.launch {
            _state.value = try {
                // The mode may have ended meanwhile (WF-37): its event is then not given to this scan,
                // and an event that is no longer in the database is never given.
                val ended = eventMode.check()
                val eventId = ready.eventId.takeUnless { ended != null && it == ended && (ready.eventFromMode || isGone(it)) }
                action(ready, ScanRecord(front, session?.backUri, ready.ocr.rawText, location = ready.location, eventId = eventId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ready.copy(save = SaveState.FAILED)
            }
        }
    }

    /**
     * No company name on the card: the domain is proposed, marked "Sprawdź" (#135); without a domain
     * the empty field is marked, asking for the name – saved without it, the position has no
     * company (#144).
     */
    private fun PreviewUiState.Ready.withSuggestedCompany(): PreviewUiState.Ready {
        val name = CompanyNameSuggestion.suggest(draft)
        if (name != null) return copy(draft = draft.copy(company = name), suggested = suggested + ContactField.COMPANY)
        return if (draft.company.isBlank() && draft.hasCompanyData) copy(suggested = suggested + ContactField.COMPANY) else this
    }

    private suspend fun isGone(eventId: Long) = eventQueries.event(eventId).first() == null

    private fun analyze() {
        _state.value = PreviewUiState.Analyzing
        viewModelScope.launch {
            val session = draftStore.draft.value ?: draftStore.load()
            this@PreviewViewModel.session = session
            val front = session?.frontUri
            if (front == null) {
                _state.value = PreviewUiState.NoScan
                return@launch
            }
            eventMode.check()
            _state.value = try {
                val ocr = cardRecognizer.recognize(front, session.backUri)
                PreviewUiState.Ready(
                    ocr,
                    entityExtractor.extract(ocr),
                    photos = listOfNotNull(front, session.backUri),
                    // Mode "Jestem na wydarzeniu": every scan goes to the active event (WF-37).
                    eventId = activeEvent.activeEventId.value,
                    eventFromMode = activeEvent.activeEventId.value != null,
                ).withSuggestedCompany()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PreviewUiState.Failed
            }
        }
    }
}
