package com.sbro.emucorea.ui.common

import android.view.KeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** With the gamepad on a slider, left and right change its value; up and down still leave it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class GamepadSliderTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun leftAndRightChangeTheFocusedSlider() {
        var value by mutableFloatStateOf(50f)
        compose.setContent {
            ProvideGamepadUiNavigation()
            Column {
                SyncedSlider(value, { value = it }, valueRange = 0f..100f, steps = 9, modifier = Modifier.testTag("slider"))
                TextButton(onClick = {}, modifier = Modifier.testTag("button")) { Text("next") }
            }
        }
        compose.onNodeWithTag("slider").performSemanticsAction(SemanticsActions.RequestFocus)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(60f, value, 0.01f)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(40f, value, 0.01f)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("the slider let go of left and right", 40f, value, 0.01f)
    }

    private fun press(key: Int) {
        compose.runOnIdle { GamepadUiInputRouter.handleKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key)) }
        compose.waitForIdle()
    }
}
