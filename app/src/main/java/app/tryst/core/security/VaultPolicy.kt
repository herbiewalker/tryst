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
import android.os.SystemClock
import android.provider.Settings

/** One reading of the clocks the vault policy needs. [bootCount] is -1 where the device doesn't report it. */
data class ClockReading(val elapsedMs: Long, val wallMs: Long, val bootCount: Int)

/** Source of [ClockReading]s, so the lockout and re-auth rules can be tested without waiting. */
fun interface VaultClock {
    fun read(): ClockReading
}

internal class SystemVaultClock(private val context: Context) : VaultClock {
    override fun read() = ClockReading(
        elapsedMs = SystemClock.elapsedRealtime(),
        wallMs = System.currentTimeMillis(),
        bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1),
    )
}

/** When the last wrong-PIN lockout ends, as recorded in `vault.json`. */
data class LockoutStamp(
    val untilElapsedMs: Long,
    val untilWallMs: Long,
    val setElapsedMs: Long,
    val bootCount: Int,
    val windowMs: Long,
)

/** When the PIN was last typed, as recorded in `vault.json`. Biometric unlock is only offered soon after. */
data class PinStamp(val elapsedMs: Long, val bootCount: Int)

/** What the lock screen needs to know about the vault, read in one go. */
data class VaultStatus(
    /** Wrong PINs counted since the last good unlock. */
    val failedAttempts: Int,
    val lockoutRemainingMs: Long,
    val biometricEligible: Boolean,
) {
    val attemptsRemaining: Int get() = (VaultPolicy.MAX_ATTEMPTS - failedAttempts).coerceAtLeast(0)

    /** True once the wipe is close enough that the lock screen should say so. */
    val showEraseWarning: Boolean get() = failedAttempts >= VaultPolicy.WARN_FROM_ATTEMPT

    companion object {
        val NONE = VaultStatus(failedAttempts = 0, lockoutRemainingMs = 0L, biometricEligible = false)
    }
}

/**
 * The rules, kept free of Android and files so they can be tested on the JVM:
 * escalating wrong-PIN lockouts (RV-I1) and when biometric unlock may be offered (RV-S6).
 */
object VaultPolicy {
    const val MAX_ATTEMPTS = 10

    /** From this many wrong PINs on, the lock screen warns how many are left before the wipe. */
    const val WARN_FROM_ATTEMPT = 5

    /** How long after typing the PIN biometric unlock is offered. Matches Android's strong-auth timeout. */
    const val STRONG_AUTH_WINDOW_MS = 72L * 60 * 60 * 1000

    private const val SECOND = 1_000L

    /** Wait imposed after the [failures]th wrong PIN: 30 s from 5, 2 min from 7, 5 min at 9. The wipe is at 10. */
    fun lockoutMsAfter(failures: Int): Long = when {
        failures >= 9 -> 5 * 60 * SECOND
        failures >= 7 -> 2 * 60 * SECOND
        failures >= WARN_FROM_ATTEMPT -> 30 * SECOND
        else -> 0L
    }

    /**
     * Time left on a lockout. Within the boot it was set in, the monotonic clock decides. After a reboot that
     * clock restarts, so the wall clock takes over; root can move it, which is accepted (RV-S4 covers root).
     * Never more than the window itself, so a wrong wall clock can't lock someone out for good.
     */
    fun remainingLockoutMs(stamp: LockoutStamp?, now: ClockReading): Long {
        if (stamp == null) return 0L
        val sameBoot = now.bootCount == stamp.bootCount && now.elapsedMs >= stamp.setElapsedMs
        val remaining = if (sameBoot) stamp.untilElapsedMs - now.elapsedMs else stamp.untilWallMs - now.wallMs
        return remaining.coerceIn(0L, stamp.windowMs)
    }

    /** Biometric unlock needs the same boot and a PIN entry within [STRONG_AUTH_WINDOW_MS]. No stamp means no. */
    fun biometricEligible(stamp: PinStamp?, now: ClockReading): Boolean {
        if (stamp == null) return false
        if (now.bootCount != stamp.bootCount) return false
        val age = now.elapsedMs - stamp.elapsedMs
        return age in 0 until STRONG_AUTH_WINDOW_MS
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
