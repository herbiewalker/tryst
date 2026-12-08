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
@file:OptIn(ExperimentalComposeUiApi::class)

package app.tryst.ui.common

import android.view.inputmethod.EditorInfo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What the keyboard is told when a field inside [PrivateKeyboard] takes focus. */
@RunWith(AndroidJUnit4::class)
class PrivateKeyboardTest {

    @get:Rule
    val compose = createComposeRule()

    private var seen: EditorInfo? = null

    /** Sits outside [PrivateKeyboard], so it receives the request as the keyboard would. */
    @Composable
    private fun Capturing(content: @Composable () -> Unit) {
        InterceptPlatformTextInput(
            interceptor = { request, _ ->
                seen = EditorInfo().also { request.createInputConnection(it) }
                awaitCancellation() // never open the real keyboard
            },
        ) { PrivateKeyboard(content) }
    }

    private fun assertFieldForbidsLearning() {
        compose.onNodeWithTag(FIELD).performClick()
        compose.waitUntil(TIMEOUT_MS) { seen != null }
        assertTrue(seen!!.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0)
    }

    @Test
    fun textField_forbidsLearning() {
        compose.setContent { Capturing { TextField(value = "", onValueChange = {}, modifier = Modifier.testTag(FIELD)) } }
        assertFieldForbidsLearning()
    }

    @Test
    fun textFieldInADialog_forbidsLearning() {
        compose.setContent {
            Capturing {
                AlertDialog(
                    onDismissRequest = {},
                    confirmButton = {},
                    text = { TextField(value = "", onValueChange = {}, modifier = Modifier.testTag(FIELD)) },
                )
            }
        }
        assertFieldForbidsLearning()
    }

    private companion object {
        const val FIELD = "field"
        const val TIMEOUT_MS = 5_000L
    }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
