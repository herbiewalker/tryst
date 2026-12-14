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
package app.tryst.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Password
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tryst.R
import app.tryst.ui.common.SingleSelectChips
import app.tryst.ui.gallery.GallerySettingsViewModel
import app.tryst.ui.lock.BiometricPromptHelper
import app.tryst.ui.lock.LockViewModel
import app.tryst.ui.lock.findFragmentActivity

// Auto-lock delay options (ms). 0 = lock immediately on background (default, strongest privacy).
private const val AUTO_LOCK_30S = 30_000L
private const val AUTO_LOCK_1M = 60_000L
private const val AUTO_LOCK_5M = 300_000L
private val AUTO_LOCK_OPTIONS = listOf(0L, AUTO_LOCK_30S, AUTO_LOCK_1M, AUTO_LOCK_5M)

// Grace choices for the two Photos gates, in seconds. 0 = ask again every time you leave the tab.
private val PHOTO_GRACE_OPTIONS = listOf(0, 15, 30, 60, 300)

/** Settings → Security and privacy: how the app locks, and the extra gates on the Photos tab. */
@Composable
fun SecuritySettingsScreen(onBack: () -> Unit, onChangePin: () -> Unit) {
    SettingsPage(title = stringResource(R.string.settings_security), onBack = onBack) {
        SettingsRow(icon = Icons.Filled.Password, title = stringResource(R.string.settings_change_pin), onClick = onChangePin)
        Hint(stringResource(R.string.settings_pin_wipe_hint))
        AutoLockChoice()
        BiometricSetting()
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        PhotoPrivacy()
    }
}

@Composable
private fun AutoLockChoice(viewModel: GeneralSettingsViewModel = hiltViewModel()) {
    val autoLockMs by viewModel.autoLockTimeoutMs.collectAsStateWithLifecycle()
    val immediately = stringResource(R.string.settings_autolock_immediate)
    val after30s = stringResource(R.string.settings_autolock_30s)
    val after1m = stringResource(R.string.settings_autolock_1m)
    val after5m = stringResource(R.string.settings_autolock_5m)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.settings_autolock), style = MaterialTheme.typography.bodyLarge)
        SingleSelectChips(
            options = AUTO_LOCK_OPTIONS,
            selected = autoLockMs,
            label = {
                when (it) {
                    AUTO_LOCK_30S -> after30s
                    AUTO_LOCK_1M -> after1m
                    AUTO_LOCK_5M -> after5m
                    else -> immediately
                }
            },
            onSelect = { viewModel.setAutoLockTimeoutMs(it) },
        )
        Hint(stringResource(R.string.settings_autolock_desc))
    }
}

@Composable
private fun BiometricSetting(viewModel: LockViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val available = remember { viewModel.canUseBiometrics() }
    var enabled by remember { mutableStateOf(viewModel.isBiometricEnabled()) }
    val promptTitle = stringResource(R.string.settings_biometric_enable)
    val promptSubtitle = stringResource(R.string.settings_biometric_enable_subtitle)
    val errorFormat = stringResource(R.string.settings_biometric_error)

    if (!available) {
        Hint(stringResource(R.string.settings_biometric_unavailable))
        return
    }
    SettingsToggleRow(
        title = stringResource(R.string.settings_biometric_switch),
        description = stringResource(R.string.settings_biometric_switch_desc),
        checked = enabled,
        onCheckedChange = { wanted ->
            if (!wanted) {
                viewModel.disableBiometric()
                enabled = false
                return@SettingsToggleRow
            }
            val cipher = try {
                viewModel.biometricEncryptCipher()
            } catch (e: Exception) {
                viewModel.reportError(errorFormat.format(e.message))
                return@SettingsToggleRow
            }
            // The switch only moves once the fingerprint is confirmed.
            BiometricPromptHelper.authenticate(
                activity = activity,
                cipher = cipher,
                title = promptTitle,
                subtitle = promptSubtitle,
                onSuccess = { authed -> if (viewModel.enableBiometric(authed)) enabled = true },
                onError = { viewModel.reportError(it) },
                onCancel = { },
            )
        },
    )
    viewModel.error?.let {
        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PhotoPrivacy(viewModel: GallerySettingsViewModel = hiltViewModel()) {
    val blur by viewModel.blurUntilRevealed.collectAsStateWithLifecycle()
    val blurGrace by viewModel.blurGraceSeconds.collectAsStateWithLifecycle()
    val requireReauth by viewModel.requireReauthForPhotos.collectAsStateWithLifecycle()
    val reauthGrace by viewModel.reauthGraceSeconds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val canReauth = remember { BiometricPromptHelper.canConfirmPresence(context) }

    Text(stringResource(R.string.settings_photos), style = MaterialTheme.typography.titleMedium)
    SettingsToggleRow(
        title = stringResource(R.string.gallery_blur_setting),
        description = stringResource(R.string.gallery_blur_setting_desc),
        checked = blur,
        onCheckedChange = viewModel::setBlurUntilRevealed,
    )
    // Only shown while the gate is on, so it never looks configurable to no effect.
    if (blur) {
        GraceChoice(
            title = stringResource(R.string.gallery_blur_grace_title),
            description = stringResource(R.string.gallery_blur_grace_desc),
            selected = blurGrace,
            onSelect = viewModel::setBlurGraceSeconds,
        )
    }
    // With no biometric and no screen lock there is nothing to ask for, so the toggle would be a lie.
    if (canReauth) {
        SettingsToggleRow(
            title = stringResource(R.string.gallery_reauth_setting),
            description = stringResource(R.string.gallery_reauth_setting_desc),
            checked = requireReauth,
            onCheckedChange = viewModel::setRequireReauthForPhotos,
        )
        if (requireReauth) {
            GraceChoice(
                title = stringResource(R.string.gallery_reauth_grace_title),
                description = stringResource(R.string.gallery_reauth_grace_desc),
                selected = reauthGrace,
                onSelect = viewModel::setReauthGraceSeconds,
            )
        }
    }
}

@Composable
private fun GraceChoice(title: String, description: String, selected: Int, onSelect: (Int) -> Unit) {
    val immediately = stringResource(R.string.gallery_blur_grace_immediate)
    val after15s = stringResource(R.string.gallery_blur_grace_15s)
    val after30s = stringResource(R.string.gallery_blur_grace_30s)
    val after1m = stringResource(R.string.gallery_blur_grace_1m)
    val after5m = stringResource(R.string.gallery_blur_grace_5m)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        SingleSelectChips(
            options = PHOTO_GRACE_OPTIONS,
            selected = selected,
            label = {
                when (it) {
                    15 -> after15s
                    30 -> after30s
                    60 -> after1m
                    300 -> after5m
                    else -> immediately
                }
            },
            onSelect = onSelect,
        )
        Hint(description)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
