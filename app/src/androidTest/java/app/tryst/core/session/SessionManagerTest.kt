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
package app.tryst.core.session

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tryst.core.prefs.GeneralPreferences
import app.tryst.core.security.BiometricVault
import app.tryst.core.security.Vault
import app.tryst.core.security.WrongPinException
import app.tryst.data.db.TrystDatabase
import app.tryst.data.db.TrystDatabaseFactory
import app.tryst.data.db.entity.PartnerEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionManagerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val pin = "246810"

    private fun newManager() = SessionManager(context, Vault(context), TrystDatabaseFactory(context), BiometricVault(context), GeneralPreferences(context))

    @Before
    fun setUp() {
        Vault(context).wipe()
        BiometricVault(context).disable()
        context.deleteDatabase(TrystDatabase.NAME)
    }

    @After
    fun tearDown() {
        Vault(context).wipe()
        BiometricVault(context).disable()
        context.deleteDatabase(TrystDatabase.NAME)
    }

    @Test
    fun setupUnlockLock_andPersistsAcrossRestart() = runBlocking {
        val manager = newManager()
        assertEquals(LockState.NeedsSetup, manager.state.value)

        manager.setupPin(pin)
        assertEquals(LockState.Unlocked, manager.state.value)

        val now = System.currentTimeMillis()
        manager.database().partnerDao().upsert(
            PartnerEntity("p", "Sam", isAnonymous = false, color = null, note = null, archivedAt = null, createdAt = now, updatedAt = now),
        )

        manager.lock()
        assertEquals(LockState.Locked, manager.state.value)
        assertThrows(IllegalStateException::class.java) { manager.database() }

        // Fresh instance simulates an app restart: starts Locked, unlocks, data persists.
        val restarted = newManager()
        assertEquals(LockState.Locked, restarted.state.value)
        restarted.unlockWithPin(pin)
        assertEquals("Sam", restarted.database().partnerDao().getById("p")?.displayName)
    }

    /** RV-R2: a lock asked for mid-save shows the lock screen at once but lets the save finish first. */
    @Test
    fun lockWaitsForWorkInFlight(): Unit = runBlocking {
        val manager = newManager()
        manager.setupPin(pin)
        val key = manager.mediaKey()
        val closedBefore = manager.closedSessions.value

        manager.withSession {
            manager.lock()
            assertEquals(closedBefore, manager.closedSessions.value) // screens are not torn down mid-save (RV-R3)
            assertEquals(LockState.Locked, manager.state.value) // the screen goes at once
            manager.database().partnerDao().getById("none") // ...but the database is still open for the save
            assertThrows(SessionLockedException::class.java) { runBlocking { manager.withSession { } } } // no new work starts
        }

        assertThrows(IllegalStateException::class.java) { manager.database() } // closed once the save ended
        assertEquals(closedBefore + 1, manager.closedSessions.value)
        assertEquals(true, key.all { it == 0.toByte() }) // and the key is zeroed
    }

    /** Work registered for "before lock" runs with the database still open; withdrawn work does not run. */
    @Test
    fun lockRunsRegisteredWorkBeforeClosing(): Unit = runBlocking {
        val manager = newManager()
        manager.setupPin(pin)
        val ran = CompletableDeferred<Boolean>()
        var withdrawnRan = false
        manager.addBeforeLock { ran.complete(runCatching { manager.database().partnerDao().getById("none") }.isSuccess) }
        manager.addBeforeLock { withdrawnRan = true }.invoke()

        manager.lock()
        assertEquals(LockState.Locked, manager.state.value)
        assertEquals(true, withTimeout(SessionManager.LOCK_GRACE_MS) { ran.await() })
        withTimeout(SessionManager.LOCK_GRACE_MS) { manager.closedSessions.first { it > 0 } }
        assertThrows(IllegalStateException::class.java) { manager.database() }
        assertEquals(false, withdrawnRan)
    }

    /** RV-S10: the media key is derived once per session, and zeroed on lock. */
    @Test
    fun mediaKeyIsCachedAndZeroedOnLock(): Unit = runBlocking {
        val manager = newManager()
        manager.setupPin(pin)
        val key = manager.mediaKey()
        assertEquals(true, key === manager.mediaKey())
        assertEquals(false, key.all { it == 0.toByte() })
        manager.lock()
        assertEquals(true, key.all { it == 0.toByte() })
    }

    /** RV-R2: work that outlives the grace period is cut off rather than keeping the keys in memory. */
    @Test
    fun lockCutsOffWorkThatTakesTooLong(): Unit = runBlocking {
        val manager = newManager()
        manager.setupPin(pin)
        manager.withSession {
            manager.lock()
            kotlinx.coroutines.delay(SessionManager.LOCK_GRACE_MS + 1_000)
            assertThrows(IllegalStateException::class.java) { manager.database() }
        }
    }

    /** RV-R2: no background auto-lock during a backup or restore; it applies when that ends. */
    @Test
    fun autoLockWaitsForALongRunningJob(): Unit = runBlocking {
        GeneralPreferences(context).setAutoLockTimeoutMs(0L)
        val manager = newManager()
        manager.setupPin(pin)
        manager.withSession(longRunning = true) {
            manager.onAppBackgrounded()
            assertEquals(LockState.Unlocked, manager.state.value)
        }
        assertEquals(LockState.Locked, manager.state.value)
    }

    // The time limits themselves are covered by AutoLockPolicyTest; this is the wiring.
    @Test
    fun pickerHandoff_staysUnlockedOnce_thenBackgroundingLocks() = runBlocking {
        GeneralPreferences(context).setAutoLockTimeoutMs(0L) // the default; don't inherit what another test or run left
        val manager = newManager()
        manager.setupPin(pin)

        manager.suppressNextAutoLock()
        manager.onAppBackgrounded()
        assertEquals(LockState.Unlocked, manager.state.value)
        manager.onAppForegrounded()
        assertEquals(LockState.Unlocked, manager.state.value)

        manager.onAppBackgrounded() // the hand-off grace was used up
        assertEquals(LockState.Locked, manager.state.value)
    }

    @Test
    fun wrongPin_staysLocked() = runBlocking {
        val manager = newManager()
        manager.setupPin("111111")
        manager.lock()
        assertThrows(WrongPinException::class.java) {
            runBlocking { manager.unlockWithPin("000000") }
        }
        assertEquals(LockState.Locked, manager.state.value)
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
