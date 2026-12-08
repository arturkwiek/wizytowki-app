package com.wizytowki.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.wizytowki.R
import com.wizytowki.ui.theme.OutlinedButton
import com.wizytowki.ui.theme.WizytowkiTheme

/** The app's only runtime permission and the way to change it (WNF-04, #35). */
object AppPermissions {
    fun locationGranted(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** The system page of this app, where its permissions are switched on and off. */
    fun openAppSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** "Uprawnienia" in Settings: the location state, read again when the user comes back from the system page. */
@Composable
fun PermissionsSection() {
    val context = LocalContext.current
    var location by remember { mutableStateOf(AppPermissions.locationGranted(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) location = AppPermissions.locationGranted(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    PermissionsCard(location, onOpenSettings = { AppPermissions.openAppSettings(context) })
}

/**
 * What the app may use and why (REQUIREMENTS 8a, screen 9; WNF-04): location is the only
 * permission it asks for; the camera and the microphone are used by Google's scanner and the
 * phone's speech recognition, and the app has no internet access at all.
 */
@Composable
fun PermissionsCard(locationGranted: Boolean, onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Entry(
                R.string.permission_location,
                stringResource(if (locationGranted) R.string.permission_location_on else R.string.permission_location_off),
                R.string.permission_location_purpose,
            )
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.permission_open_settings))
            }
            Entry(R.string.permission_camera, stringResource(R.string.permission_not_needed), R.string.permission_camera_purpose)
            Entry(R.string.permission_microphone, stringResource(R.string.permission_not_needed), R.string.permission_microphone_purpose)
            Entry(R.string.permission_internet, stringResource(R.string.permission_internet_none), R.string.permission_internet_purpose)
        }
    }
}

@Composable
private fun Entry(title: Int, state: String, purpose: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(state, style = MaterialTheme.typography.bodyMedium, color = WizytowkiTheme.colors.link)
        Text(stringResource(purpose), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
