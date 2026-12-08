package com.wizytowki.ui.preview

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.wizytowki.R
import com.wizytowki.domain.ContactComparison
import com.wizytowki.domain.ContactDraft
import com.wizytowki.domain.ContactField
import com.wizytowki.domain.MergedCard
import com.wizytowki.ui.theme.SectionHeader
import com.wizytowki.ui.theme.TextButton
import com.wizytowki.ui.theme.WizytowkiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The recognized contact as an editable form (WF-20): every field can be corrected before saving,
 * uncertain values are marked with an icon and text (WF-22, UI-06) and a different value read on
 * the other side is shown under the field (WF-15). Look of docs/UI_REDESIGN.md, section 4: sections
 * "Osoba" and "Firma i kontakt", first and last name in one row, and position, department and
 * address as one field with a PL · EN switch, so both language versions stay available (WF-21).
 */
@Composable
fun ContactForm(
    draft: ContactDraft,
    card: MergedCard,
    lowConfidence: Set<ContactField>,
    enabled: Boolean,
    onEdit: (ContactField, List<String>) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(stringResource(R.string.preview_section_person), Modifier.padding(top = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(ContactField.FIRST_NAME, ContactField.LAST_NAME).forEach { field ->
                SingleField(field, draft, field in lowConfidence, enabled, onEdit, Modifier.weight(1f))
            }
        }
        ConflictNote(ContactField.FIRST_NAME, draft, card)
        ConflictNote(ContactField.LAST_NAME, draft, card)
        BilingualField(ContactField.POSITION_PL, ContactField.POSITION_EN, draft, card, lowConfidence, enabled, onEdit)
        BilingualField(ContactField.DEPARTMENT_PL, ContactField.DEPARTMENT_EN, draft, card, lowConfidence, enabled, onEdit)

        SectionHeader(stringResource(R.string.preview_section_company), Modifier.padding(top = 8.dp))
        SingleField(ContactField.COMPANY, draft, ContactField.COMPANY in lowConfidence, enabled, onEdit)
        ConflictNote(ContactField.COMPANY, draft, card)
        listOf(ContactField.PHONES, ContactField.EMAILS, ContactField.WEBSITES, ContactField.SOCIAL).forEach { field ->
            MultiField(field, ContactComparison.values(draft, field), field in lowConfidence, enabled) { onEdit(field, it) }
            ConflictNote(field, draft, card)
        }
        BilingualField(ContactField.ADDRESS_PL, ContactField.ADDRESS_EN, draft, card, lowConfidence, enabled, onEdit)
        SingleField(ContactField.NIP, draft, ContactField.NIP in lowConfidence, enabled, onEdit)
        ConflictNote(ContactField.NIP, draft, card)
    }
}

@Composable
private fun SingleField(
    field: ContactField,
    draft: ContactDraft,
    low: Boolean,
    enabled: Boolean,
    onEdit: (ContactField, List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    FormField(
        value = ContactComparison.values(draft, field).firstOrNull().orEmpty(),
        onChange = { onEdit(field, listOf(it)) },
        label = fieldName(field),
        low = low,
        enabled = enabled,
        field = field,
        modifier = modifier,
    )
}

/**
 * One field for the Polish and English version (position, department, address): the switch in
 * the field chooses which one is shown and edited. It starts on the version that has a value.
 */
@Composable
private fun BilingualField(
    pl: ContactField,
    en: ContactField,
    draft: ContactDraft,
    card: MergedCard,
    lowConfidence: Set<ContactField>,
    enabled: Boolean,
    onEdit: (ContactField, List<String>) -> Unit,
) {
    val plValue = ContactComparison.values(draft, pl).firstOrNull().orEmpty()
    val enValue = ContactComparison.values(draft, en).firstOrNull().orEmpty()
    var english by rememberSaveable(pl) { mutableStateOf(plValue.isBlank() && enValue.isNotBlank()) }
    val field = if (english) en else pl
    FormField(
        value = if (english) enValue else plValue,
        onChange = { onEdit(field, listOf(it)) },
        label = fieldName(field),
        low = field in lowConfidence,
        enabled = enabled,
        field = field,
        trailing = {
            LanguageSwitch(
                english = english,
                warnPl = pl in lowConfidence,
                warnEn = en in lowConfidence,
                onSelect = { english = it },
            )
        },
    )
    ConflictNote(pl, draft, card)
    ConflictNote(en, draft, card)
}

/** PL · EN segments inside a field; a language whose value needs checking is written in amber. */
@Composable
private fun LanguageSwitch(english: Boolean, warnPl: Boolean, warnEn: Boolean, onSelect: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.padding(end = 6.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LanguageSegment("PL", stringResource(R.string.preview_language_pl), !english, warnPl) { onSelect(false) }
        LanguageSegment("EN", stringResource(R.string.preview_language_en), english, warnEn) { onSelect(true) }
    }
}

@Composable
private fun LanguageSegment(code: String, description: String, selected: Boolean, warn: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            code,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelMedium,
            color = when {
                selected -> MaterialTheme.colorScheme.onPrimary
                warn -> WizytowkiTheme.colors.warningOutline
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/** One text field per value, plus "Add" for another phone, e-mail, website or profile. */
@Composable
private fun MultiField(field: ContactField, values: List<String>, low: Boolean, enabled: Boolean, onChange: (List<String>) -> Unit) {
    val shown = values.ifEmpty { listOf("") }
    shown.forEachIndexed { i, value ->
        FormField(
            value = value,
            onChange = { new -> onChange(shown.toMutableList().also { it[i] = new }) },
            label = fieldName(field),
            low = low && i == 0,
            enabled = enabled,
            field = field,
        )
    }
    if (enabled && shown.last().isNotBlank()) {
        TextButton(onClick = { onChange(shown + "") }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.preview_add_value, fieldLabel(field)))
        }
    }
}

/**
 * A filled field (docs/UI_REDESIGN.md, section 4): label above the value on a dark tile; a value
 * to check has an amber tile and outline and the note "Sprawdź" with an icon.
 */
@Composable
private fun FormField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    low: Boolean,
    enabled: Boolean,
    field: ContactField,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val shape = MaterialTheme.shapes.small
    // An empty company name to check (#144): ask for it in the field.
    val hint = if (low && value.isBlank() && field == ContactField.COMPANY) stringResource(R.string.preview_company_name_hint) else null
    TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = hint?.let { { Text(it) } },
        enabled = enabled,
        singleLine = field !in MULTILINE,
        supportingText = if (low) { { LowConfidenceNote() } } else null,
        keyboardOptions = keyboard(field),
        trailingIcon = trailing,
        shape = shape,
        colors = formFieldColors(low),
        modifier = modifier.fillMaxWidth().let { if (low) it.border(1.dp, WizytowkiTheme.colors.warningOutline, shape) else it },
    )
}

