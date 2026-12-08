package com.wizytowki.ui.contact

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wizytowki.R
import com.wizytowki.data.CompanySummary
import com.wizytowki.data.ContactQueries
import com.wizytowki.data.ContactSummary
import com.wizytowki.domain.fold
import com.wizytowki.ui.theme.Avatar
import com.wizytowki.ui.theme.SectionHeader
import com.wizytowki.ui.theme.TextButton
import com.wizytowki.ui.theme.WizytowkiTheme
import com.wizytowki.ui.theme.asHeading
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.text.Collator
import java.util.Locale
import javax.inject.Inject
import com.wizytowki.ui.theme.BrandBlue
import androidx.compose.material.icons.outlined.Event
import com.wizytowki.data.EventQueries
import com.wizytowki.data.EventSummary
import com.wizytowki.ui.event.eventPeopleLine

enum class BrowseTab { PEOPLE, COMPANIES, EVENTS }

/** What the browse screen shows: the chosen tab, filtered by the search text. */
data class BrowseState(
    val tab: BrowseTab = BrowseTab.PEOPLE,
    val query: String = "",
    val people: List<ContactSummary> = emptyList(),
    val companies: List<CompanySummary> = emptyList(),
    /** Events with the number of people met there (WF-38), newest first. */
    val events: List<EventSummary> = emptyList(),
)

/**
 * The database of people and companies (REQUIREMENTS 8a, screen 1; #112): everyone in Polish
 * alphabetical order, searchable by name, company, position, phone and e-mail, ignoring case
 * and Polish letters.
 */
@HiltViewModel
class BrowseViewModel @Inject constructor(
    queries: ContactQueries,
    events: EventQueries,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val tab = MutableStateFlow(savedState.get<String>(KEY_TAB)?.let(BrowseTab::valueOf) ?: BrowseTab.PEOPLE)
    private val query = MutableStateFlow(savedState.get<String>(KEY_QUERY).orEmpty())
    private val collator = Collator.getInstance(Locale("pl", "PL")).apply { strength = Collator.SECONDARY }

    val state: StateFlow<BrowseState> = combine(
        tab,
        query,
        queries.allContacts(),
        queries.companies(),
        events.events(),
    ) { tab, query, people, companies, events ->
        BrowseState(
            tab = tab,
            query = query,
            people = people.filter { matches(query, listOf(it.firstName, it.lastName, it.company, it.position) + it.contactData) }
                .sortedWith { a, b -> compareNames(a, b) },
            companies = companies.filter { matches(query, listOf(it.name, it.nip)) }
                .sortedWith { a, b -> collator.compare(a.name, b.name) },
            events = events.filter { matches(query, listOf(it.name, it.place)) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BrowseState())

    fun selectTab(value: BrowseTab) {
        tab.value = value
        savedState[KEY_TAB] = value.name
    }

    fun search(text: String) {
        query.value = text
        savedState[KEY_QUERY] = text
    }

    private fun compareNames(a: ContactSummary, b: ContactSummary): Int {
        val byLast = collator.compare(a.lastName.ifBlank { a.firstName }, b.lastName.ifBlank { b.firstName })
        return if (byLast != 0) byLast else collator.compare(a.firstName, b.firstName)
    }

    companion object {
        private const val KEY_TAB = "tab"
        private const val KEY_QUERY = "query"

        /** Every word of [query] occurs in one of [fields]; phones also match without spaces and dashes. */
        fun matches(query: String, fields: List<String>): Boolean {
            val words = fold(query).split(' ').filter { it.isNotBlank() }
            if (words.isEmpty()) return true
            val haystack = fields.joinToString(" ") { fold(it) }
            val digits = fields.joinToString(" ") { field -> field.filter { it.isDigit() } }
            return words.all { word ->
                word in haystack || (word.any { it.isDigit() } && word.filter { it.isDigit() } in digits)
            }
        }
    }
}

/**
 * Look of docs/UI_REDESIGN.md, section 3 (export moved to Settings, owner's feedback): top bar with Back, search pill, People ·
 * Companies segments, a warning about entries without a name, letter headings and a Scan button.
 */
@Composable
fun BrowseScreen(
    viewModel: BrowseViewModel,
    onOpenContact: (Long) -> Unit,
    onOpenCompany: (Long) -> Unit,
    onOpenEvent: (Long) -> Unit,
    onBack: () -> Unit,
    onScan: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    // Only the entries without a name, after "Show" on the warning (a view filter; data unchanged).
    var onlyNameless by rememberSaveable { mutableStateOf(false) }
    val nameless = state.people.count { it.name.isBlank() }
    val people = if (onlyNameless && nameless > 0) state.people.filter { it.name.isBlank() } else state.people
    Box(Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopBar(stringResource(R.string.browse_title), onBack)
            SearchPill(state.query, viewModel::search)
            Segments(state.tab, state.people.size, state.companies.size, state.events.size, viewModel::selectTab)
            if (state.tab == BrowseTab.PEOPLE && nameless > 0) {
                NamelessWarning(nameless, onlyNameless) { onlyNameless = !onlyNameless }
            }
            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 96.dp)) {
                when (state.tab) {
                    BrowseTab.PEOPLE -> {
                        if (people.isEmpty()) item { Text(stringResource(R.string.browse_empty)) }
                        var letter: String? = null
                        people.forEach { person ->
                            val first = indexLetter(person.lastName.ifBlank { person.firstName })
                            if (first != letter) {
                                letter = first
                                item(key = "letter-p-$first") { LetterHeader(first) }
                            }
                            item(key = person.personId) {
                                ListRow(
                                    name = person.name,
                                    title = person.name.ifBlank { stringResource(R.string.contact_no_name) },
                                    subtitle = listOf(person.position, person.company).filter { it.isNotBlank() }.joinToString(" · "),
                                ) { onOpenContact(person.personId) }
                            }
                        }
                    }
                    BrowseTab.COMPANIES -> {
                        if (state.companies.isEmpty()) item { Text(stringResource(R.string.browse_empty)) }
                        var letter: String? = null
                        state.companies.forEach { company ->
                            val first = indexLetter(company.name)
                            if (first != letter) {
                                letter = first
                                item(key = "letter-c-$first") { LetterHeader(first) }
                            }
                            item(key = "c-${company.companyId}") {
                                ListRow(
                                    name = company.name,
                                    title = company.name.ifBlank { stringResource(R.string.company_no_name) },
                                    subtitle = stringResource(R.string.browse_company_people, company.people),
                                ) { onOpenCompany(company.companyId) }
                            }
                        }
                    }
                    // Events with the number of people met there (WF-38).
                    BrowseTab.EVENTS -> {
                        if (state.events.isEmpty()) item { Text(stringResource(R.string.browse_no_events)) }
                        items(state.events, key = { "e-${it.id}" }) { event -> EventRow(event) { onOpenEvent(event.id) } }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onScan,
            // The scanner icon of the home screen's Scan tile, clearly white on the brand blue.
            icon = { Icon(Icons.Outlined.DocumentScanner, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp)) },
            text = { Text(stringResource(R.string.browse_scan), color = Color.White, fontWeight = FontWeight.Bold) },
            containerColor = BrandBlue,
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }
}

/** First letter for the list headings; names that do not start with a letter go under "#". */
private fun indexLetter(name: String): String =
    name.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercase() ?: "#"

/** Top bar of the list screens: Back, title and actions on the right. */
@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
        }
        Text(
            title,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp).asHeading(),
        )
        actions()
    }
}

