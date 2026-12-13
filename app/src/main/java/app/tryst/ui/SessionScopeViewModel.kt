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
package app.tryst.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import app.tryst.core.session.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Holds the ViewModels of the current unlocked session (RV-R3). It lives in the activity, so rotating keeps drafts
 * and the back stack, and it empties its store when the session closes, so no screen state or decrypted thumbnail
 * survives a lock.
 *
 * It waits for [SessionManager.closedSessions] rather than the lock state: that only moves once the database is
 * closed, so a save the lock is waiting for is not cancelled. It clears from here, not from the UI, because the UI
 * does not recompose while the app is in the background, which is when most locks happen.
 */
@HiltViewModel
class SessionScopeViewModel @Inject constructor(session: SessionManager) : ViewModel() {
    val store = ViewModelStore()

    init {
        viewModelScope.launch { session.closedSessions.drop(1).collect { store.clear() } }
    }

    override fun onCleared() = store.clear()
}

/** The session's store, building ViewModels with the activity's (Hilt) factory. */
private class SessionStoreOwner(
    override val viewModelStore: ViewModelStore,
    private val activity: ComponentActivity,
) : ViewModelStoreOwner,
    HasDefaultViewModelProviderFactory {
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory
        get() = activity.defaultViewModelProviderFactory
    override val defaultViewModelCreationExtras: CreationExtras
        get() = activity.defaultViewModelCreationExtras
}

/** Gives every ViewModel created by [content], navigation destinations included, the lifetime of this session. */
@Composable
fun SessionScope(holder: SessionScopeViewModel = hiltViewModel(), content: @Composable () -> Unit) {
    val activity = LocalContext.current as ComponentActivity
    val owner = remember(holder, activity) { SessionStoreOwner(holder.store, activity) }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
