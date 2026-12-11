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
import android.util.AtomicFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONObject

/**
 * The encrypted key vault (Keystore-only model — see docs/SECURITY_DESIGN.md §1).
 *
 * A random 256-bit DEK is persisted **double-wrapped**: `Enc(Keystore, Enc(pinKey, DEK))`.
 * The outer layer is a hardware-bound Android Keystore key; the inner layer is a key derived
 * from a distinct 6-digit app PIN. Unlock returns the DEK; the caller owns its lifetime in
 * memory. Wrong PINs are met with growing waits and, after [VaultPolicy.MAX_ATTEMPTS], a self-wipe.
 *
 * This class is headless (no UI, no biometrics) — that comes in M2b.
 */
@Singleton
class Vault internal constructor(
    private val context: Context,
    private val clock: VaultClock,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context, SystemVaultClock(context))

    private val file: File get() = File(context.filesDir, FILE_NAME)
    private val store: AtomicFile get() = AtomicFile(file)
    private val keyStore = SecureKeyStore(KEK_ALIAS)
    private val random = SecureRandom()

    init {
        // A half-written copy from a release up to 0.7.7, which used its own temp file. Never read.
        File(context.filesDir, "$FILE_NAME.tmp").delete()
    }

    fun isInitialized(): Boolean = file.exists()

    /** First-run setup: generates a random DEK protected by [pin] and returns it. */
    @Synchronized
    fun setup(pin: String): ByteArray {
        if (isInitialized()) throw VaultAlreadyInitializedException()
        val dek = ByteArray(DEK_BYTES).also { random.nextBytes(it) }
        persist(dek, pin)
        return dek
    }

    /**
     * Unlocks with [pin], returning the DEK.
     *
     * The attempt is written to disk **before** the slow key derivation, so killing the app mid-check can't
     * skip a count. After the 5th wrong PIN further tries are refused for a growing wait ([LockedOutException]);
     * the 10th wrong PIN wipes. A good PIN clears the count and stamps the time, which is what lets biometric
     * unlock be offered for the next 72 hours ([VaultPolicy.biometricEligible]).
     */
    @Synchronized
    @Suppress("ThrowsCount") // distinct failure modes (not initialised, locked out, wrong PIN, tampered file).
    fun unlock(pin: String): ByteArray {
        if (!isInitialized()) throw VaultNotInitializedException()
        val json = JSONObject(store.readString())
        val locked = VaultPolicy.remainingLockoutMs(readLockout(json), clock.read())
        if (locked > 0L) throw LockedOutException(locked)
        val salt = b64d(json.getString(KEY_SALT))
        val iterations = json.getInt(KEY_ITER)
        val wrapped = b64d(json.getString(KEY_WRAPPED))

        // Outer (hardware) layer: always succeeds on this device regardless of PIN. Done before the attempt is
        // counted, so a Keystore fault can't cost the user a try.
        val inner = keyStore.decrypt(wrapped)

        // A try that was counted but never finished (the app was killed mid-derive) stays counted.
        val attempts = json.getInt(KEY_ATTEMPTS) + 1
        if (attempts > VaultPolicy.MAX_ATTEMPTS) {
            inner.fill(0)
            wipe()
            throw VaultWipedException()
        }
        setAttempts(json, attempts)

        // Inner (PIN) layer: fails with an AEAD error on a wrong PIN.
        val pinKey = Pbkdf2.derive(pin, salt, iterations)
        val dek = try {
            AesGcm.decrypt(pinKey, inner)
        } catch (_: GeneralSecurityException) {
            if (attempts >= VaultPolicy.MAX_ATTEMPTS) {
                wipe()
                throw VaultWipedException()
            }
            val wait = VaultPolicy.lockoutMsAfter(attempts)
            if (wait > 0L) writeLockout(json, wait)
            throw WrongPinException(VaultPolicy.MAX_ATTEMPTS - attempts, wait)
        } finally {
            pinKey.fill(0)
            inner.fill(0)
        }
        clearAfterGoodPin(json)
        return dek
    }

    /** Everything the lock screen shows about the vault: wrong-PIN count, lockout left, biometric allowed. */
    @Synchronized
    fun status(): VaultStatus {
        if (!isInitialized()) return VaultStatus.NONE
        return runCatching {
            val json = JSONObject(store.readString())
            val now = clock.read()
            VaultStatus(
                failedAttempts = json.optInt(KEY_ATTEMPTS, 0),
                lockoutRemainingMs = VaultPolicy.remainingLockoutMs(readLockout(json), now),
                biometricEligible = VaultPolicy.biometricEligible(readPinStamp(json), now),
            )
        }.getOrDefault(VaultStatus.NONE)
    }

    /**
     * Checks [pin] **without** counting a failed attempt or wiping — for re-authentication while the
     * vault is already unlocked (e.g. confirming the current PIN before a change). Returns false on a
     * wrong PIN rather than throwing. Do not use for the lock screen (that must use [unlock], which
     * enforces the self-wipe).
     */
    @Synchronized
    fun verifyPin(pin: String): Boolean {
        if (!isInitialized()) return false
        val json = JSONObject(store.readString())
        val salt = b64d(json.getString(KEY_SALT))
        val iterations = json.getInt(KEY_ITER)
        val wrapped = b64d(json.getString(KEY_WRAPPED))
        val inner = keyStore.decrypt(wrapped)
        val pinKey = Pbkdf2.derive(pin, salt, iterations)
        return try {
            AesGcm.decrypt(pinKey, inner).fill(0)
            true
        } catch (_: GeneralSecurityException) {
            false
        } finally {
            pinKey.fill(0)
            inner.fill(0)
        }
    }

    /**
     * Re-wraps an already-unlocked [dek] under [newPin]. The caller must have authorised the change
     * (e.g. via [verifyPin]); this does not check any old PIN, so it never touches the wipe counter
     * and can't lose data on a mistyped current PIN.
     */
    @Synchronized
    fun reprotect(dek: ByteArray, newPin: String) = persist(dek, newPin)

    /** Destroys all key material (lockout, or a future "delete all data"). */
    @Synchronized
    fun wipe() {
        store.delete()
        keyStore.deleteKey()
    }

    private fun persist(dek: ByteArray, pin: String) {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iterations = Pbkdf2.DEFAULT_ITERATIONS
        val pinKey = Pbkdf2.derive(pin, salt, iterations)
        val inner = AesGcm.encrypt(pinKey, dek)
        val wrapped = try {
            keyStore.encrypt(inner)
        } finally {
            pinKey.fill(0)
            inner.fill(0)
        }
        val json = JSONObject()
            .put(KEY_VERSION, 1)
            .put(KEY_SALT, b64e(salt))
            .put(KEY_ITER, iterations)
            .put(KEY_WRAPPED, b64e(wrapped))
            .put(KEY_ATTEMPTS, 0)
        // The PIN was just typed (setup, or the change-PIN flow after verifying the old one).
        putPinStamp(json)
        store.writeDurably(json.toString())
    }

    private fun setAttempts(json: JSONObject, attempts: Int) {
        json.put(KEY_ATTEMPTS, attempts)
        store.writeDurably(json.toString())
    }

    /** Starts a wait of [windowMs] from now. Records both clocks: the wall clock covers a reboot. */
    private fun writeLockout(json: JSONObject, windowMs: Long) {
        val now = clock.read()
        json.put(KEY_LOCK_UNTIL_ELAPSED, now.elapsedMs + windowMs)
            .put(KEY_LOCK_UNTIL_WALL, now.wallMs + windowMs)
            .put(KEY_LOCK_SET_ELAPSED, now.elapsedMs)
            .put(KEY_LOCK_BOOT, now.bootCount)
            .put(KEY_LOCK_WINDOW, windowMs)
        store.writeDurably(json.toString())
    }

    private fun readLockout(json: JSONObject): LockoutStamp? {
        if (!json.has(KEY_LOCK_WINDOW)) return null
        return LockoutStamp(
            untilElapsedMs = json.getLong(KEY_LOCK_UNTIL_ELAPSED),
            untilWallMs = json.getLong(KEY_LOCK_UNTIL_WALL),
            setElapsedMs = json.getLong(KEY_LOCK_SET_ELAPSED),
            bootCount = json.getInt(KEY_LOCK_BOOT),
            windowMs = json.getLong(KEY_LOCK_WINDOW),
        )
    }

    private fun putPinStamp(json: JSONObject) {
        val now = clock.read()
        json.put(KEY_PIN_ELAPSED, now.elapsedMs).put(KEY_PIN_BOOT, now.bootCount)
    }

    /** Missing before 0.7.9, so the first launch after an update asks for the PIN once. */
    private fun readPinStamp(json: JSONObject): PinStamp? {
        if (!json.has(KEY_PIN_ELAPSED)) return null
        return PinStamp(json.getLong(KEY_PIN_ELAPSED), json.getInt(KEY_PIN_BOOT))
    }

    /** A good PIN: count back to zero, any lockout gone, and the time noted for biometric eligibility. */
    private fun clearAfterGoodPin(json: JSONObject) {
        json.put(KEY_ATTEMPTS, 0)
        listOf(KEY_LOCK_UNTIL_ELAPSED, KEY_LOCK_UNTIL_WALL, KEY_LOCK_SET_ELAPSED, KEY_LOCK_BOOT, KEY_LOCK_WINDOW)
            .forEach(json::remove)
        putPinStamp(json)
        store.writeDurably(json.toString())
    }

    private fun b64e(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    private fun b64d(text: String): ByteArray = Base64.getDecoder().decode(text)

    private companion object {
        const val FILE_NAME = "vault.json"
        const val KEK_ALIAS = "tryst_vault_kek"
        const val DEK_BYTES = 32
        const val SALT_BYTES = 16

        const val KEY_VERSION = "v"
        const val KEY_SALT = "salt"
        const val KEY_ITER = "iter"
        const val KEY_WRAPPED = "wrapped"
        const val KEY_ATTEMPTS = "attempts"

        // Added in 0.7.9, all optional: an older file simply lacks them.
        const val KEY_LOCK_UNTIL_ELAPSED = "lockUntilElapsed"
        const val KEY_LOCK_UNTIL_WALL = "lockUntilWall"
        const val KEY_LOCK_SET_ELAPSED = "lockSetElapsed"
        const val KEY_LOCK_BOOT = "lockBoot"
        const val KEY_LOCK_WINDOW = "lockWindow"
        const val KEY_PIN_ELAPSED = "pinElapsed"
        const val KEY_PIN_BOOT = "pinBoot"
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
