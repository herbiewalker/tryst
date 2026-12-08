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
package app.tryst.core.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises the real Android Keystore on the emulator (StrongBox falls back to TEE there).
 */
@RunWith(AndroidJUnit4::class)
class VaultTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val pin = "135790"

    private fun newVault() = Vault(context)

    @Before
    fun setUp() {
        newVault().wipe()
    }

    @After
    fun tearDown() {
        newVault().wipe()
    }

    @Test
    fun setupThenUnlock_returnsSameDek() {
        val vault = newVault()
        val created = vault.setup(pin)
        val unlocked = vault.unlock(pin)
        assertArrayEquals(created, unlocked)
        assertTrue(vault.isInitialized())
    }

    @Test
    fun unlock_wrongPin_throwsWithCountdown() {
        val vault = newVault()
        vault.setup(pin)
        val ex = assertThrows(WrongPinException::class.java) { vault.unlock("000000") }
        assertTrue("attemptsRemaining should be reported", ex.attemptsRemaining in 1..9)
        // The correct PIN still works afterwards, and resets the counter.
        assertArrayEquals(vault.unlock(pin), vault.unlock(pin))
    }

    @Test
    fun vaultPersistsAcrossInstances() {
        val created = newVault().setup(pin)
        // A fresh Vault instance (simulating an app restart) reads Keystore + file from disk.
        val unlocked = newVault().unlock(pin)
        assertArrayEquals(created, unlocked)
    }

    @Test
    fun reprotect_rewrapsSameDekUnderNewPin() {
        val vault = newVault()
        val created = vault.setup("111111")
        // Re-wrap the already-unlocked DEK under a new PIN (the change-PIN path).
        vault.reprotect(created, "222222")
        assertArrayEquals(created, vault.unlock("222222"))
        assertThrows(WrongPinException::class.java) { vault.unlock("111111") }
    }

    @Test
    fun verifyPin_acceptsCorrect_rejectsWrong_withoutCountingTowardWipe() {
        val vault = newVault()
        val created = vault.setup("111111")
        assertFalse(vault.verifyPin("999999"))
        assertTrue(vault.verifyPin("111111"))
        // verifyPin must NOT increment the attempt counter or wipe — far more wrong checks than
        // MAX_ATTEMPTS, yet the vault is intact and the correct PIN still unlocks the same DEK.
        repeat(15) { assertFalse(vault.verifyPin("999999")) }
        assertTrue(vault.isInitialized())
        assertArrayEquals(created, vault.unlock("111111"))
    }

    // Durable writes. A test can't cut the power, so these cover what an interrupted write can leave on disk;
    // the fsync-before-rename itself comes from android.util.AtomicFile.

    @Test
    fun repeatedCounterWrites_leaveOneReadableFile() {
        val vault = newVault()
        val created = vault.setup(pin)
        repeat(3) { assertThrows(WrongPinException::class.java) { vault.unlock("000000") } }
        assertArrayEquals(created, vault.unlock(pin))
        val names = context.filesDir.list().orEmpty().filter { it.startsWith("vault.json") }
        assertEquals(listOf("vault.json"), names)
    }

    @Test
    fun leftoversFromAnInterruptedWrite_areIgnored() {
        val created = newVault().setup(pin)
        File(context.filesDir, "vault.json.new").writeText("")
        File(context.filesDir, "vault.json.tmp").writeText("{\"half")
        assertArrayEquals(created, newVault().unlock(pin))
        assertFalse(File(context.filesDir, "vault.json.tmp").exists())
        assertFalse(File(context.filesDir, "vault.json.new").exists())
    }

    @Test
    fun tooManyWrongAttempts_wipesVault() {
        val vault = newVault()
        vault.setup(pin)
        // 9 wrong attempts report WrongPin...
        repeat(9) {
            assertThrows(WrongPinException::class.java) { vault.unlock("999999") }
        }
        // ...the 10th wipes the vault.
        assertThrows(VaultWipedException::class.java) { vault.unlock("999999") }
        assertFalse(vault.isInitialized())
        assertThrows(VaultNotInitializedException::class.java) { vault.unlock(pin) }
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
