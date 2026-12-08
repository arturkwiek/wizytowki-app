package com.wizytowki.ui.preview

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wizytowki.R
import com.wizytowki.ocr.CardOcr
import com.wizytowki.ocr.Language
import com.wizytowki.ocr.OcrBlock
import com.wizytowki.ocr.OcrPage
import com.wizytowki.ui.theme.MainButtonShape
import com.wizytowki.ui.theme.OutlinedButton
import com.wizytowki.ui.theme.TextButton
import com.wizytowki.ui.theme.WizytowkiTheme
import com.wizytowki.ui.theme.asHeading

private val SAVED = setOf(SaveState.SAVED, SaveState.SAVED_COMPANY, SaveState.UPDATED, SaveState.UNDO_FAILED)

/**
 * Screen 4 "Podgląd" (REQUIREMENTS 8a; look: docs/UI_REDESIGN.md, section 4): thumbnails of the
 * scanned sides, the recognized contact as an editable form (WF-20) and saving with duplicate
 * check (#98) from a fixed bottom bar with dictation. The raw OCR text of both sides with fragment
 * languages stays below for reference. [onScanNext] appears after saving.
 */
@Composable
fun PreviewScreen(viewModel: PreviewViewModel, onScanNext: () -> Unit, onCancel: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val ready = state as? PreviewUiState.Ready
    val dictation = rememberDictation(viewModel::addDictation)
    val events by viewModel.events.collectAsState()
    Column(Modifier.fillMaxSize()) {
        TopBar(onCancel, ready?.let { languagesOf(it.ocr) }.orEmpty())
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val s = state) {
                PreviewUiState.Analyzing -> {
                    Text(stringResource(R.string.preview_analyzing))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                PreviewUiState.NoScan -> {
                    Text(stringResource(R.string.preview_no_scan))
                    ScanNextButton(onScanNext)
                }
                PreviewUiState.Failed -> {
                    Text(stringResource(R.string.preview_ocr_failed))
                    Button(onClick = viewModel::retry, shape = MainButtonShape, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.action_retry))
                    }
                    ScanNextButton(onScanNext)
                }
                is PreviewUiState.Ready -> {
                    CardThumbnails(s.photos)
                    Text(
                        stringResource(R.string.preview_ocr_time, s.ocr.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = WizytowkiTheme.colors.muted,
                    )
                    val review = s.review
                    if (review != null) {
                        DuplicateReviewSection(review, s.save, viewModel)
                    } else {
                        ContactForm(s.draft, s.card, s.lowConfidence, s.editable, viewModel::edit)
                        CommentSection(
                            s.draft.comment,
                            s.editable,
                            viewModel::editComment,
                            viewModel::addDictation,
                            dictation = dictation,
                            showMicrophone = false,
                        )
                        MeetingSection(
                            event = events.firstOrNull { it.id == s.eventId },
                            events = events,
                            location = s.location,
                            enabled = s.editable,
                            onChooseEvent = viewModel::chooseEvent,
                            onCreateEvent = viewModel::createEvent,
                            onLocation = viewModel::setLocation,
                        )
                    }
                    SideText(R.string.preview_side_front, s.ocr.front)
                    s.ocr.back?.let { SideText(R.string.preview_side_back, it) }
                }
            }
        }
        if (ready != null && ready.review == null) {
            BottomBar(ready, dictation, viewModel::save, viewModel::undo, onScanNext)
        }
    }
}

/** Languages found on the card, e.g. "PL + EN" (WF-11). */
private fun languagesOf(ocr: CardOcr): String {
    val found = listOfNotNull(ocr.front, ocr.back).flatMap { page -> page.blocks.mapNotNull { it.language?.language } }.toSet()
    return listOf(Language.PL, Language.EN).filter { it in found }.joinToString(" + ") { it.name }
}

@Composable
private fun TopBar(onCancel: () -> Unit, languages: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp)) {
        IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel))
        }
        Text(
            stringResource(R.string.preview_new_contact),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).padding(start = 4.dp).asHeading(),
        )
        if (languages.isNotEmpty()) {
            val description = stringResource(R.string.preview_languages, languages)
            Text(
                languages,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = WizytowkiTheme.colors.link,
                modifier = Modifier
                    .semantics { contentDescription = description }
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

/**
 * Fixed bottom bar: before saving the microphone for the comment and the wide save button
 * ("Zapisz firmę" for a card without a person, #126); after saving the result with "Undo"
 * (UI-02, #25) and the next scan (owner's request, #98).
 */
@Composable
private fun BottomBar(
    ready: PreviewUiState.Ready,
    dictation: Dictation,
    onSave: () -> Unit,
    onUndo: () -> Unit,
    onScanNext: () -> Unit,
) {
    val extra = WizytowkiTheme.colors
    Column(Modifier.fillMaxWidth().background(extra.bottomBar)) {
        HorizontalDivider(color = extra.bottomBarLine)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val save = ready.save
            when (save) {
                in SAVED -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(
                                when (save) {
                                    SaveState.SAVED -> R.string.saved_successfully
                                    SaveState.SAVED_COMPANY -> R.string.preview_company_saved
                                    SaveState.UPDATED -> R.string.duplicate_updated
                                    else -> R.string.preview_undo_failed
                                },
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (save == SaveState.UNDO_FAILED) MaterialTheme.colorScheme.error else extra.link,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.action_undo)) }
                    }
                    ScanNextButton(onScanNext)
                }
                SaveState.SAVING -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 26.dp))
                else -> {
                    if (save == SaveState.FAILED) {
                        Text(stringResource(R.string.preview_save_failed), color = MaterialTheme.colorScheme.error)
                    }
                    // A card without a person is saved as the company only (#126); add a name to save a contact.
                    if (ready.draft.isCompanyOnly) {
                        Text(stringResource(R.string.preview_company_only), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (dictation.unavailable) {
                        Text(
                            stringResource(R.string.preview_dictation_unavailable),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(
                            onClick = dictation::start,
                            enabled = ready.editable,
                            shape = MainButtonShape,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = extra.link,
                            ),
                            modifier = Modifier.size(56.dp),
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = stringResource(R.string.preview_dictate))
                        }
                        Button(
                            onClick = onSave,
                            shape = MainButtonShape,
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                        ) {
                            Text(
                                stringResource(if (ready.draft.isCompanyOnly) R.string.preview_save_company else R.string.preview_save_contact),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanNextButton(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text(stringResource(R.string.preview_scan_next))
    }
}

/** Raw OCR text of one side with fragment languages (WF-10, WF-11). */
@Composable
private fun SideText(@StringRes label: Int, page: OcrPage) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            if (page.isEmpty) {
                Text(stringResource(R.string.preview_no_text), style = MaterialTheme.typography.bodyMedium)
            } else {
                page.blocks.filter { it.text.isNotBlank() }.forEach { block -> Fragment(block) }
            }
        }
    }
}

/** One OCR fragment with its detected language (WF-11); neutral or unknown fragments carry no tag. */
@Composable
private fun Fragment(block: OcrBlock) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (block.language?.language) {
            Language.PL -> LanguageTag("PL")
            Language.EN -> LanguageTag("EN")
            else -> Unit
        }
        SelectionContainer { Text(block.text, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun LanguageTag(code: String) {
    Text(code, style = MaterialTheme.typography.labelLarge, color = WizytowkiTheme.colors.link)
}