/** Colours of the preview's filled fields; without the underline, the tile shows the field. */
@Composable
internal fun formFieldColors(low: Boolean): TextFieldColors {
    val extra = WizytowkiTheme.colors
    val container = if (low) extra.warningContainer else MaterialTheme.colorScheme.surfaceContainer
    return TextFieldDefaults.colors(
        focusedContainerColor = container,
        unfocusedContainerColor = container,
        disabledContainerColor = container,
        errorContainerColor = container,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        focusedLabelColor = if (low) extra.warningOutline else extra.link,
        unfocusedLabelColor = if (low) extra.warningOutline else MaterialTheme.colorScheme.onSurfaceVariant,
        cursorColor = extra.link,
    )
}

/** A different value read on the other side of the card (WF-15). */
@Composable
private fun ConflictNote(field: ContactField, draft: ContactDraft, card: MergedCard) {
    val values = ContactComparison.values(draft, field)
    val others = card.all(field.type)
        .filter { it.conflict && it.value in values }
        .flatMap { merged -> merged.alternatives.filter { it.side !in merged.sides }.map { it.value } }
        .distinct()
    if (others.isNotEmpty()) {
        Text(
            stringResource(R.string.preview_conflict, others.joinToString(" / ")),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** Low-confidence mark (WF-22): icon and text, not color alone (UI-06). */
@Composable
internal fun LowConfidenceNote() {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = WizytowkiTheme.colors.warningOutline, modifier = Modifier.size(16.dp))
        Text(
            stringResource(R.string.preview_low_confidence),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = WizytowkiTheme.colors.warningOutline,
        )
    }
}

private val MULTILINE = setOf(ContactField.ADDRESS_PL, ContactField.ADDRESS_EN)

private fun keyboard(field: ContactField) = when (field) {
    ContactField.PHONES -> KeyboardOptions(keyboardType = KeyboardType.Phone)
    ContactField.EMAILS -> KeyboardOptions(keyboardType = KeyboardType.Email)
    ContactField.WEBSITES, ContactField.SOCIAL -> KeyboardOptions(keyboardType = KeyboardType.Uri)
    ContactField.NIP -> KeyboardOptions(keyboardType = KeyboardType.Number)
    else -> KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
}

/** Thumbnails of the scanned sides (WF-20), decoded small off the main thread. */
@Composable
fun CardThumbnails(photos: List<String>) {
    if (photos.isEmpty()) return
    // Tapping a thumbnail shows the photo on the full screen (#118).
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    opened?.let { PhotoViewer(it) { opened = null } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        photos.forEachIndexed { i, uri ->
            val bitmap by produceState<Bitmap?>(null, uri) { value = withContext(Dispatchers.IO) { decodeThumbnail(uri) } }
            Card(
                onClick = { opened = uri },
                modifier = Modifier.weight(1f).height(120.dp),
            ) {
                bitmap?.let {
                    Image(
                        it.asImageBitmap(),
                        contentDescription = stringResource(if (i == 0) R.string.preview_side_front else R.string.preview_side_back),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                    )
                }
            }
        }
    }
}

internal fun decodeThumbnail(uri: String, target: Int = 480): Bitmap? = runCatching {
    val path = Uri.parse(uri).path ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()
