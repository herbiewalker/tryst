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
package app.tryst.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import app.tryst.R
import app.tryst.core.session.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Holds nothing but the way to lock, so a top bar can offer "Lock now" without pulling in a screen's own state. */
@HiltViewModel
class LockActionViewModel @Inject constructor(private val session: SessionManager) : ViewModel() {
    fun lock() = session.lock()
}

/**
 * The lock button for the top bar of every main tab (RV-I3). One tap locks at once, with a tick so you feel it
 * happen. Goes last in a bar's actions.
 */
@Composable
fun LockAction(viewModel: LockActionViewModel = hiltViewModel()) {
    val haptics = rememberHaptics()
    val label = stringResource(R.string.settings_lock_now)
    TooltipIconButton(label = label, onClick = {
        haptics.tick()
        viewModel.lock()
    }) {
        Icon(Icons.Filled.Lock, contentDescription = label)
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
