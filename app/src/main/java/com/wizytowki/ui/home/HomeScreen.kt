package com.wizytowki.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.ConfigurationCompat
import com.wizytowki.BuildConfig
import com.wizytowki.R
import com.wizytowki.data.ContactSummary
import com.wizytowki.ui.theme.AppIcon
import com.wizytowki.ui.theme.Avatar
import com.wizytowki.ui.theme.BrandBlue
import com.wizytowki.ui.theme.TextButton
import com.wizytowki.ui.theme.WizytowkiTheme
import com.wizytowki.ui.theme.asHeading
import java.time.LocalDate
import java.util.Locale
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.Event
import com.wizytowki.data.EventSummary
import com.wizytowki.ui.event.eventDetails
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.QrCode2

/**
 * Home screen (REQUIREMENTS 8a, screen 1; look: docs/UI_REDESIGN.md, section 2): the "Scan" tile
 * dominates (UI-01), an interrupted scan can be resumed (UI-09), and recently added contacts open
 * their cards.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onScan: () -> Unit,
    onResume: () -> Unit,
    onOpenContact: (Long) -> Unit,
    onBrowse: () -> Unit,
    onAddManually: () -> Unit,
    onSettings: () -> Unit,
    onChooseEvent: () -> Unit,
    onMyCard: () -> Unit,
) {
    val count by viewModel.contactCount.collectAsState()
    val companies by viewModel.companyCount.collectAsState()
    val draft by viewModel.draft.collectAsState()
    val recent by viewModel.recent.collectAsState()
    val activeEvent by viewModel.activeEventSummary.collectAsState()
    val endedEvent by viewModel.endedEvent.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Header(onSettings)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CounterTile(count, R.plurals.home_people_in_database, Modifier.weight(1f))
            CounterTile(companies, R.plurals.home_companies_in_database, Modifier.weight(1f))
        }
        draft?.let { DraftCard(draft = it, onResume = onResume, onDiscard = viewModel::discardDraft) }
        endedEvent?.let { EndedEventNote(it, viewModel::dismissEndedEvent) }
        // Mode "Jestem na wydarzeniu" (WF-37): every scan goes to this event.
        activeEvent?.let { EventBar(it, onStop = viewModel::stopEvent) }
        ScanTile(onScan)
        // Both tiles as tall as the higher one, also when a label wraps.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            // The whole database of people and companies, with search (REQUIREMENTS 8a, screen 1; #112).
            ActionTile(Icons.Outlined.Groups, stringResource(R.string.home_browse), onBrowse, Modifier.weight(1f))
            // A contact without a card, e.g. from a conversation (#118).
            ActionTile(Icons.Outlined.PersonAddAlt, stringResource(R.string.home_add_manually), onAddManually, Modifier.weight(1f))
        }
        if (activeEvent == null) EventModeTile(onChooseEvent)
        // The owner's own card, shown at fairs as a photo or a QR code (#151).
        WideTile(Icons.Outlined.QrCode2, R.string.my_card_title, R.string.my_card_hint, onMyCard)
        if (recent.isNotEmpty()) RecentSection(recent, onOpenContact, onBrowse)
        // Which build is installed (owner's request): version and commit.
        Text(
            stringResource(R.string.home_build_info, BuildConfig.VERSION_NAME, BuildConfig.GIT_COMMIT),
            style = MaterialTheme.typography.bodySmall,
            color = WizytowkiTheme.colors.muted,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

@Composable
private fun Header(onSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        AppIcon()
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(R.string.app_name),
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).asHeading(),
        )
        FilledTonalIconButton(
            onClick = onSettings,
            modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        ) {
            Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.nav_settings))
        }
    }
}

@Composable
private fun CounterTile(value: Int, label: Int, modifier: Modifier) {
    val resources = LocalContext.current.resources
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("$value", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(
                resources.getQuantityString(label, value),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The active event: name, dates and scans, and "Zakończ" to end the mode (WF-37). */
@Composable
private fun EventBar(event: EventSummary, onStop: () -> Unit) {
    val extra = WizytowkiTheme.colors
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.Event, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.event_active, event.name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(eventDetails(event), style = MaterialTheme.typography.bodyMedium, color = extra.link)
            }
            TextButton(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.event_stop), fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The mode ended by itself after the event's last day (WF-37). */
@Composable
private fun EndedEventNote(name: String, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.EventAvailable, contentDescription = null, tint = WizytowkiTheme.colors.link)
            Text(
                stringResource(R.string.event_mode_ended, name),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.action_ok)) }
        }
    }
}

/** Starts the mode "Jestem na wydarzeniu" (WF-37). */
@Composable
private fun EventModeTile(onClick: () -> Unit) = WideTile(Icons.Outlined.Event, R.string.event_mode_title, R.string.event_mode_hint, onClick)

/** A full-width tile with an icon, a title and a hint. */
@Composable
private fun WideTile(icon: ImageVector, title: Int, hint: Int, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            Modifier.padding(16.dp).heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = WizytowkiTheme.colors.link)
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ScanTile(onScan: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onScan),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = BrandBlue, contentColor = Color.White),
    ) {
        Row(
            modifier = Modifier.padding(20.dp).heightIn(min = 72.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(56.dp).background(Color.White, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.DocumentScanner, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(30.dp))
            }
            Column {
                Text(stringResource(R.string.home_scan_card), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.home_scan_hint), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

@Composable
private fun ActionTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    Card(
        modifier = modifier.fillMaxHeight().clickable(role = Role.Button, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp).heightIn(min = 72.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = WizytowkiTheme.colors.link)
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun RecentSection(recent: List<ContactSummary>, onOpenContact: (Long) -> Unit, onAll: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(
            stringResource(R.string.home_recent),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onAll, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.home_all))
        }
    }
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    val today = LocalDate.now()
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        recent.forEachIndexed { index, contact ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 68.dp))
            ContactRow(contact, contact.createdAt?.toLocalDate()?.let { dateLabel(it, today, locale) }) { onOpenContact(contact.personId) }
        }
    }
}

@Composable
private fun dateLabel(date: LocalDate, today: LocalDate, locale: Locale): String = when (RecentDate.kind(date, today)) {
    RecentDate.Kind.TODAY -> stringResource(R.string.date_today)
    RecentDate.Kind.YESTERDAY -> stringResource(R.string.date_yesterday)
    RecentDate.Kind.OTHER -> RecentDate.short(date, today, locale)
}

@Composable
private fun ContactRow(contact: ContactSummary, date: String?, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(contact.name)
        Column(Modifier.weight(1f)) {
            Text(
                contact.name.ifBlank { stringResource(R.string.contact_no_name) },
                style = MaterialTheme.typography.titleMedium,
                color = if (contact.name.isBlank()) WizytowkiTheme.colors.warningOutline else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val line = listOf(contact.position, contact.company).filter { it.isNotBlank() }.joinToString(" · ")
            if (line.isNotEmpty()) {
                Text(
                    line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        date?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = WizytowkiTheme.colors.muted) }
    }
}
