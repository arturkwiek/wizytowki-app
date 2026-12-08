package com.wizytowki.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.wizytowki.BuildConfig
import com.wizytowki.R
import com.wizytowki.ui.contact.ExportButton
import com.wizytowki.ui.contact.ExportStatus
import com.wizytowki.ui.contact.ExportViewModel
import com.wizytowki.ui.contact.TopBar
import com.wizytowki.ui.theme.SectionHeader
import com.wizytowki.ui.theme.WizytowkiTheme

/**
 * Settings (REQUIREMENTS 8a, screen 9): the export of all contacts (#122), moved here from the
 * list's top bar, where an icon alone was not clear (owner's feedback, 2026-11-28), and the
 * encrypted backup (#146) and the permissions (#35).
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    exportViewModel: ExportViewModel = hiltViewModel(),
    backupViewModel: BackupViewModel = hiltViewModel(),
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TopBar(stringResource(R.string.nav_settings), onBack)
        SectionHeader(stringResource(R.string.settings_section_data), Modifier.padding(top = 4.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.export_action), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.settings_export_info),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ExportButton(exportViewModel)
                ExportStatus(exportViewModel)
            }
        }
        // Encrypted backup of everything, and restoring it (#146).
        BackupSection(backupViewModel)
        // What the app may use and why (WNF-04, #35).
        SectionHeader(stringResource(R.string.settings_section_permissions), Modifier.padding(top = 4.dp))
        PermissionsSection()
        Text(
            stringResource(R.string.home_build_info, BuildConfig.VERSION_NAME, BuildConfig.GIT_COMMIT),
            style = MaterialTheme.typography.bodySmall,
            color = WizytowkiTheme.colors.muted,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
