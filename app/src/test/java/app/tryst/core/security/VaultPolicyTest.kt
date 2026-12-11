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

import app.tryst.core.security.VaultPolicy.STRONG_AUTH_WINDOW_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The wrong-PIN lockout (RV-I1) and biometric re-auth (RV-S6) rules, with no clock to wait on. */
class VaultPolicyTest {

    private val second = 1_000L
    private val minute = 60 * second

    private fun at(elapsed: Long, wall: Long = elapsed, boot: Int = 7) = ClockReading(elapsed, wall, boot)

    // --- lockout windows ---

    @Test
    fun noWaitForTheFirstFourMisses() {
        (0..4).forEach { assertEquals("after $it", 0L, VaultPolicy.lockoutMsAfter(it)) }
    }

    @Test
    fun windowsGrowAtFiveSevenAndNine() {
        assertEquals(30 * second, VaultPolicy.lockoutMsAfter(5))
        assertEquals(30 * second, VaultPolicy.lockoutMsAfter(6))
        assertEquals(2 * minute, VaultPolicy.lockoutMsAfter(7))
        assertEquals(2 * minute, VaultPolicy.lockoutMsAfter(8))
        assertEquals(5 * minute, VaultPolicy.lockoutMsAfter(9))
    }

    // --- remaining lockout ---

    private fun stamp(setAt: Long, window: Long, wallAtSet: Long = setAt, boot: Int = 7) = LockoutStamp(
        untilElapsedMs = setAt + window,
        untilWallMs = wallAtSet + window,
        setElapsedMs = setAt,
        bootCount = boot,
        windowMs = window,
    )

    @Test
    fun noStamp_meansNoLockout() {
        assertEquals(0L, VaultPolicy.remainingLockoutMs(null, at(5_000)))
    }

    @Test
    fun sameBoot_countsDownOnTheMonotonicClock() {
        val s = stamp(setAt = 100_000, window = 30 * second)
        assertEquals(30 * second, VaultPolicy.remainingLockoutMs(s, at(100_000)))
        assertEquals(20 * second, VaultPolicy.remainingLockoutMs(s, at(110_000)))
        assertEquals(0L, VaultPolicy.remainingLockoutMs(s, at(130_000)))
        assertEquals(0L, VaultPolicy.remainingLockoutMs(s, at(500_000)))
    }

    @Test
    fun sameBoot_ignoresTheWallClock() {
        // Setting the clock back or forward must not shorten or extend the wait within a boot.
        val s = stamp(setAt = 100_000, window = 2 * minute, wallAtSet = 1_700_000_000_000)
        val now = at(elapsed = 160_000, wall = 1_000)
        assertEquals(60 * second, VaultPolicy.remainingLockoutMs(s, now))
    }

    @Test
    fun afterReboot_theWallClockTakesOver() {
        // The reboot restarted the monotonic clock (small elapsed) and bumped the boot count.
        val s = stamp(setAt = 9_000_000, window = 5 * minute, wallAtSet = 1_700_000_000_000)
        val now = at(elapsed = 40_000, wall = 1_700_000_000_000 + 2 * minute, boot = 8)
        assertEquals(3 * minute, VaultPolicy.remainingLockoutMs(s, now))
    }

    @Test
    fun afterReboot_withoutABootCount_aSmallerElapsedStillCountsAsAReboot() {
        val s = stamp(setAt = 9_000_000, window = 30 * second, wallAtSet = 1_000_000, boot = -1)
        val now = at(elapsed = 1_000, wall = 1_000_000 + 10 * second, boot = -1)
        assertEquals(20 * second, VaultPolicy.remainingLockoutMs(s, now))
    }

    @Test
    fun aWildWallClock_cannotLockSomeoneOutPastTheWindow() {
        val s = stamp(setAt = 9_000_000, window = 30 * second, wallAtSet = 1_000_000)
        val now = at(elapsed = 1_000, wall = -50_000_000_000, boot = 8)
        assertEquals(30 * second, VaultPolicy.remainingLockoutMs(s, now))
    }

    // --- biometric eligibility ---

    @Test
    fun noPinStamp_meansPinOnly() {
        // The case for a vault written before 0.7.9: one PIN entry, then biometrics work again.
        assertFalse(VaultPolicy.biometricEligible(null, at(1_000)))
    }

    @Test
    fun freshPin_sameBoot_isEligible() {
        assertTrue(VaultPolicy.biometricEligible(PinStamp(1_000, 7), at(1_000)))
        assertTrue(VaultPolicy.biometricEligible(PinStamp(1_000, 7), at(1_000 + STRONG_AUTH_WINDOW_MS - 1)))
    }

    @Test
    fun after72Hours_needsThePinAgain() {
        assertFalse(VaultPolicy.biometricEligible(PinStamp(1_000, 7), at(1_000 + STRONG_AUTH_WINDOW_MS)))
    }

    @Test
    fun afterReboot_needsThePinAgain() {
        assertFalse(VaultPolicy.biometricEligible(PinStamp(1_000, 7), at(2_000, boot = 8)))
    }

    @Test
    fun elapsedGoingBackwards_isTreatedAsAReboot() {
        assertFalse(VaultPolicy.biometricEligible(PinStamp(900_000, -1), at(5_000, boot = -1)))
    }

    // --- status ---

    @Test
    fun eraseWarning_startsAtFiveAndCountsDown() {
        val four = VaultStatus(4, 0L, false)
        val five = VaultStatus(5, 0L, false)
        val nine = VaultStatus(9, 0L, false)
        assertFalse(four.showEraseWarning)
        assertTrue(five.showEraseWarning)
        assertEquals(5, five.attemptsRemaining)
        assertEquals(1, nine.attemptsRemaining)
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
