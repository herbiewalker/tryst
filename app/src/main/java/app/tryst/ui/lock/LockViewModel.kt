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
package app.tryst.ui.lock

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tryst.R
import app.tryst.core.security.LockedOutException
import app.tryst.core.security.VaultStatus
import app.tryst.core.security.VaultWipedException
import app.tryst.core.security.WrongPinException
import app.tryst.core.session.LockState
import app.tryst.core.session.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.crypto.Cipher
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class LockViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val session: SessionManager,
) : ViewModel() {

    val state: StateFlow<LockState> = session.state

    var error by mutableStateOf<String?>(null)
        private set

    var busy by mutableStateOf(false)
        private set

    fun setupPin(pin: String) {
        viewModelScope.launch {
            busy = true
            error = null
            try {
                session.setupPin(pin)
            } catch (e: Exception) {
                error = context.getString(R.string.lock_error_setup_failed, e.message)
            } finally {
                busy = false
            }
        }
    }

    /** Wrong-PIN count, lockout and biometric eligibility, as of the last [refreshStatus]. */
    var status by mutableStateOf(VaultStatus.NONE)
        private set

    /** Milliseconds left before the PIN pad accepts input again; 0 when it does. Ticks while locked out. */
    var lockoutRemainingMs by mutableLongStateOf(0L)
        private set

    private var countdown: Job? = null

    /**
     * Re-reads the vault state. Call when the lock screen appears and after every try. Starts the
     * countdown when a lockout is running, and returns the fresh status.
     */
    fun refreshStatus(): VaultStatus {
        val fresh = session.vaultStatus()
        status = fresh
        startCountdown(fresh.lockoutRemainingMs)
        return fresh
    }

    private fun startCountdown(remainingMs: Long) {
        countdown?.cancel()
        lockoutRemainingMs = remainingMs
        if (remainingMs <= 0L) return
        val end = SystemClock.elapsedRealtime() + remainingMs
        countdown = viewModelScope.launch {
            while (true) {
                val left = end - SystemClock.elapsedRealtime()
                if (left <= 0L) break
                lockoutRemainingMs = left
                delay(COUNTDOWN_TICK_MS)
            }
            lockoutRemainingMs = 0L
            error = null // the old "Incorrect PIN" no longer applies once the pad is usable again
        }
    }

    fun unlock(pin: String) {
        if (lockoutRemainingMs > 0L) return
        viewModelScope.launch {
            busy = true
            error = null
            try {
                session.unlockWithPin(pin)
            } catch (e: WrongPinException) {
                error = context.getString(R.string.lock_error_wrong_pin, e.attemptsRemaining)
            } catch (e: LockedOutException) {
                startCountdown(e.remainingMs)
            } catch (e: VaultWipedException) {
                error = context.getString(R.string.lock_error_wiped)
            } catch (e: Exception) {
                error = context.getString(R.string.lock_error_unlock_failed, e.message)
            } finally {
                // After a good unlock the lock screen is already gone and this is a cheap no-op read.
                if (error != null || lockoutRemainingMs > 0L) refreshStatus()
                busy = false
            }
        }
    }

    fun lock() = session.lock()

    fun reportError(message: String?) {
        error = message
    }

    /** Verify the current PIN (off-main; PBKDF2). For the change-PIN flow's first step. */
    fun verifyCurrentPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            busy = true
            val ok = withContext(Dispatchers.IO) { session.verifyCurrentPin(pin) }
            busy = false
            onResult(ok)
        }
    }

    /** Re-wrap the vault under a new PIN (verifies [current] first). [onResult] true on success. */
    fun changePin(current: String, new: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            busy = true
            val ok = withContext(Dispatchers.IO) { session.changePin(current, new) }
            busy = false
            onResult(ok)
        }
    }

    // --- Biometric ---------------------------------------------------------------------

    fun isBiometricEnabled(): Boolean = session.isBiometricEnabled()

    fun canUseBiometrics(): Boolean = session.canUseBiometrics()

    fun biometricEncryptCipher(): Cipher = session.biometricEncryptCipher()

    fun biometricDecryptCipher(): Cipher = session.biometricDecryptCipher()

    /** Called when the biometric key was invalidated (e.g. fingerprints changed). */
    fun onBiometricInvalidated() {
        session.disableBiometric()
        error = context.getString(R.string.lock_error_biometric_changed)
    }

    /** Store the DEK under a freshly authenticated cipher. Returns true on success. */
    fun enableBiometric(authenticatedCipher: Cipher): Boolean = try {
        session.enableBiometric(authenticatedCipher)
        error = null
        true
    } catch (e: Exception) {
        error = context.getString(R.string.lock_error_biometric_enable_failed, e.message)
        false
    }

    fun disableBiometric() = session.disableBiometric()

    fun deleteAllData() = session.deleteAllData()

    private companion object {
        const val COUNTDOWN_TICK_MS = 250L
    }

    fun unlockWithBiometric(authenticatedCipher: Cipher) {
        viewModelScope.launch {
            busy = true
            error = null
            try {
                session.unlockWithBiometric(authenticatedCipher)
            } catch (e: Exception) {
                error = context.getString(R.string.lock_error_biometric_unlock_failed, e.message)
            } finally {
                busy = false
            }
        }
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
