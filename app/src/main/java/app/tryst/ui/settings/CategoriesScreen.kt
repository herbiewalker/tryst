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
import androidx.compose.material.icons.filled.Category
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.tryst.R

// Alphabetical by label (the app is English-only, D-62): a list of equals that you scan for a name.
private val CATEGORY_ROWS = listOf(
    R.string.settings_manage_acts to CatalogCategory.ACTS,
    R.string.settings_manage_ejaculation to CatalogCategory.EJACULATION,
    R.string.settings_manage_kinks to CatalogCategory.KINKS,
    R.string.settings_manage_occasions to CatalogCategory.OCCASIONS,
    R.string.settings_manage_orgasm_types to CatalogCategory.ORGASM_TYPES,
    R.string.settings_manage_orientations to CatalogCategory.ORIENTATIONS,
    R.string.settings_manage_positions to CatalogCategory.POSITIONS,
    R.string.settings_manage_toys to CatalogCategory.TOYS,
)

/** Settings → Categories: the user's own lists, one row each. */
@Composable
fun CategoriesScreen(onBack: () -> Unit, onManageCategory: (String) -> Unit) {
    SettingsPage(title = stringResource(R.string.settings_categories), onBack = onBack) {
        Text(
            stringResource(R.string.settings_categories_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        for ((label, category) in CATEGORY_ROWS) {
            SettingsRow(icon = Icons.Filled.Category, title = stringResource(label), onClick = { onManageCategory(category) })
        }
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
