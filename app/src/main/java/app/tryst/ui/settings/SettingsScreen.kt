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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.tryst.R
import app.tryst.ui.common.LockAction
import app.tryst.ui.common.adaptiveContentWidth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenAbout: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onOpenGeneral: () -> Unit = {},
    onOpenLayout: () -> Unit = {},
    onOpenReset: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenCategories: () -> Unit = {},
    onOpenCycle: () -> Unit = {},
    onOpenBackup: () -> Unit = {},
) {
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SettingsRow(
                icon = Icons.Filled.Person,
                title = stringResource(R.string.settings_profile),
                description = stringResource(R.string.settings_profile_desc),
                onClick = onOpenProfile,
            )
            SettingsRow(
                icon = Icons.Filled.Security,
                title = stringResource(R.string.settings_security),
                description = stringResource(R.string.settings_security_desc),
                onClick = onOpenSecurity,
            )
            SettingsRow(
                icon = Icons.Filled.Palette,
                title = stringResource(R.string.settings_appearance),
                description = stringResource(R.string.settings_appearance_desc),
                onClick = onOpenGeneral,
            )
            SettingsRow(
                icon = Icons.Filled.GridView,
                title = stringResource(R.string.settings_layout),
                description = stringResource(R.string.settings_layout_desc),
                onClick = onOpenLayout,
            )
            SettingsRow(
                icon = Icons.Filled.Category,
                title = stringResource(R.string.settings_categories),
                description = stringResource(R.string.settings_categories_row_desc),
                onClick = onOpenCategories,
            )
            SettingsRow(
                icon = Icons.Filled.CalendarMonth,
                title = stringResource(R.string.settings_cycle),
                description = stringResource(R.string.settings_cycle_row_desc),
                onClick = onOpenCycle,
            )
            SettingsRow(
                icon = Icons.Filled.FileUpload,
                title = stringResource(R.string.settings_backup),
                description = stringResource(R.string.settings_backup_row_desc),
                onClick = onOpenBackup,
            )
            SettingsRow(
                icon = Icons.Filled.Info,
                title = stringResource(R.string.settings_about),
                description = stringResource(R.string.settings_about_row_desc),
                onClick = onOpenAbout,
            )

            // Set apart, last and in red, so it is hard to hit by accident.
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            SettingsRow(
                icon = Icons.Filled.DeleteForever,
                title = stringResource(R.string.settings_delete_all),
                description = stringResource(R.string.settings_delete_all_desc),
                tint = MaterialTheme.colorScheme.error,
                onClick = onOpenReset,
            )
        }
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
