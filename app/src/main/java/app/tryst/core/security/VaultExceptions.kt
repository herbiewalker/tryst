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

/**
 * The entered PIN was incorrect. [attemptsRemaining] before the vault self-wipes; [lockedForMs] is the wait
 * before the next try is accepted (0 for the first few misses).
 */
class WrongPinException(val attemptsRemaining: Int, val lockedForMs: Long = 0L) : Exception("Incorrect PIN")

/** Too many wrong PINs in a row: the next try is refused for [remainingMs]. The PIN was not checked. */
class LockedOutException(val remainingMs: Long) : Exception("Locked out for ${remainingMs}ms")

/** Too many failed attempts: all key material has been destroyed. */
class VaultWipedException : Exception("Vault wiped after too many failed attempts")

/** Unlock/change attempted before the vault was set up. */
class VaultNotInitializedException : Exception("Vault not initialized")

/** Setup attempted when the vault already exists. */
class VaultAlreadyInitializedException : Exception("Vault already initialized")

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
