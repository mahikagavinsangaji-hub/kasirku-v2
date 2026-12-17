package com.example

import android.app.Application
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.domain.model.KeepScreenOnMode
import com.example.ui.components.KeepScreenOnDuringTransaction
import com.example.ui.components.ProvideKeepScreenOnPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class KeepScreenOnTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun hasKeepScreenOnFlag(): Boolean =
        (composeRule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0

    private fun pumpCompose() {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        composeRule.waitForIdle()
        repeat(3) {
            composeRule.mainClock.advanceTimeByFrame()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun `keep screen on activates only on active transaction or scanner surfaces by default and respects settings modes`() {
        composeRule.mainClock.autoAdvance = false
        var mode by mutableStateOf(KeepScreenOnMode.TRANSACTION_ONLY)
        var inPosScreen by mutableStateOf(false)
        var inScannerDialog by mutableStateOf(false)

        composeRule.setContent {
            ProvideKeepScreenOnPolicy(mode = mode) {
                if (inPosScreen) {
                    KeepScreenOnDuringTransaction()
                }
                if (inScannerDialog) {
                    KeepScreenOnDuringTransaction()
                }
            }
        }
        pumpCompose()

        // Default outside POS/Checkout/Scanner: screen timeout allowed
        assertFalse(hasKeepScreenOnFlag())

        // Enter POS screen: keep screen on activates
        inPosScreen = true
        pumpCompose()
        assertTrue(hasKeepScreenOnFlag())

        // Open nested scanner dialog inside POS, then dismiss only scanner dialog: stays ON
        inScannerDialog = true
        pumpCompose()
        assertTrue(hasKeepScreenOnFlag())

        inScannerDialog = false
        pumpCompose()
        assertTrue(hasKeepScreenOnFlag())

        // Exit POS screen: clears FLAG_KEEP_SCREEN_ON
        inPosScreen = false
        pumpCompose()
        assertFalse(hasKeepScreenOnFlag())

        // ALWAYS keeps screen on everywhere
        mode = KeepScreenOnMode.ALWAYS
        pumpCompose()
        assertTrue(hasKeepScreenOnFlag())

        // OFF disables keep screen on even inside POS/Scanner
        mode = KeepScreenOnMode.OFF
        inPosScreen = true
        inScannerDialog = true
        pumpCompose()
        assertFalse(hasKeepScreenOnFlag())
    }
}
