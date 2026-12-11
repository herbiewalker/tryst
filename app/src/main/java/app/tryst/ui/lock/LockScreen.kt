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

import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tryst.R

/** Unlock screen: biometric (if enabled) with a PIN fallback always available. */
@Composable
fun LockScreen(viewModel: LockViewModel) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    // Read the vault state fresh each time this screen appears (wrong-PIN count, lockout, biometric allowed).
    val initialStatus = remember { viewModel.refreshStatus() }
    val biometricAvailable = remember { viewModel.isBiometricEnabled() && viewModel.canUseBiometrics() }
    // Biometric is only offered soon after a PIN entry and within the same boot (RV-S6).
    val biometricReady = biometricAvailable && viewModel.status.biometricEligible
    val status = viewModel.status
    val lockedMs = viewModel.lockoutRemainingMs
    val biometricUnavailable = stringResource(R.string.lock_biometric_unavailable)
    val biometricTitle = stringResource(R.string.lock_biometric_title)
    val biometricSubtitle = stringResource(R.string.lock_biometric_subtitle)

    fun launchBiometric() {
        val cipher = try {
            viewModel.biometricDecryptCipher()
        } catch (e: KeyPermanentlyInvalidatedException) {
            viewModel.onBiometricInvalidated()
            return
        } catch (e: Exception) {
            viewModel.reportError(biometricUnavailable)
            return
        }
        BiometricPromptHelper.authenticate(
            activity = activity,
            cipher = cipher,
            title = biometricTitle,
            subtitle = biometricSubtitle,
            onSuccess = { authed -> viewModel.unlockWithBiometric(authed) },
            onError = { viewModel.reportError(it) },
            onCancel = { /* user chose PIN */ },
        )
    }

    // Offer biometric automatically when arriving at the lock screen.
    LaunchedEffect(Unit) {
        if (biometricAvailable && initialStatus.biometricEligible) launchBiometric()
    }

    val subtitle = when {
        viewModel.busy -> stringResource(R.string.lock_unlocking)
        status.showEraseWarning ->
            pluralStringResource(R.plurals.lock_warning_erase, status.attemptsRemaining, status.attemptsRemaining)
        else -> stringResource(R.string.lock_pin_subtitle)
    }
    val countdown = if (lockedMs > 0L) stringResource(R.string.lock_locked_out, formatCountdown(lockedMs)) else null

    Box(modifier = Modifier.fillMaxSize()) {
        PinPad(
            title = stringResource(R.string.lock_pin_title),
            subtitle = subtitle,
            error = viewModel.error,
            notice = countdown,
            busy = viewModel.busy,
            enabled = !viewModel.busy && lockedMs <= 0L,
            onPinComplete = { entered -> viewModel.unlock(entered) },
        )
        val bottomModifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
        if (biometricReady) {
            TextButton(onClick = { launchBiometric() }, modifier = bottomModifier) {
                Text(stringResource(R.string.lock_use_biometric))
            }
        } else if (biometricAvailable) {
            Text(
                text = stringResource(R.string.lock_biometric_needs_pin),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = bottomModifier,
            )
        }
    }
}

/** Whole seconds, rounded up, as m:ss. */
private fun formatCountdown(ms: Long): String {
    val seconds = (ms + 999L) / 1000L
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
