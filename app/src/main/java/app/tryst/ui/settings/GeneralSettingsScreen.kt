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
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tryst.R
import app.tryst.core.prefs.ThemeMode
import app.tryst.core.prefs.WeekStart
import app.tryst.ui.common.SingleSelectChips

/** Settings → Appearance and general: how Tryst looks and how the Trysts tab behaves. */
@Composable
fun GeneralSettingsScreen(onBack: () -> Unit) {
    SettingsPage(title = stringResource(R.string.settings_appearance), onBack = onBack) {
        Appearance()
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        General()
    }
}

@Composable
private fun Appearance(viewModel: AppearanceViewModel = hiltViewModel()) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by viewModel.dynamicColor.collectAsStateWithLifecycle()
    val system = stringResource(R.string.settings_theme_system)
    val light = stringResource(R.string.settings_theme_light)
    val dark = stringResource(R.string.settings_theme_dark)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.bodyLarge)
        SingleSelectChips(
            options = ThemeMode.entries,
            selected = themeMode,
            label = {
                when (it) {
                    ThemeMode.SYSTEM -> system
                    ThemeMode.LIGHT -> light
                    ThemeMode.DARK -> dark
                }
            },
            onSelect = { viewModel.setThemeMode(it) },
        )
    }
    SettingsToggleRow(
        title = stringResource(R.string.settings_material_you),
        description = stringResource(R.string.settings_material_you_desc),
        checked = dynamicColor,
        onCheckedChange = { viewModel.setDynamicColor(it) },
    )
}

@Composable
private fun General(viewModel: GeneralSettingsViewModel = hiltViewModel()) {
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsStateWithLifecycle()
    val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
    val defaultToCalendar by viewModel.defaultToCalendar.collectAsStateWithLifecycle()
    val sunday = stringResource(R.string.settings_week_start_sunday)
    val monday = stringResource(R.string.settings_week_start_monday)
    SettingsToggleRow(
        title = stringResource(R.string.settings_haptics),
        checked = hapticsEnabled,
        onCheckedChange = { viewModel.setHapticsEnabled(it) },
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.settings_week_start), style = MaterialTheme.typography.bodyLarge)
        SingleSelectChips(
            options = WeekStart.entries,
            selected = weekStart,
            label = {
                when (it) {
                    WeekStart.SUNDAY -> sunday
                    WeekStart.MONDAY -> monday
                }
            },
            onSelect = { viewModel.setWeekStart(it) },
        )
    }
    SettingsToggleRow(
        title = stringResource(R.string.settings_default_calendar),
        checked = defaultToCalendar,
        onCheckedChange = { viewModel.setDefaultToCalendar(it) },
    )
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
