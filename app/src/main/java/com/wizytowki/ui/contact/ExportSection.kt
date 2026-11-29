package com.wizytowki.ui.contact

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.wizytowki.ui.theme.WizytowkiTheme
import androidx.compose.material3.Text
import com.wizytowki.ui.theme.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wizytowki.R
import com.wizytowki.data.ContactDetails
import com.wizytowki.data.ContactQueries
import com.wizytowki.data.export.ContactExport
import com.wizytowki.data.export.ExportFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.Icon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Button
import com.wizytowki.ui.theme.MainButtonShape
import android.app.Activity
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract

/** Writes exported text to a file the user picked (#122). Separate from the view model for tests. */
fun interface ExportTarget {
    suspend fun write(uri: String, text: String)
}

class ContentResolverExportTarget @Inject constructor(@ApplicationContext private val context: Context) : ExportTarget {
    override suspend fun write(uri: String, text: String) = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openOutputStream(Uri.parse(uri), "wt") ?: throw IOException("Cannot open $uri")
        stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }
}

sealed interface ExportState {
    data object Idle : ExportState
    data object Working : ExportState
    data class Done(val count: Int) : ExportState
    data object Failed : ExportState
}

/** Export of all saved contacts to a file (#122); nothing leaves the phone unless the user picks a place. */
@HiltViewModel
class ExportViewModel @Inject constructor(
    private val queries: ContactQueries,
    private val target: ExportTarget,
) : ViewModel() {
    private val _state = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = _state.asStateFlow()

    /** All contacts, or only [personIds] (the people of an event, WF-38). */
    fun export(format: ExportFormat, uri: String, personIds: Set<Long>? = null) {
        if (_state.value == ExportState.Working) return
        _state.value = ExportState.Working
        viewModelScope.launch {
            _state.value = try {
                val contacts = allDetails().filter { personIds == null || it.personId in personIds }
                target.write(uri, ContactExport.write(format, contacts))
                ExportState.Done(contacts.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ExportState.Failed
            }
        }
    }

    fun dismiss() {
        _state.value = ExportState.Idle
    }

    private suspend fun allDetails(): List<ContactDetails> =
        queries.allContacts().first().mapNotNull { queries.contact(it.personId).first() }
}

/** "Export contacts" button: format choice, the system save dialog, then the result (#122). */
/**
 * "Eksportuj kontakty" button (in Settings): opens the choice of format and then the system's
 * file save dialog, as before.
 */
@Composable
fun ExportButton(
    viewModel: ExportViewModel,
    personIds: Set<Long>? = null,
    label: String = "",
    text: Int = R.string.export_action,
) {
    val state by viewModel.state.collectAsState()
    var choosing by rememberSaveable { mutableStateOf(false) }
    var format by rememberSaveable { mutableStateOf(ExportFormat.VCARD) }
    val saveFile = rememberLauncherForActivityResult(CreateTypedDocument()) { uri ->
        uri?.let { viewModel.export(format, it.toString(), personIds) }
    }

    // Icon and words: the arrow alone was not clear (owner's feedback, 2026-11-28).
    Button(
        onClick = { choosing = true },
        enabled = state != ExportState.Working,
        shape = MainButtonShape,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(stringResource(text), modifier = Modifier.padding(start = 8.dp), fontWeight = FontWeight.SemiBold)
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(stringResource(R.string.export_choose)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExportFormat.entries.forEach { option ->
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .clickable(role = Role.Button) {
                                    choosing = false
                                    format = option
                                    viewModel.dismiss()
                                    saveFile.launch(ContactExport.fileName(option, label = label) to option.mimeType)
                                }
                                .padding(vertical = 8.dp),
                        ) {
                            Text(option.title(), style = MaterialTheme.typography.titleMedium)
                            Text(option.description(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** How the export went, under the top bar. */
@Composable
fun ExportStatus(viewModel: ExportViewModel) {
    when (val s = viewModel.state.collectAsState().value) {
        ExportState.Working -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        is ExportState.Done -> Text(stringResource(R.string.export_done, s.count), color = WizytowkiTheme.colors.link)
        ExportState.Failed -> Text(stringResource(R.string.export_failed), color = MaterialTheme.colorScheme.error)
        ExportState.Idle -> Unit
    }
}

/**
 * The system's "save as" with the file's own type (#136): with the wildcard type Android did not know the
 * extension and named a second export "wizytowki-….json (1)" instead of "wizytowki-… (1).json".
 * Input: file name and MIME type.
 */
internal class CreateTypedDocument : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.second)
            .putExtra(Intent.EXTRA_TITLE, input.first)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data?.takeIf { resultCode == Activity.RESULT_OK }
}

@Composable
private fun ExportFormat.title() = stringResource(
    when (this) {
        ExportFormat.VCARD -> R.string.export_vcard
        ExportFormat.CSV -> R.string.export_csv
        ExportFormat.JSON -> R.string.export_json
    },
)

@Composable
private fun ExportFormat.description() = stringResource(
    when (this) {
        ExportFormat.VCARD -> R.string.export_vcard_info
        ExportFormat.CSV -> R.string.export_csv_info
        ExportFormat.JSON -> R.string.export_json_info
    },
)
