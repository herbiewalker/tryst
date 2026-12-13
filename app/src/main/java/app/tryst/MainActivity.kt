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
package app.tryst

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import app.tryst.core.prefs.GeneralPreferences
import app.tryst.core.prefs.ThemePreferences
import app.tryst.core.session.LockState
import app.tryst.ui.SessionScope
import app.tryst.ui.TrystApp
import app.tryst.ui.common.LocalHapticsEnabled
import app.tryst.ui.common.PrivateKeyboard
import app.tryst.ui.lock.LockScreen
import app.tryst.ui.lock.LockViewModel
import app.tryst.ui.lock.SetupScreen
import app.tryst.ui.lock.WelcomeScreen
import app.tryst.ui.theme.TrystTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject lateinit var themePreferences: ThemePreferences

    @Inject lateinit var generalPreferences: GeneralPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Privacy hardening: block screenshots and redact the app-switcher preview.
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )

        // Other apps' overlays are hidden while Tryst is up, so nothing can sit over the PIN pad and read or
        // steer taps. Needs HIDE_OVERLAY_WINDOWS (a normal permission, nothing to do with the network).
        window.setHideOverlayWindows(true)

        enableEdgeToEdge()
        setContent {
            val themeMode by themePreferences.themeMode.collectAsState()
            val dynamicColor by themePreferences.dynamicColor.collectAsState()
            val hapticsEnabled by generalPreferences.hapticsEnabled.collectAsState()
            TrystTheme(themeMode = themeMode, dynamicColor = dynamicColor) {
                PrivateKeyboard {
                    CompositionLocalProvider(LocalHapticsEnabled provides hapticsEnabled) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            val viewModel: LockViewModel = hiltViewModel()
                            val state by viewModel.state.collectAsState()

                            when (state) {
                                LockState.NeedsSetup -> {
                                    // Show the one-time welcome/privacy intro before PIN creation;
                                    // rememberSaveable keeps us on the PIN step across config changes.
                                    var welcomed by rememberSaveable { mutableStateOf(false) }
                                    if (welcomed) {
                                        SetupScreen(viewModel)
                                    } else {
                                        WelcomeScreen(onContinue = { welcomed = true })
                                    }
                                }
                                LockState.Locked -> LockScreen(viewModel)
                                LockState.Unlocked -> SessionScope { TrystApp() }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
