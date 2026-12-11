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
import org.junit.Assert.assertNotNull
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

    // --- Lockout, counter and biometric stamps (0.7.9: RV-I1, RV-S6) ---

    private class FakeClock(
        var elapsed: Long = 1_000_000L,
        var wall: Long = 1_700_000_000_000L,
        var boot: Int = 5,
    ) : VaultClock {
        override fun read() = ClockReading(elapsed, wall, boot)
        fun advance(ms: Long) {
            elapsed += ms
            wall += ms
        }
    }

    private val minute = 60_000L

    @Test
    fun fifthWrongPin_startsAThirtySecondWait_andRefusesEvenTheRightPin() {
        val clock = FakeClock()
        val vault = Vault(context, clock)
        val created = vault.setup(pin)
        repeat(4) { assertThrows(WrongPinException::class.java) { vault.unlock("000000") } }
        val fifth = assertThrows(WrongPinException::class.java) { vault.unlock("000000") }
        assertEquals(30_000L, fifth.lockedForMs)
        assertEquals(5, fifth.attemptsRemaining)

        clock.advance(10_000)
        val refused = assertThrows(LockedOutException::class.java) { vault.unlock(pin) }
        assertEquals(20_000L, refused.remainingMs)
        // A refused try is not a counted try.
        assertEquals(5, vault.status().failedAttempts)

        clock.advance(20_000)
        assertArrayEquals(created, vault.unlock(pin))
        assertEquals(0, vault.status().failedAttempts)
        assertEquals(0L, vault.status().lockoutRemainingMs)
    }

    @Test
    fun theWaitSurvivesARestart_andAReboot() {
        val clock = FakeClock()
        val first = Vault(context, clock)
        first.setup(pin)
        repeat(5) { assertThrows(WrongPinException::class.java) { first.unlock("000000") } }

        // New instance, same boot: still locked.
        clock.advance(5_000)
        assertThrows(LockedOutException::class.java) { Vault(context, clock).unlock(pin) }

        // Reboot: monotonic clock restarts and the boot count moves; the wall clock decides.
        clock.boot += 1
        clock.elapsed = 2_000
        clock.wall += 10_000 // 15 s since the 5th miss in all
        val remaining = assertThrows(LockedOutException::class.java) { Vault(context, clock).unlock(pin) }
        assertEquals(15_000L, remaining.remainingMs)
    }

    @Test
    fun counterIsWrittenBeforeTheCheck() {
        val clock = FakeClock()
        val vault = Vault(context, clock)
        vault.setup(pin)
        // Read the file the way a killed process would leave it: right after the count, before any verdict.
        assertThrows(WrongPinException::class.java) { vault.unlock("000000") }
        val json = org.json.JSONObject(File(context.filesDir, "vault.json").readText())
        assertEquals(1, json.getInt("attempts"))
    }

    @Test
    fun tooManyWrongAttempts_wipesVault_afterWaitingOutTheWindows() {
        val clock = FakeClock()
        val vault = Vault(context, clock)
        vault.setup(pin)
        // Misses 1 to 9 report WrongPin; after each wait-worthy one we sit it out.
        repeat(9) {
            assertThrows(WrongPinException::class.java) { vault.unlock("999999") }
            clock.advance(5 * minute + 1)
        }
        // ...the 10th wipes the vault.
        assertThrows(VaultWipedException::class.java) { vault.unlock("999999") }
        assertFalse(vault.isInitialized())
        assertThrows(VaultNotInitializedException::class.java) { vault.unlock(pin) }
    }

    @Test
    fun aTryThatWasCountedButNeverFinished_stillCounts() {
        val clock = FakeClock()
        val vault = Vault(context, clock)
        vault.setup(pin)
        // Leave the file as a kill mid-derive on the 10th try would: ten counted, no verdict.
        val file = File(context.filesDir, "vault.json")
        val json = org.json.JSONObject(file.readText()).put("attempts", 10)
        file.writeText(json.toString())
        assertThrows(VaultWipedException::class.java) { vault.unlock(pin) }
        assertFalse(vault.isInitialized())
    }

    @Test
    fun biometricIsOfferedForSeventyTwoHoursOnTheSameBoot() {
        val clock = FakeClock()
        val vault = Vault(context, clock)
        vault.setup(pin)
        assertTrue(vault.status().biometricEligible)

        clock.advance(71 * 60 * minute)
        assertTrue(vault.status().biometricEligible)
        clock.advance(2 * 60 * minute)
        assertFalse(vault.status().biometricEligible)

        // Typing the PIN starts the 72 hours again.
        vault.unlock(pin)
        assertTrue(vault.status().biometricEligible)
    }

    @Test
    fun biometricNeedsThePinAgainAfterAReboot_orForAVaultFromBefore079() {
        val clock = FakeClock()
        val vault = Vault(context, clock)
        vault.setup(pin)
        clock.boot += 1
        assertFalse(vault.status().biometricEligible)

        // A file written by 0.7.8 has none of the new fields.
        val file = File(context.filesDir, "vault.json")
        val json = org.json.JSONObject(file.readText())
        listOf("pinElapsed", "pinBoot").forEach(json::remove)
        file.writeText(json.toString())
        clock.boot -= 1
        assertFalse(vault.status().biometricEligible)
        assertNotNull(vault.unlock(pin))
        assertTrue(vault.status().biometricEligible)
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
