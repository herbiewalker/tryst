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

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tryst.MainActivity
import app.tryst.R
import app.tryst.TrystApplication
import app.tryst.core.session.LockState
import app.tryst.core.session.SessionManager
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TEST-1: the happy path through the real app, end to end. First-run setup, lock, a wrong PIN is
 * refused, unlock, log a tryst, and it lands in the database and on the Trysts tab. FLAG_SECURE
 * doesn't get in the way: Compose tests read the semantics tree, not pixels.
 *
 * Uses the app's own singleton SessionManager so the activity and the test see the same state, and
 * wipes everything before and after. Like every instrumented test here, emulator only.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val session: SessionManager = EntryPointAccessors
        .fromApplication(context, TrystApplication.SessionEntryPoint::class.java)
        .sessionManager()

    private val pin = "135790"

    @Before
    fun resetToFreshInstall() = session.deleteAllData()

    @After
    fun wipe() = session.deleteAllData()

    private fun str(@StringRes id: Int) = context.getString(id)

    /** Waits for a node with [text]; PIN key-derivation is deliberately slow, so allow plenty. */
    private fun awaitText(text: String, timeoutMs: Long = 30_000) = compose.waitUntilAtLeastOneExists(hasText(text), timeoutMs)

    private fun enterPin(value: String) = value.forEach { compose.onNodeWithText(it.toString()).performClick() }

    @Test
    fun setupLockUnlockAndLogATryst() {
        ActivityScenario.launch(MainActivity::class.java).use {
            // First run: welcome, then create + confirm the PIN.
            awaitText(str(R.string.welcome_get_started))
            compose.onNodeWithText(str(R.string.welcome_get_started)).performClick()
            awaitText(str(R.string.setup_create_title))
            enterPin(pin)
            awaitText(str(R.string.setup_confirm_title))
            enterPin(pin)

            // Unlocked into an empty Trysts tab.
            awaitText(str(R.string.history_empty))
            assertEquals(LockState.Unlocked, session.state.value)

            // Lock, refuse a wrong PIN, then unlock with the right one.
            compose.runOnIdle { session.lock() }
            awaitText(str(R.string.lock_pin_title))
            enterPin("000000")
            // The error carries the attempts left; match the fixed part before the count.
            val wrongPinPrefix = str(R.string.lock_error_wrong_pin).substringBefore("%")
            compose.waitUntilAtLeastOneExists(hasText(wrongPinPrefix, substring = true), 30_000)
            assertEquals(LockState.Locked, session.state.value)
            enterPin(pin)
            awaitText(str(R.string.history_empty))
            assertEquals(LockState.Unlocked, session.state.value)

            // Log a tryst with the defaults and save it.
            compose.waitUntilAtLeastOneExists(hasContentDescription(str(R.string.cd_log_encounter)), 10_000)
            compose.onNodeWithContentDescription(str(R.string.cd_log_encounter)).performClick()
            awaitText(str(R.string.action_save))
            compose.onNodeWithText(str(R.string.action_save)).performClick()

            // It's stored, and the empty state is gone.
            compose.waitUntilDoesNotExist(hasText(str(R.string.history_empty)), 10_000)
            val saved = runBlocking { session.database().encounterDao().observeAllWithDetails().first() }
            assertEquals(1, saved.size)
        }
    }

    /** RV-I1: five wrong PINs start a wait with a countdown, warn about the wipe, and disable the pad. */
    @Test
    fun fiveWrongPinsStartTheCountdownAndDisableThePad() {
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitText(str(R.string.welcome_get_started))
            compose.onNodeWithText(str(R.string.welcome_get_started)).performClick()
            awaitText(str(R.string.setup_create_title))
            enterPin(pin)
            awaitText(str(R.string.setup_confirm_title))
            enterPin(pin)
            awaitText(str(R.string.history_empty))

            compose.runOnIdle { session.lock() }
            awaitText(str(R.string.lock_pin_title))
            // Each try runs the slow key derivation, so wait for the pad to come back between them.
            repeat(5) {
                enterPin("000000")
                compose.waitUntil(30_000) { session.vaultStatus().failedAttempts == it + 1 }
                compose.waitUntilAtLeastOneExists(hasText(str(R.string.lock_unlocking)).not(), 30_000)
            }

            // The wait is on screen, and the keys no longer respond.
            val lockedPrefix = str(R.string.lock_locked_out).substringBefore("%")
            compose.waitUntilAtLeastOneExists(hasText(lockedPrefix, substring = true), 10_000)
            compose.onNodeWithText("1").assertIsNotEnabled()
            // Five tries left: the warning says so.
            compose.onNodeWithText("5 more wrong PINs erase everything.").assertExists()
            assertEquals(LockState.Locked, session.state.value)
        }
    }

    private fun setUpAndUnlock() {
        awaitText(str(R.string.welcome_get_started))
        compose.onNodeWithText(str(R.string.welcome_get_started)).performClick()
        awaitText(str(R.string.setup_create_title))
        enterPin(pin)
        awaitText(str(R.string.setup_confirm_title))
        enterPin(pin)
        awaitText(str(R.string.history_empty))
    }

    /** Stands in for any screen's ViewModel: records that it was cleared. */
    class ProbeViewModel : ViewModel() {
        var cleared = false

        override fun onCleared() {
            cleared = true
        }
    }

    /** RV-R3: rotating keeps the session's ViewModels; locking clears them. */
    @Test
    fun sessionViewModelsSurviveRecreationAndDieOnLock() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            setUpAndUnlock()
            fun probe(): ProbeViewModel {
                lateinit var found: ProbeViewModel
                scenario.onActivity { activity ->
                    val holder = ViewModelProvider(activity)[SessionScopeViewModel::class.java]
                    found = ViewModelProvider(holder.store, ViewModelProvider.NewInstanceFactory())[ProbeViewModel::class.java]
                }
                return found
            }

            val first = probe()
            scenario.recreate()
            awaitText(str(R.string.history_empty))
            assertSame(first, probe())
            assertEquals(false, first.cleared)

            compose.runOnIdle { session.lock() }
            compose.waitUntil(10_000) { first.cleared }
        }
    }

    /** RV-I3: the lock button in a tab's top bar locks at once. */
    @Test
    fun theTopBarLockButtonLocks() {
        ActivityScenario.launch(MainActivity::class.java).use {
            setUpAndUnlock()
            compose.onNodeWithContentDescription(str(R.string.settings_lock_now)).performClick()
            awaitText(str(R.string.lock_pin_title))
            assertEquals(LockState.Locked, session.state.value)
        }
    }

    /** RV-I3: the launcher shortcut's target locks without showing anything, and works from outside the app. */
    @Test
    fun theLockShortcutLocksAndFinishes() {
        ActivityScenario.launch(MainActivity::class.java).use {
            setUpAndUnlock()
            ActivityScenario.launch(app.tryst.LockShortcutActivity::class.java).use {
                compose.waitUntil(10_000) { session.state.value == LockState.Locked }
            }
            assertEquals(LockState.Locked, session.state.value)
        }
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
