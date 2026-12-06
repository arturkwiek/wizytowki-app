package com.wizytowki.ui.settings

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.wizytowki.R
import com.wizytowki.data.backup.BackupManifest
import com.wizytowki.ui.contact.CreateTypedDocument
import com.wizytowki.ui.theme.OutlinedButton
import com.wizytowki.ui.theme.TextButton
import com.wizytowki.ui.theme.WizytowkiTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * "Kopia zapasowa" in Settings (#146): the whole database with the card photos in one file,
 * encrypted with the user's password, and restoring such a file.
 */
@Composable
fun BackupSection(viewModel: BackupViewModel) {
    val state by viewModel.state.collectAsState()
    // Dialogs: the password of a new backup, or of the backup file just picked.
    var askNewPassword by remember { mutableStateOf(false) }
    var openedUri by remember { mutableStateOf<String?>(null) }
    val saveFile = rememberLauncherForActivityResult(CreateTypedDocument()) { uri -> viewModel.create(uri?.toString()) }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> openedUri = uri?.toString() }
    val working = state is BackupState.Working || state == BackupState.Restarting

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.backup_info), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                onClick = { viewModel.dismiss(); askNewPassword = true },
                enabled = !working,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.backup_create)) }
            OutlinedButton(
                onClick = { viewModel.dismiss(); openFile.launch(arrayOf("*/*")) },
                enabled = !working,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.backup_restore)) }
            Status(state)
        }
    }

    if (askNewPassword) {
        PasswordDialog(
            title = stringResource(R.string.backup_create),
            repeat = true,
            onDismiss = { askNewPassword = false },
            onConfirm = { password ->
                askNewPassword = false
                viewModel.choosePassword(password)
                saveFile.launch(fileName() to MIME)
            },
        )
    }
    openedUri?.let { uri ->
        PasswordDialog(
            title = stringResource(R.string.backup_restore_password),
            repeat = false,
            onDismiss = { openedUri = null },
            onConfirm = { password ->
                openedUri = null
                viewModel.check(uri, password)
            },
        )
    }
    (state as? BackupState.Ready)?.let { ConfirmRestore(it.manifest, onConfirm = viewModel::restore, onDismiss = viewModel::dismiss) }

    val context = LocalContext.current
    LaunchedEffect(state) { if (state == BackupState.Restarting) restart(context) }
}

@Composable
private fun Status(state: BackupState) {
    when (state) {
        is BackupState.Working -> {
            Text(
                stringResource(
                    when (state.task) {
                        BackupState.Task.CREATE -> R.string.backup_working_create
                        BackupState.Task.CHECK -> R.string.backup_working_check
                        BackupState.Task.RESTORE -> R.string.backup_working_restore
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        is BackupState.Created -> Text(
            stringResource(R.string.backup_created, state.manifest.persons, state.manifest.cards, state.manifest.photos.size),
            color = WizytowkiTheme.colors.link,
        )
        is BackupState.Failed -> Text(
            stringResource(
                when (state.problem) {
                    BackupProblem.WRONG_PASSWORD -> R.string.backup_error_password
                    BackupProblem.NOT_A_BACKUP -> R.string.backup_error_not_backup
                    BackupProblem.TOO_NEW -> R.string.backup_error_too_new
                    BackupProblem.DAMAGED -> R.string.backup_error_damaged
                    BackupProblem.CREATE_FAILED -> R.string.backup_error_create
                },
            ),
            color = MaterialTheme.colorScheme.error,
        )
        BackupState.Restarting -> Text(stringResource(R.string.backup_restarting), style = MaterialTheme.typography.bodyMedium)
        BackupState.Idle, is BackupState.Ready -> Unit
    }
}

/**
 * The password of a backup. A new one is typed twice, has at least [BackupViewModel.MIN_PASSWORD]
 * characters and comes with the warning that a forgotten password cannot be recovered.
 */
@Composable
private fun PasswordDialog(title: String, repeat: Boolean, onDismiss: () -> Unit, onConfirm: (CharArray) -> Unit) {
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val tooShort = repeat && password.length < BackupViewModel.MIN_PASSWORD
    val differs = repeat && again.isNotEmpty() && again != password
    val valid = password.isNotEmpty() && (!repeat || (!tooShort && again == password))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordField(password, { password = it }, stringResource(R.string.backup_password))
                if (repeat) {
                    PasswordField(again, { again = it }, stringResource(R.string.backup_password_repeat))
                    val hint = when {
                        tooShort -> stringResource(R.string.backup_password_short, BackupViewModel.MIN_PASSWORD)
                        differs -> stringResource(R.string.backup_password_differs)
                        else -> null
                    }
                    hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text(
                        stringResource(R.string.backup_password_warning),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password.toCharArray()) }, enabled = valid) { Text(stringResource(R.string.backup_next)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** What the backup holds, and that it replaces everything (the current data is kept aside). */
@Composable
private fun ConfirmRestore(manifest: BackupManifest, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val date = runCatching { LocalDateTime.parse(manifest.createdAt).format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) }
        .getOrDefault(manifest.createdAt)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
        text = { Text(stringResource(R.string.backup_restore_confirm, date, manifest.persons, manifest.cards, manifest.photos.size)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.backup_restore_action), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private const val MIME = "application/octet-stream"

private fun fileName() = "wizytowki-kopia-${LocalDate.now()}.wizkopia"

/** Starts the app again; at its start the staged backup is put in place (BackupManager). */
private fun restart(context: Context) {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    context.startActivity(Intent.makeRestartActivityTask(launch.component))
    Runtime.getRuntime().exit(0)
}
