package com.wizytowki.ui.preview

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.wizytowki.R
import java.util.Locale

/** Languages of dictation (WF-23); BCP-47 tags passed to the speech recognizer. */
enum class DictationLanguage(val tag: String) { PL("pl-PL"), EN("en-US") }

/**
 * Dictation of the comment (WF-23): the chosen language, whether the phone has no recognizer, and
 * [start] for any microphone button (in the comment field or the preview's bottom bar).
 */
class Dictation internal constructor(
    private val languageState: MutableState<DictationLanguage>,
    private val unavailableState: MutableState<Boolean>,
    private val launch: (Intent) -> Unit,
) {
    var language: DictationLanguage
        get() = languageState.value
        set(value) { languageState.value = value }

    val unavailable: Boolean get() = unavailableState.value

    fun start() {
        unavailableState.value = !startDictation(language, launch)
    }
}

@Composable
fun rememberDictation(onDictated: (String) -> Unit): Dictation {
    val language = rememberSaveable {
        mutableStateOf(if (Locale.getDefault().language == "pl") DictationLanguage.PL else DictationLanguage.EN)
    }
    val unavailable = rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onDictated)
        }
    }
    return Dictation(language, unavailable) { launcher.launch(it) }
}

/**
 * The user's comment (WF-23, UI-08): typed, or dictated with one tap on the microphone.
 * Dictation uses the system speech recognizer screen with offline preferred, so the app itself
 * needs no microphone permission (WNF-04) and nothing is sent by the app (WNF-01).
 * With [showMicrophone] false the microphone is elsewhere (the preview's bottom bar).
 */
@Composable
fun CommentSection(
    comment: String,
    enabled: Boolean,
    onEdit: (String) -> Unit,
    onDictated: (String) -> Unit,
    dictation: Dictation = rememberDictation(onDictated),
    showMicrophone: Boolean = true,
) {
    val prompt = stringResource(R.string.preview_dictate)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextField(
            value = comment,
            onValueChange = onEdit,
            label = { Text(stringResource(R.string.preview_add_comment)) },
            enabled = enabled,
            minLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            trailingIcon = if (showMicrophone) {
                {
                    IconButton(enabled = enabled, onClick = dictation::start) {
                        Icon(Icons.Filled.Mic, contentDescription = prompt)
                    }
                }
            } else {
                null
            },
            shape = MaterialTheme.shapes.small,
            colors = formFieldColors(low = false),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.preview_dictation_language), style = MaterialTheme.typography.labelMedium)
            DictationLanguage.entries.forEach { option ->
                FilterChip(
                    selected = dictation.language == option,
                    onClick = { dictation.language = option },
                    label = { Text(option.name) },
                    enabled = enabled,
                )
            }
        }
        if (dictation.unavailable) {
            Text(stringResource(R.string.preview_dictation_unavailable), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Opens the speech recognizer; false when the phone has none. */
private fun startDictation(language: DictationLanguage, launch: (Intent) -> Unit): Boolean = try {
    launch(dictationIntent(language))
    true
} catch (e: ActivityNotFoundException) {
    false
}

internal fun dictationIntent(language: DictationLanguage) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.tag)
    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
}
