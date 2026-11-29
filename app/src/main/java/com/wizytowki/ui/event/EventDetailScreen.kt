package com.wizytowki.ui.event

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wizytowki.R
import com.wizytowki.data.ContactQueries
import com.wizytowki.data.ContactSummary
import com.wizytowki.data.EventQueries
import com.wizytowki.data.EventSummary
import com.wizytowki.ui.contact.ExportButton
import com.wizytowki.ui.contact.ExportStatus
import com.wizytowki.ui.contact.ExportViewModel
import com.wizytowki.ui.contact.TopBar
import com.wizytowki.ui.theme.Avatar
import com.wizytowki.ui.theme.SectionHeader
import com.wizytowki.ui.theme.WizytowkiTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** One event (WF-38): its data and the people met there. */
@HiltViewModel
class EventDetailViewModel @Inject constructor(
    events: EventQueries,
    contacts: ContactQueries,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val id: Long = checkNotNull(savedState[ARG_ID])

    val event: StateFlow<EventSummary?> = events.event(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val people: StateFlow<List<ContactSummary>> = contacts.contactsAtEvent(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    companion object {
        const val ARG_ID = "id"
    }
}

/**
 * Event screen (WF-38): dates, place, the people met there – each opens the person's card – and
 * export of only this group.
 */
@Composable
fun EventDetailScreen(
    viewModel: EventDetailViewModel,
    onOpenContact: (Long) -> Unit,
    onBack: () -> Unit,
    exportViewModel: ExportViewModel = hiltViewModel(),
) {
    val event by viewModel.event.collectAsState()
    val people by viewModel.people.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TopBar(event?.name.orEmpty(), onBack)
        val e = event ?: return@Column
        Text(eventPeopleLine(e), style = MaterialTheme.typography.bodyLarge, color = WizytowkiTheme.colors.link)

        SectionHeader(stringResource(R.string.event_people_header), Modifier.padding(top = 4.dp))
        if (people.isEmpty()) {
            Text(stringResource(R.string.event_no_people), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                people.forEach { person -> PersonRow(person) { onOpenContact(person.personId) } }
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.event_export_info), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ExportButton(exportViewModel, personIds = people.map { it.personId }.toSet(), label = e.name, text = R.string.event_export_group)
                    ExportStatus(exportViewModel)
                }
            }
        }
    }
}

@Composable
private fun PersonRow(person: ContactSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(person.name)
        Column(Modifier.weight(1f)) {
            Text(
                person.name.ifBlank { stringResource(R.string.contact_no_name) },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val line = listOf(person.position, person.company).filter { it.isNotBlank() }.joinToString(" · ")
            if (line.isNotEmpty()) {
                Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
