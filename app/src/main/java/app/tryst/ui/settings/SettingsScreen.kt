// SPDX-License-Identifier: GPL-3.0-or-later
// ╭──────────────────────────────────────────────────────────────────╮
// │  ┌●───●───●───●───●───●───●───●───●───●───●───●───●───●───●───┐  │
// │  │                                                            │  │
// │  ●   ██╗  ██╗    ██╗    ██╗                                   ●  │
// │  │   ██║  ██║    ██║    ██║           herbiewalker            │  │
// │  │   ███████║    ██║ █╗ ██║──●──●──●──┐                       │  │
// │  │   ██╔══██║    ██║███╗██║           │                       │  │
// │  ●   ██║  ██║    ╚███╔███╔╝           ●───⏣  code · tools     ●  │
// │  │   ╚═╝  ╚═╝     ╚══╝╚══╝                    homelab         │  │
// │  │                                                            │  │
// │  └●───●───●───●───●───●───●───●───●───●───●───●───●───●───●───┘  │
// ╰──────────────────────────────────────────────────────────────────╯
package app.tryst.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tryst.R
import app.tryst.ui.common.LockAction
import app.tryst.ui.common.adaptiveContentWidth
import java.time.LocalDate

// Tells the keyboard this is a secret: no suggestions, no autocorrect, nothing learned.
private val PASSWORD_KEYBOARD = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenAbout: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onOpenGeneral: () -> Unit = {},
    onOpenLayout: () -> Unit = {},
    onOpenReset: () -> Unit = {},
    onOpenWhatsNew: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenCategories: () -> Unit = {},
    onOpenCsvImport: () -> Unit = {},
    onOpenCycle: () -> Unit = {},
) {
    val backupViewModel: BackupViewModel = hiltViewModel()
    var showExportPw by remember { mutableStateOf(false) }
    var showImportPw by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf("") }
    var pendingExportIncludeSettings by remember { mutableStateOf(true) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCheckUri by remember { mutableStateOf<Uri?>(null) }
    val createBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        uri?.let { backupViewModel.export(it, pendingExportPassword, pendingExportIncludeSettings) }
        pendingExportPassword = ""
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            showImportPw = true
        }
    }
    val openBackupToCheck = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingCheckUri = uri
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.settings_title)) }, actions = { LockAction() }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // Cap + centre on wide windows so settings rows don't stretch (Pass 5); no-op on phones.
                .wrapContentWidth()
                .adaptiveContentWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ─── You ──────────────────────────────────────────────────────────────
            Text(stringResource(R.string.settings_you), style = MaterialTheme.typography.titleMedium)
            SettingsRow(
                icon = Icons.Filled.Person,
                title = stringResource(R.string.settings_profile),
                description = stringResource(R.string.settings_profile_desc),
                onClick = onOpenProfile,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            SettingsRow(
                icon = Icons.Filled.Security,
                title = stringResource(R.string.settings_security),
                description = stringResource(R.string.settings_security_desc),
                onClick = onOpenSecurity,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            SettingsRow(
                icon = Icons.Filled.Palette,
                title = stringResource(R.string.settings_appearance),
                description = stringResource(R.string.settings_appearance_desc),
                onClick = onOpenGeneral,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            SettingsRow(
                icon = Icons.Filled.GridView,
                title = stringResource(R.string.settings_layout),
                description = stringResource(R.string.settings_layout_desc),
                onClick = onOpenLayout,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            SettingsRow(
                icon = Icons.Filled.Category,
                title = stringResource(R.string.settings_categories),
                description = stringResource(R.string.settings_categories_row_desc),
                onClick = onOpenCategories,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            SettingsRow(
                icon = Icons.Filled.CalendarMonth,
                title = stringResource(R.string.settings_cycle),
                description = stringResource(R.string.settings_cycle_row_desc),
                onClick = onOpenCycle,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            Text(stringResource(R.string.settings_backup), style = MaterialTheme.typography.titleMedium)
            val lastBackupAt by backupViewModel.lastBackupAt.collectAsStateWithLifecycle()
            Text(
                text = lastBackupAt?.let {
                    stringResource(
                        R.string.settings_last_backup,
                        android.text.format.DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), android.text.format.DateUtils.DAY_IN_MILLIS).toString(),
                    )
                } ?: stringResource(R.string.settings_last_backup_never),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SettingsRow(
                icon = Icons.Filled.FileUpload,
                title = stringResource(R.string.settings_export),
                enabled = !backupViewModel.busy,
                onClick = { showExportPw = true },
            )
            SettingsRow(
                icon = Icons.Filled.FileDownload,
                title = stringResource(R.string.settings_import),
                description = stringResource(R.string.settings_backup_desc),
                enabled = !backupViewModel.busy,
                onClick = {
                    backupViewModel.suppressAutoLock()
                    openBackup.launch(arrayOf("*/*"))
                },
            )
            SettingsRow(
                icon = Icons.Filled.FactCheck,
                title = stringResource(R.string.settings_check_backup),
                description = stringResource(R.string.settings_check_backup_desc),
                enabled = !backupViewModel.busy,
                onClick = {
                    backupViewModel.suppressAutoLock()
                    openBackupToCheck.launch(arrayOf("*/*"))
                },
            )
            backupViewModel.progress?.let { BackupProgressDialog(run = backupViewModel.running, progress = it) }
            backupViewModel.preview?.let {
                RestorePreviewDialog(preview = it, onRestore = backupViewModel::confirmRestore, onCancel = backupViewModel::cancelRestore)
            }
            backupViewModel.outcome?.let { BackupOutcomeDialog(outcome = it, onDismiss = backupViewModel::dismissOutcome) }
            SettingsRow(
                icon = Icons.Filled.TableChart,
                title = stringResource(R.string.settings_import_csv),
                description = stringResource(R.string.settings_csv_desc),
                onClick = onOpenCsvImport,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            Text(stringResource(R.string.settings_danger_zone), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
            SettingsRow(
                icon = Icons.Filled.DeleteForever,
                title = stringResource(R.string.settings_delete_all),
                description = stringResource(R.string.settings_delete_all_desc),
                tint = MaterialTheme.colorScheme.error,
                onClick = onOpenReset,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            Text(stringResource(R.string.settings_about), style = MaterialTheme.typography.titleMedium)
            SettingsRow(
                icon = Icons.Filled.NewReleases,
                title = stringResource(R.string.settings_whats_new),
                description = stringResource(R.string.settings_whats_new_desc),
                onClick = onOpenWhatsNew,
            )
            SettingsRow(
                icon = Icons.Filled.Info,
                title = stringResource(R.string.settings_about_button),
                description = stringResource(R.string.settings_about_desc),
                onClick = onOpenAbout,
            )
        }
    }

    if (showExportPw) {
        BackupPasswordDialog(
            title = stringResource(R.string.settings_backup_pw_set_title),
            requireConfirm = true,
            includeSettingsInitial = true,
            onConfirm = { pw, _, includeSettings ->
                showExportPw = false
                pendingExportPassword = pw
                pendingExportIncludeSettings = includeSettings
                backupViewModel.suppressAutoLock()
                createBackup.launch("tryst-backup-${LocalDate.now()}.tryst")
            },
            onDismiss = { showExportPw = false },
        )
    }

    pendingCheckUri?.let { uri ->
        BackupPasswordDialog(
            title = stringResource(R.string.settings_backup_pw_enter_title),
            requireConfirm = false,
            onConfirm = { pw, _, _ ->
                pendingCheckUri = null
                backupViewModel.check(uri, pw)
            },
            onDismiss = { pendingCheckUri = null },
        )
    }

    if (showImportPw) {
        BackupPasswordDialog(
            title = stringResource(R.string.settings_backup_pw_enter_title),
            requireConfirm = false,
            wipeFirstInitial = true,
            onConfirm = { pw, wipeFirst, _ ->
                showImportPw = false
                pendingImportUri?.let { backupViewModel.prepareRestore(it, pw, wipeFirst) }
                pendingImportUri = null
            },
            onDismiss = {
                showImportPw = false
                pendingImportUri = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupPasswordDialog(
    title: String,
    requireConfirm: Boolean,
    onConfirm: (password: String, wipeFirst: Boolean, includeSettings: Boolean) -> Unit,
    onDismiss: () -> Unit,
    // Non-null on the import path (Bundle-E Q1): renders a wipe-first checkbox above the password
    // field so users can pick "replace" (default) vs "merge on top" semantics.
    wipeFirstInitial: Boolean? = null,
    // Non-null on the export path (QOL-5): renders an "include my settings" checkbox.
    includeSettingsInitial: Boolean? = null,
) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var wipeFirst by remember { mutableStateOf(wipeFirstInitial ?: false) }
    var includeSettings by remember { mutableStateOf(includeSettingsInitial ?: true) }
    val mismatch = requireConfirm && confirm.isNotEmpty() && password != confirm
    val valid = password.length >= 6 && (!requireConfirm || password == confirm)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (wipeFirstInitial != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = wipeFirst, role = Role.Switch, onValueChange = { wipeFirst = it }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Switch(checked = wipeFirst, onCheckedChange = null)
                        Text(
                            stringResource(R.string.settings_backup_wipe_first),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    Text(
                        stringResource(R.string.settings_backup_wipe_first_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (includeSettingsInitial != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = includeSettings, role = Role.Switch, onValueChange = { includeSettings = it }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Switch(checked = includeSettings, onCheckedChange = null)
                        Text(
                            stringResource(R.string.settings_backup_include_settings),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    Text(
                        stringResource(R.string.settings_backup_include_settings_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.settings_password_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = PASSWORD_KEYBOARD,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (requireConfirm) {
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        label = { Text(stringResource(R.string.settings_confirm_password_label)) },
                        singleLine = true,
                        isError = mismatch,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = PASSWORD_KEYBOARD,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        stringResource(if (mismatch) R.string.settings_password_mismatch else R.string.settings_password_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (mismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(password, wipeFirst, includeSettings) }, enabled = valid) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
