package com.wizytowki.ui.preview

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.wizytowki.ui.theme.OutlinedButton
import androidx.compose.material3.Text
import com.wizytowki.ui.theme.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wizytowki.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.IconButton
import com.wizytowki.data.EventSummary
import com.wizytowki.ui.event.EventPickerDialog
import com.wizytowki.ui.settings.AppPermissions
import com.wizytowki.ui.theme.WizytowkiTheme

/**
 * Circumstances of meeting the contact (WF-24): the scan date, saved automatically, and optionally
 * the event and the approximate place. Location is asked for only when the user taps
 * "Add place", with the purpose explained first (WNF-04); it is read from the phone's last known
 * position, offline, and stored as coordinates only on the phone.
 */
@Composable
fun MeetingSection(
    event: EventSummary?,
    events: List<EventSummary>,
    location: String,
    enabled: Boolean,
    onChooseEvent: (Long?) -> Unit,
    onCreateEvent: (String) -> Unit,
    onLocation: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scannedAt = remember { LocalDateTime.now().format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)) }
    var problem by rememberSaveable { mutableStateOf(false) }
    // Refused (now or for good): say why nothing was added and where to allow it (#35).
    var denied by rememberSaveable { mutableStateOf(false) }

    fun readLocation() {
        scope.launch {
            val found = withContext(Dispatchers.IO) { lastKnownLocation(context) }
            problem = found == null
            denied = false
            found?.let(onLocation)
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) readLocation() else denied = true
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.meeting_scanned_at, scannedAt), style = MaterialTheme.typography.bodyMedium)
        EventRow(event, events, enabled, onChooseEvent, onCreateEvent)
        if (location.isEmpty()) {
            Text(stringResource(R.string.meeting_location_purpose), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(
                enabled = enabled,
                onClick = {
                    if (hasLocationPermission(context)) readLocation() else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Outlined.Place, contentDescription = null)
                Text(stringResource(R.string.meeting_add_location))
            }
            if (denied) {
                Text(stringResource(R.string.meeting_location_denied), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { AppPermissions.openAppSettings(context) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.permission_open_settings))
                }
            } else if (problem) {
                Text(stringResource(R.string.meeting_location_unavailable), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Place, contentDescription = stringResource(R.string.meeting_location))
                Text(location, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                TextButton(enabled = enabled, onClick = { onLocation("") }) { Text(stringResource(R.string.meeting_remove_location)) }
            }
        }
    }
}

/**
 * The event of this scan (WF-37): set from "Jestem na wydarzeniu", can be changed or removed.
 */
@Composable
private fun EventRow(
    event: EventSummary?,
    events: List<EventSummary>,
    enabled: Boolean,
    onChoose: (Long?) -> Unit,
    onCreate: (String) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    if (picking) {
        EventPickerDialog(
            events = events,
            allowNone = event != null,
            onPick = { picking = false; onChoose(it) },
            onCreate = { picking = false; onCreate(it) },
            onDismiss = { picking = false },
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
            .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.Event, contentDescription = null, tint = WizytowkiTheme.colors.link)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.meeting_event), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                event?.name ?: stringResource(R.string.event_none),
                style = MaterialTheme.typography.bodyLarge,
                color = if (event == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
        TextButton(enabled = enabled, onClick = { picking = true }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(if (event == null) R.string.event_pick else R.string.event_change))
        }
        if (event != null) {
            IconButton(enabled = enabled, onClick = { onChoose(null) }) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.event_unassign))
            }
        }
    }
}

private fun hasLocationPermission(context: Context) =
    AppPermissions.locationGranted(context)

/** Most recent position any provider knows, formatted; null when there is none. Works offline. */
@SuppressLint("MissingPermission") // checked by the caller
private fun lastKnownLocation(context: Context): String? {
    if (!hasLocationPermission(context)) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return manager.getProviders(true)
        .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
        ?.let { formatCoordinates(it.latitude, it.longitude) }
}

/** "52.22970, 21.01220" – five decimals, about 1 m, dot as separator in every language. */
internal fun formatCoordinates(latitude: Double, longitude: Double): String =
    String.format(Locale.ROOT, "%.5f, %.5f", latitude, longitude)
