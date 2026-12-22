package com.sbro.emucorea.ui.common

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Window
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import com.sbro.emucorea.core.KeyboardMouseManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** What is pressed while a dialog is open reaches the binding that waits for it, not only the activity. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class BindingCaptureWindowTest {
    @get:Rule val rule = createComposeRule()
    private var captured: Int? = null

    @After fun tearDown() = KeyboardMouseManager.cancelBindingCapture()

    private fun dialogWindow(): Window {
        rule.setContent {
            MaterialTheme { SettingsStyledDialog("Title", "App", Icons.Rounded.Gamepad, onDismissRequest = {}) {} }
        }
        rule.waitForIdle()
        return ShadowDialog.getLatestDialog().window!!
    }

    private fun down(source: Int, buttons: Int): MotionEvent = MotionEvent.obtain(
        0L, 0L, MotionEvent.ACTION_DOWN, 1,
        arrayOf(MotionEvent.PointerProperties().apply { id = 0 }), arrayOf(MotionEvent.PointerCoords()),
        0, buttons, 1f, 1f, 0, 0, source, 0
    )

    @Test fun aKeyIsCapturedButBackAndVolumeAreNot() {
        val callback = dialogWindow().callback
        rule.runOnUiThread {
            KeyboardMouseManager.startKeyboardBindingCapture(0, "cross") { captured = it }
            assertFalse(callback.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)))
            callback.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
            assertNull(captured)
            assertTrue(callback.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_K)))
        }
        assertEquals(KeyEvent.KEYCODE_K, captured)
    }

    @Test fun aMouseButtonIsCapturedButAFingerIsNot() {
        val callback = dialogWindow().callback
        rule.runOnUiThread {
            KeyboardMouseManager.startMouseBindingCapture(0, "cross") { captured = it }
            callback.dispatchTouchEvent(down(InputDevice.SOURCE_TOUCHSCREEN, 0))
            assertNull(captured)
            assertTrue(callback.dispatchTouchEvent(down(InputDevice.SOURCE_MOUSE, MotionEvent.BUTTON_SECONDARY)))
        }
        assertTrue(captured != null)
    }
}
