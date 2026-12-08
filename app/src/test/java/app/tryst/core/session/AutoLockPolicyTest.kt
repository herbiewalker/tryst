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

import app.tryst.core.session.AutoLockPolicy.Companion.HANDOFF_GRACE_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** No timer runs in these tests, which is the frozen-process case: the answer must come from elapsed time alone. */
class AutoLockPolicyTest {

    private var clock = 1_000_000L
    private val policy = AutoLockPolicy { clock }

    @Test
    fun firstForeground_doesNotLock() {
        assertFalse(policy.shouldLockOnForeground())
    }

    @Test
    fun immediateTimeout_locksAtOnce() {
        assertEquals(0L, policy.onBackgrounded(0L))
        assertTrue(policy.shouldLockOnForeground())
    }

    @Test
    fun timed_returnEarly_staysUnlocked() {
        assertEquals(MINUTE, policy.onBackgrounded(MINUTE))
        clock += MINUTE - 1
        assertFalse(policy.shouldLockOnForeground())
    }

    @Test
    fun timed_returnLate_locks_evenThoughNoTimerFired() {
        policy.onBackgrounded(MINUTE)
        clock += 3 * HOUR
        assertTrue(policy.shouldLockOnForeground())
    }

    @Test
    fun handoff_returnEarly_staysUnlocked() {
        policy.onSuppress()
        assertEquals(HANDOFF_GRACE_MS, policy.onBackgrounded(0L))
        clock += 30_000L
        assertFalse(policy.shouldLockOnForeground())
    }

    @Test
    fun handoff_returnLate_locks() {
        policy.onSuppress()
        policy.onBackgrounded(0L)
        clock += 6 * MINUTE
        assertTrue(policy.shouldLockOnForeground())
    }

    @Test
    fun handoff_neverShortensALongerTimeout() {
        policy.onSuppress()
        assertEquals(10 * MINUTE, policy.onBackgrounded(10 * MINUTE))
    }

    @Test
    fun handoffGrace_appliesOnlyOnce() {
        policy.onSuppress()
        policy.onBackgrounded(0L)
        clock += 1_000L
        assertFalse(policy.shouldLockOnForeground())
        assertEquals(0L, policy.onBackgrounded(0L))
    }

    @Test
    fun staleSuppression_isIgnored() {
        policy.onSuppress() // the picker never opened
        clock += HANDOFF_GRACE_MS
        assertEquals(0L, policy.onBackgrounded(0L))
    }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 3_600_000L
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
