package com.wizytowki.ui.event

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wizytowki.R
import com.wizytowki.data.ActiveEventStore
import com.wizytowki.data.EventQueries
import com.wizytowki.data.EventSummary
import com.wizytowki.ui.contact.TopBar
import com.wizytowki.ui.preview.formFieldColors
import com.wizytowki.ui.theme.MainButtonShape
import com.wizytowki.ui.theme.SectionHeader
import com.wizytowki.ui.theme.TextButton
import com.wizytowki.ui.theme.WizytowkiTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject

/** "Jestem na wydarzeniu" (WF-37): choose an event, or create one, and start the mode. */
@HiltViewModel
class ChooseEventViewModel @Inject constructor(
    private val queries: EventQueries,
    private val active: ActiveEventStore,
) : ViewModel() {
    val events: StateFlow<List<EventSummary>> = queries.events()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun start(eventId: Long) = active.start(eventId)

    /** Creates the event (or finds the one with the same name) and starts the mode; [onStarted] when done. */
    fun createAndStart(name: String, from: LocalDate?, to: LocalDate?, place: String, onStarted: () -> Unit) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val end = if (from != null && to != null && to.isBefore(from)) from else to
            active.start(queries.create(name, from, end, place))
            onStarted()
        }
    }
}

@Composable
fun ChooseEventScreen(viewModel: ChooseEventViewModel, onDone: () -> Unit, onBack: () -> Unit) {
    val events by viewModel.events.collectAsState()
    var name by rememberSaveable { mutableStateOf("") }
    var place by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var to by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TopBar(stringResource(R.string.event_mode_title), onBack)
        Text(stringResource(R.string.event_mode_info), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionHeader(stringResource(R.string.event_new), Modifier.padding(top = 4.dp))
        TextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.event_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            shape = MaterialTheme.shapes.small,
            colors = formFieldColors(low = false),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DateField(stringResource(R.string.event_date_from), LocalDate.ofEpochDay(from), Modifier.weight(1f)) {
                from = it.toEpochDay()
                if (to < from) to = from
            }
            DateField(stringResource(R.string.event_date_to), LocalDate.ofEpochDay(to), Modifier.weight(1f)) {
                to = maxOf(it.toEpochDay(), from)
            }
        }
        TextField(
            value = place,
            onValueChange = { place = it },
            label = { Text(stringResource(R.string.event_place)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            shape = MaterialTheme.shapes.small,
            colors = formFieldColors(low = false),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { viewModel.createAndStart(name, LocalDate.ofEpochDay(from), LocalDate.ofEpochDay(to), place, onDone) },
            enabled = name.isNotBlank(),
            shape = MainButtonShape,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.event_start), fontWeight = FontWeight.Bold) }

        if (events.isNotEmpty()) {
            SectionHeader(stringResource(R.string.event_existing), Modifier.padding(top = 8.dp))
            events.forEach { event ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) {
                        viewModel.start(event.id)
                        onDone()
                    },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Row(
                        Modifier.padding(16.dp).heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.Event, contentDescription = null, tint = WizytowkiTheme.colors.link)
                        Column(Modifier.weight(1f)) {
                            Text(event.name, style = MaterialTheme.typography.titleMedium)
                            Text(eventDetails(event), style = MaterialTheme.typography.bodySmall, color = WizytowkiTheme.colors.muted)
                        }
                    }
                }
            }
        }
    }
}

/** A date with the system calendar for changing it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, date: LocalDate, modifier: Modifier, onDate: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = state) }
    }
    Row(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button) { open = true }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = WizytowkiTheme.colors.link, modifier = Modifier.size(20.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(EventDates.format(date, date, currentLocale()), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
