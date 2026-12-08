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

/**
 * Decides when a backgrounded app has to lock. Pure (no Android types) so it can be tested with a fake clock;
 * [SessionManager] does the locking.
 *
 * The decision is made from elapsed time, not from a timer having fired: Android freezes cached apps and Doze
 * defers work, so a scheduled lock may never run while the user is away.
 *
 * [now] must keep counting while the device sleeps (`SystemClock.elapsedRealtime`). Call from the main thread.
 */
class AutoLockPolicy(private val now: () -> Long) {

    private var suppressedUntil: Long? = null
    private var backgroundedAt: Long? = null
    private var lockAfterMs = 0L

    /** We're about to hand off to a picker or camera: give the next trip to the background a grace window. */
    fun onSuppress() {
        suppressedUntil = now() + HANDOFF_GRACE_MS
    }

    /**
     * The app left the foreground. Returns how long it may stay there before locking; 0 means lock now.
     * A hand-off gets at least [HANDOFF_GRACE_MS], once. It never stays unlocked without a limit.
     */
    fun onBackgrounded(timeoutMs: Long): Long {
        val at = now()
        val handoff = suppressedUntil?.let { at < it } == true
        suppressedUntil = null
        backgroundedAt = at
        lockAfterMs = if (handoff) maxOf(HANDOFF_GRACE_MS, timeoutMs) else maxOf(0L, timeoutMs)
        return lockAfterMs
    }

    /** The app is back. True if it was away long enough that it has to lock before showing anything. */
    fun shouldLockOnForeground(): Boolean {
        val since = backgroundedAt ?: return false
        backgroundedAt = null
        return now() - since >= lockAfterMs
    }

    companion object {
        const val HANDOFF_GRACE_MS = 300_000L
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