@Composable
private fun SearchPill(query: String, onSearch: (String) -> Unit) {
    val pill = RoundedCornerShape(28.dp)
    TextField(
        value = query,
        onValueChange = onSearch,
        placeholder = { Text(stringResource(R.string.browse_search)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        shape = pill,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Segments(tab: BrowseTab, people: Int, companies: Int, events: Int, onSelect: (BrowseTab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(28.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Segment(stringResource(R.string.browse_people, people), tab == BrowseTab.PEOPLE, Modifier.weight(1f)) { onSelect(BrowseTab.PEOPLE) }
        Segment(stringResource(R.string.browse_companies, companies), tab == BrowseTab.COMPANIES, Modifier.weight(1f)) { onSelect(BrowseTab.COMPANIES) }
        Segment(stringResource(R.string.browse_events, events), tab == BrowseTab.EVENTS, Modifier.weight(1.2f)) { onSelect(BrowseTab.EVENTS) }
    }
}

/** One event: name, dates, place and how many people were met there (WF-38). */
@Composable
private fun EventRow(event: EventSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Event, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Column(Modifier.weight(1f)) {
            Text(event.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                eventPeopleLine(event),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Segment(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(24.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NamelessWarning(count: Int, filtered: Boolean, onToggle: () -> Unit) {
    val colors = WizytowkiTheme.colors
    val resources: Resources = LocalContext.current.resources
    Row(
        Modifier.fillMaxWidth().background(colors.warningContainer, RoundedCornerShape(14.dp)).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = colors.warningOutline, modifier = Modifier.size(20.dp))
        Text(
            resources.getQuantityString(R.plurals.browse_nameless, count, count),
            color = colors.onWarningContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onToggle,
            modifier = Modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = colors.warningOutline),
        ) {
            Text(stringResource(if (filtered) R.string.browse_show_all else R.string.browse_show), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LetterHeader(letter: String) {
    SectionHeader(letter, Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp))
}

@Composable
private fun ListRow(name: String, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Avatar(name, size = 44.dp)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (name.isBlank()) WizytowkiTheme.colors.warningOutline else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
