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
import android.os.SystemClock
import app.tryst.core.prefs.GeneralPreferences
import app.tryst.core.security.BiometricVault
import app.tryst.core.security.SessionKeys
import app.tryst.core.security.Vault
import app.tryst.core.security.VaultStatus
import app.tryst.core.security.VaultWipedException
import app.tryst.data.db.TrystDatabase
import app.tryst.data.db.TrystDatabaseFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.crypto.Cipher
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Owns the unlock lifecycle and the in-memory key/database. While locked, the DEK is not in
 * memory and the database does not exist. Unlock derives the keys, opens the DB, and flips to
 * [LockState.Unlocked]; [lock] closes the DB and zeroes the DEK.
 */
@Singleton
class SessionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vault: Vault,
    private val databaseFactory: TrystDatabaseFactory,
    private val biometricVault: BiometricVault,
    private val generalPreferences: GeneralPreferences,
) {
    // Drives the delayed auto-lock when a non-zero timeout is configured. Process-scoped so the timer
    // survives the app being backgrounded (and dies with the process, which loses the keys anyway).
    private val lockScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var pendingLock: Job? = null
    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<LockState> = _state.asStateFlow()

    private val _closedSessions = MutableStateFlow(0)

    /** Counts sessions that have fully closed (database shut, keys zeroed). Session-scoped UI state clears on it. */
    val closedSessions: StateFlow<Int> = _closedSessions.asStateFlow()

    @Volatile private var dek: ByteArray? = null

    @Volatile private var db: TrystDatabase? = null

    private var mediaKeyCache: ByteArray? = null

    // Work in flight (see withSession). A lock asked for meanwhile flips the state at once and finishes when it ends.
    private var inFlight = 0
    private var longRunning = 0
    private var lockPending = false
    private var autoLockDeferred = false
    private val beforeLock = LinkedHashSet<suspend () -> Unit>()

    /** When to lock after a trip to the background. Elapsed realtime, so time asleep counts. */
    private val autoLock = AutoLockPolicy { SystemClock.elapsedRealtime() }

    /** The open database. Throws if accessed while locked. */
    fun database(): TrystDatabase = db ?: error("Database accessed while locked")

    /**
     * Media encryption key for the current session. Throws if locked. Derived once per session and cached, so the
     * key is one array to zero on lock instead of a fresh copy per photo (RV-S10). Callers must not modify it.
     */
    @Synchronized
    fun mediaKey(): ByteArray = mediaKeyCache ?: SessionKeys.mediaKey(dek ?: error("Locked")).also { mediaKeyCache = it }

    /** First-run: create the vault with [pin] and open a session. */
    suspend fun setupPin(pin: String) = withContext(Dispatchers.IO) {
        // Remove any stale DB / biometric blob left by a previously wiped vault.
        databaseFactory.deleteDatabase()
        biometricVault.disable()
        openSession(vault.setup(pin))
    }

    /** Unlock with [pin]. Throws WrongPinException / LockedOutException / VaultWipedException on failure. */
    suspend fun unlockWithPin(pin: String) = withContext(Dispatchers.IO) {
        val unlocked = try {
            vault.unlock(pin)
        } catch (e: VaultWipedException) {
            biometricVault.disable() // the wrapped DEK is gone; biometric is now meaningless
            _state.value = LockState.NeedsSetup
            throw e
        }
        openSession(unlocked)
    }

    /** Wrong-PIN count, lockout left and biometric eligibility, for the lock screen. */
    fun vaultStatus(): VaultStatus = vault.status()

    // --- Biometric unlock (see BiometricVault) -----------------------------------------

    fun isBiometricEnabled(): Boolean = biometricVault.isEnabled()

    fun canUseBiometrics(): Boolean = biometricVault.canUseBiometrics()

    /** Cipher to feed BiometricPrompt when enabling biometric unlock. */
    fun biometricEncryptCipher(): Cipher = biometricVault.encryptCipher()

    /** Cipher to feed BiometricPrompt when unlocking with biometrics. */
    fun biometricDecryptCipher(): Cipher = biometricVault.decryptCipher()

    /** Enable biometric unlock for the current (unlocked) session. */
    fun enableBiometric(authenticatedCipher: Cipher) {
        val currentDek = dek ?: error("Cannot enable biometric while locked")
        biometricVault.store(currentDek, authenticatedCipher)
    }

    fun disableBiometric() = biometricVault.disable()

    /** Verify the current PIN without affecting the self-wipe counter (re-auth for change-PIN). */
    fun verifyCurrentPin(pin: String): Boolean = vault.verifyPin(pin)

    /**
     * Change the app PIN while unlocked: verify [current] (no wipe on a wrong PIN), then re-wrap the
     * **in-memory** DEK under [new]. The session/DB and the biometric wrap (DEK-based, PIN-independent)
     * are untouched. Returns false if the current PIN is wrong or the session isn't unlocked.
     */
    fun changePin(current: String, new: String): Boolean {
        if (!vault.verifyPin(current)) return false
        val currentDek = dek ?: return false
        vault.reprotect(currentDek, new)
        return true
    }

    /** Irreversibly destroy ALL app data: keys, database, and encrypted media. Returns to setup. */
    @Synchronized
    fun deleteAllData() {
        lockPending = false
        beforeLock.clear()
        mediaKeyCache?.fill(0)
        mediaKeyCache = null
        db?.close()
        db = null
        dek?.fill(0)
        dek = null
        databaseFactory.deleteDatabase()
        biometricVault.disable()
        vault.wipe()
        File(context.filesDir, "media").deleteRecursively()
        clearCaptureCache()
        _state.value = LockState.NeedsSetup
        _closedSessions.value++
    }

    /** Unlock using a BiometricPrompt-authenticated decrypt cipher. */
    suspend fun unlockWithBiometric(authenticatedCipher: Cipher) = withContext(Dispatchers.IO) {
        openSession(biometricVault.recover(authenticatedCipher))
    }

    /**
     * Hold off the very next background auto-lock while we hand off to the OS photo picker or camera
     * (which unavoidably backgrounds us). It only buys a ~5 min grace: stay away longer and Tryst locks.
     */
    fun suppressNextAutoLock() = autoLock.onSuppress()

    /**
     * Called when the app goes to background. Locks immediately by default; with a non-zero auto-lock
     * timeout (Settings → General) or after [suppressNextAutoLock], the lock waits that long instead.
     * The timer only gets the key out of memory sooner: [onAppForegrounded] is what enforces the limit.
     */
    fun onAppBackgrounded() {
        pendingLock?.cancel()
        val lockAfter = autoLock.onBackgrounded(generalPreferences.autoLockTimeoutMs.value)
        if (lockAfter <= 0L) {
            autoLockNow()
        } else {
            pendingLock = lockScope.launch {
                delay(lockAfter)
                autoLockNow()
            }
        }
    }

    /**
     * Called when the app returns to the foreground, before it draws. Locks here if it was away too long,
     * whether or not the timer got to run (a frozen or dozing process doesn't tick).
     */
    fun onAppForegrounded() {
        pendingLock?.cancel()
        pendingLock = null
        if (autoLock.shouldLockOnForeground()) autoLockNow()
    }

    /**
     * Lock the app. The screen flips to the lock screen at once. If saves or restores are in flight (see
     * [withSession]) the database and keys stay open for up to [LOCK_GRACE_MS] so they can finish instead of being
     * cut off half-written; otherwise everything is cleared right here.
     */
    @Synchronized
    fun lock() {
        runBeforeLockTasks()
        if (inFlight == 0) {
            clearSecrets()
            return
        }
        if (lockPending) return
        lockPending = true
        _state.value = if (vault.isInitialized()) LockState.Locked else LockState.NeedsSetup
        lockScope.launch {
            delay(LOCK_GRACE_MS)
            forceClear() // took too long: cut it off rather than leave the keys in memory
        }
    }

    /**
     * Register work that must happen before the database closes, such as deletes still inside their undo window. A
     * lock runs it as work in flight (so within the same [LOCK_GRACE_MS]) and then forgets it. Returns a function
     * that withdraws it.
     */
    @Synchronized
    fun addBeforeLock(task: suspend () -> Unit): () -> Unit {
        beforeLock += task
        return { synchronized(this) { beforeLock -= task } }
    }

    private fun runBeforeLockTasks() {
        if (db == null || lockPending) return
        beforeLock.forEach { task ->
            inFlight++
            // A failure leaves the data as it was; it must never stop the lock.
            lockScope.launch {
                try {
                    runCatching { task() }
                } finally {
                    exit(longRunning = false)
                }
            }
        }
        beforeLock.clear()
    }

    /** Close the database and zero every key. Callers hold the monitor. */
    private fun clearSecrets() {
        lockPending = false
        autoLockDeferred = false
        val wasOpen = db != null
        db?.close()
        db = null
        dek?.fill(0)
        dek = null
        mediaKeyCache?.fill(0)
        mediaKeyCache = null
        _state.value = if (vault.isInitialized()) LockState.Locked else LockState.NeedsSetup
        if (wasOpen) _closedSessions.value++
    }

    @Synchronized
    private fun forceClear() {
        if (lockPending) clearSecrets()
    }

    /**
     * Run [block] as work that needs the open database or keys, such as a save or a delete. A lock asked for while
     * it runs waits for it (up to [LOCK_GRACE_MS]) before closing the database. Throws [SessionLockedException]
     * if the app is already locked, so late work from a screen that was just locked away stops cleanly.
     *
     * With [longRunning] (backup and restore) the background auto-lock is also held off until it ends, then
     * applied. Locking by hand still locks at once, with the same grace period.
     */
    suspend fun <T> withSession(longRunning: Boolean = false, block: suspend () -> T): T {
        enter(longRunning)
        try {
            return block()
        } finally {
            exit(longRunning)
        }
    }

    @Synchronized
    private fun enter(longRunning: Boolean) {
        if (lockPending || db == null) throw SessionLockedException()
        inFlight++
        if (longRunning) this.longRunning++
    }

    @Synchronized
    private fun exit(longRunning: Boolean) {
        inFlight--
        if (longRunning) this.longRunning--
        if (inFlight == 0 && lockPending) {
            clearSecrets()
        } else if (this.longRunning == 0 && autoLockDeferred) {
            autoLockDeferred = false
            lock()
        }
    }

    /** The background auto-lock: holds off while a backup or restore runs, then locks when it ends. */
    @Synchronized
    private fun autoLockNow() {
        if (longRunning > 0) {
            autoLockDeferred = true
        } else {
            lock()
        }
    }

    @Synchronized
    private fun openSession(newDek: ByteArray) {
        if (lockPending) clearSecrets() // an earlier lock was still waiting on work; finish it before reopening
        val database = databaseFactory.create(SessionKeys.databaseKey(newDek))
        database.openHelper.writableDatabase // force-open so a bad key fails here, not later
        dek = newDek
        db = database
        // A camera capture keeps the session open across the OS handoff (auto-lock is suppressed),
        // so any plaintext temp here at unlock time is an orphan from a killed prior session — sweep it.
        clearCaptureCache()
        _state.value = LockState.Unlocked
    }

    /** Delete any plaintext camera captures left in cache (see [app.tryst.ui.common.rememberCameraCapture]). */
    private fun clearCaptureCache() {
        File(context.cacheDir, "captures").deleteRecursively()
    }

    private fun initialState(): LockState = if (vault.isInitialized()) LockState.Locked else LockState.NeedsSetup

    companion object {
        /** How long a lock waits for work in flight before cutting it off. */
        const val LOCK_GRACE_MS = 5_000L
    }
}

/** Thrown by [SessionManager.withSession] when the app is locked, so late work from a locked-away screen stops cleanly. */
class SessionLockedException : IllegalStateException("Locked")

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
