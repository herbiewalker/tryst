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

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.tryst.R

/** Settings → Photos and Insights layout: how those two tabs arrange what they show. */
@Composable
fun LayoutSettingsScreen(onBack: () -> Unit, onPhotosLayout: () -> Unit, onInsightsLayout: () -> Unit) {
    SettingsPage(title = stringResource(R.string.settings_layout), onBack = onBack) {
        SettingsRow(
            icon = Icons.Filled.GridView,
            title = stringResource(R.string.settings_customize_gallery),
            description = stringResource(R.string.settings_gallery_desc),
            onClick = onPhotosLayout,
        )
        SettingsRow(
            icon = Icons.Filled.Tune,
            title = stringResource(R.string.settings_insights_layout),
            description = stringResource(R.string.settings_insights_desc),
            onClick = onInsightsLayout,
        )
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
