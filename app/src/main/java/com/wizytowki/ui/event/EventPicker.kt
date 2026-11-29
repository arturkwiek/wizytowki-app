package com.wizytowki.ui.event

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.wizytowki.R
import com.wizytowki.data.EventSummary
import com.wizytowki.ui.theme.TextButton
import com.wizytowki.ui.theme.WizytowkiTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Dates of an event: "13 lis 2026", "13–14 lis 2026", "30 lis – 2 gru 2026" (WF-36). */
object EventDates {
    fun format(from: LocalDate?, to: LocalDate?, locale: Locale): String {
        if (from == null && to == null) return ""
        val start = from ?: to!!
        val end = to ?: start
        val full = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
        fun clean(s: String) = s.replace(".", "")
        return when {
            start == end -> clean(full.format(start))
            start.year == end.year && start.month == end.month -> "${start.dayOfMonth}–${clean(full.format(end))}"
            start.year == end.year -> "${clean(DateTimeFormatter.ofPattern("d MMM", locale).format(start))} – ${clean(full.format(end))}"
            else -> "${clean(full.format(start))} – ${clean(full.format(end))}"
        }
    }
}

@Composable
fun currentLocale(): Locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()

/** Dates and number of scans of an event, for its second line. */
@Composable
fun eventDetails(event: EventSummary): String {
    val dates = EventDates.format(event.dateFrom, event.dateTo, currentLocale())
    val scans = pluralStringResource(R.plurals.event_scans, event.cards, event.cards)
    return listOf(dates, event.place, scans).filter { it.isNotBlank() }.joinToString(" · ")
}

/** Dates, place and people met, for the list of events (WF-38). */
@Composable
fun eventPeopleLine(event: EventSummary): String {
    val dates = EventDates.format(event.dateFrom, event.dateTo, currentLocale())
    val people = pluralStringResource(R.plurals.event_people, event.people, event.people)
    return listOf(dates, event.place, people).filter { it.isNotBlank() }.joinToString(" · ")
}

/**
 * Choice of an event (WF-37): an existing one, a new one by name, or – when [allowNone] – none.
 */
@Composable
fun EventPickerDialog(
    events: List<EventSummary>,
    allowNone: Boolean,
    onPick: (Long?) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.event_choose)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.event_new_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = { onCreate(name) },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.event_create)) }
                if (events.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(events, key = { it.id }) { event ->
                            Column(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                    .clickable(role = Role.Button) { onPick(event.id) }
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(event.name, style = MaterialTheme.typography.titleMedium)
                                Text(eventDetails(event), style = MaterialTheme.typography.bodySmall, color = WizytowkiTheme.colors.muted)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (allowNone) TextButton(onClick = { onPick(null) }) { Text(stringResource(R.string.event_none)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
