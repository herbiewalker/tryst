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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tryst.R
import app.tryst.ui.cycle.CyclePersonChoice
import app.tryst.ui.cycle.CycleSettingsViewModel

/** Settings → Cycle tracking (CYC-1): optional, off by default, with its own data removal at the bottom. */
@Composable
fun CycleSettingsScreen(
    onBack: () -> Unit,
    onManageSymptoms: () -> Unit,
    viewModel: CycleSettingsViewModel = hiltViewModel(),
) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    SettingsPage(title = stringResource(R.string.settings_cycle), onBack = onBack) {
        SettingsToggleRow(
            title = stringResource(R.string.settings_cycle_enable),
            description = stringResource(R.string.settings_cycle_enable_desc),
            checked = enabled,
            onCheckedChange = { viewModel.setEnabled(it) },
        )
        if (enabled) CycleOptions(viewModel, onManageSymptoms)
        // Stays when tracking is off: turning it off keeps the data, so this is still how to remove it.
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        DeleteCycleData(viewModel)
    }
}

@Composable
private fun CycleOptions(viewModel: CycleSettingsViewModel, onManageSymptoms: () -> Unit) {
    val predictions by viewModel.predictions.collectAsStateWithLifecycle()
    val calendar by viewModel.calendar.collectAsStateWithLifecycle()
    val calendarOwners by viewModel.calendarOwners.collectAsStateWithLifecycle()
    val people by viewModel.people.collectAsStateWithLifecycle()
    var pickPeople by remember { mutableStateOf(false) }

    SettingsToggleRow(
        title = stringResource(R.string.settings_cycle_predictions),
        description = stringResource(R.string.settings_cycle_predictions_desc),
        checked = predictions,
        onCheckedChange = { viewModel.setPredictions(it) },
    )
    SettingsRow(
        icon = Icons.Filled.Category,
        title = stringResource(R.string.cycle_symptoms_title),
        description = stringResource(R.string.settings_cycle_symptoms_desc),
        onClick = onManageSymptoms,
    )
    SettingsToggleRow(
        title = stringResource(R.string.settings_cycle_calendar),
        description = stringResource(R.string.settings_cycle_calendar_desc),
        checked = calendar,
        onCheckedChange = { viewModel.setCalendar(it) },
    )
    if (calendar) {
        val you = stringResource(R.string.profile_you)
        val chosen = people.filter { it.key in calendarOwners }
        SettingsRow(
            icon = Icons.Filled.People,
            title = stringResource(R.string.settings_cycle_calendar_people),
            description = if (chosen.isEmpty()) {
                stringResource(R.string.settings_cycle_calendar_everyone)
            } else {
                chosen.joinToString { it.name ?: you }
            },
            onClick = { pickPeople = true },
        )
    }
    if (pickPeople) {
        CyclePeopleDialog(
            people = people,
            initial = calendarOwners,
            onDone = {
                viewModel.setCalendarOwners(it)
                pickPeople = false
            },
            onDismiss = { pickPeople = false },
        )
    }
}

@Composable
private fun DeleteCycleData(viewModel: CycleSettingsViewModel) {
    var confirm by remember { mutableStateOf(false) }
    SettingsRow(
        icon = Icons.Filled.DeleteForever,
        title = stringResource(R.string.settings_cycle_delete),
        description = stringResource(R.string.settings_cycle_delete_desc),
        tint = MaterialTheme.colorScheme.error,
        onClick = { confirm = true },
    )
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.settings_cycle_delete_confirm_title)) },
            text = { Text(stringResource(R.string.settings_cycle_delete_confirm_body)) },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteAll { confirm = false } }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** Whose periods the Trysts calendar shows (CYC-1, 0.7.2). Nobody ticked means everyone. */
@Composable
private fun CyclePeopleDialog(
    people: List<CyclePersonChoice>,
    initial: Set<String>,
    onDone: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var chosen by remember { mutableStateOf(initial.filter { key -> people.any { it.key == key } }.toSet()) }
    val you = stringResource(R.string.profile_you)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_cycle_calendar_people)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.settings_cycle_calendar_people_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                people.forEach { person ->
                    val checked = person.key in chosen
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = checked, role = Role.Checkbox) {
                                chosen = if (it) chosen + person.key else chosen - person.key
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Text(person.name ?: you, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(chosen) }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
