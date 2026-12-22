package com.sbro.emucorea.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.AfterClass
import org.junit.BeforeClass
import android.view.KeyEvent
import com.sbro.emucorea.data.GamepadBindingRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadManagerTest {
    @Test
    fun explicitAssignmentMovesSelectedControllerToPlayerOne() {
        val assignments = GamepadManager.assignConnectedGamepadSlots(
            previousAssignments = emptyMap(),
            connectedDeviceIds = listOf(41, 72),
            singleGamepadReplacesTouch = true,
            deviceKeysByDeviceId = mapOf(41 to "xbox", 72 to "mangmi"),
            padDeviceKeys = mapOf(0 to "mangmi")
        )

        assertEquals(linkedMapOf(72 to 0), assignments)
    }

    @Test
    fun explicitAssignmentOverridesExternalControllerPriority() {
        val assignments = GamepadManager.assignConnectedGamepadSlots(
            previousAssignments = emptyMap(),
            connectedDeviceIds = listOf(41, 72),
            singleGamepadReplacesTouch = true,
            preferExternalGamepadAsPlayerOne = true,
            externalDeviceIds = setOf(72),
            deviceKeysByDeviceId = mapOf(41 to "built-in", 72 to "external"),
            padDeviceKeys = mapOf(0 to "built-in")
        )

        assertEquals(linkedMapOf(41 to 0), assignments)
    }

    @Test
    fun unsupportedPlayerTwoAssignmentIsIgnoredForPsp() {
        val assignments = GamepadManager.assignConnectedGamepadSlots(
            previousAssignments = emptyMap(),
            connectedDeviceIds = listOf(41, 72),
            singleGamepadReplacesTouch = true,
            deviceKeysByDeviceId = mapOf(41 to "a", 72 to "b"),
            padDeviceKeys = mapOf(1 to "a")
        )

        assertEquals(linkedMapOf(41 to 0), assignments)
    }

    @Test
    fun ignoredControllerIsExcludedFromSlots() {
        val assignments = GamepadManager.assignConnectedGamepadSlots(
            previousAssignments = emptyMap(),
            connectedDeviceIds = listOf(41, 72),
            singleGamepadReplacesTouch = true,
            deviceKeysByDeviceId = mapOf(41 to "xbox", 72 to "mangmi"),
            ignoredDeviceKeys = setOf("xbox")
        )

        assertEquals(linkedMapOf(72 to 0), assignments)
    }

    @Test
    fun explicitAssignmentOfDisconnectedControllerFallsBackToAutomatic() {
        val assignments = GamepadManager.assignConnectedGamepadSlots(
            previousAssignments = emptyMap(),
            connectedDeviceIds = listOf(41, 72),
            singleGamepadReplacesTouch = true,
            deviceKeysByDeviceId = mapOf(41 to "a", 72 to "b"),
            padDeviceKeys = mapOf(0 to "disconnected")
        )

        assertEquals(linkedMapOf(41 to 0), assignments)
    }

    @Test
    fun ignoredExplicitControllerFallsBackToRemainingDevice() {
        val assignments = GamepadManager.assignConnectedGamepadSlots(
            previousAssignments = emptyMap(),
            connectedDeviceIds = listOf(41, 72),
            singleGamepadReplacesTouch = true,
            deviceKeysByDeviceId = mapOf(41 to "a", 72 to "b"),
            padDeviceKeys = mapOf(0 to "a"),
            ignoredDeviceKeys = setOf("a")
        )

        assertEquals(linkedMapOf(72 to 0), assignments)
    }

    @Test
    fun explicitPlayerOneAssignmentWinsInTouchPlusGamepadMode() {
        val assignments = GamepadManager.assignConnectedGamepadSlots(
            previousAssignments = emptyMap(),
            connectedDeviceIds = listOf(41),
            singleGamepadReplacesTouch = false,
            deviceKeysByDeviceId = mapOf(41 to "xbox"),
            padDeviceKeys = mapOf(0 to "xbox")
        )

        assertEquals(linkedMapOf(41 to 0), assignments)
    }

    @Test
    fun keepingTouchControlsVisibleDoesNotMovePhysicalControllerOffPspPort() {
        assertEquals(linkedMapOf(41 to 0), GamepadManager.assignConnectedGamepadSlots(
            previousAssignments = emptyMap(),
            connectedDeviceIds = listOf(41),
            singleGamepadReplacesTouch = false
        ))
    }
    @Test
    fun timeControlsCanBeRemappedWithoutLosingStartAndSelect() {
        val bindings = mapOf(GamepadManager.ACTION_FAST_FORWARD to 96, GamepadManager.ACTION_REWIND to 97)
        assertEquals(GamepadManager.ACTION_FAST_FORWARD, GamepadManager.resolveMappedActionIdForKeyCode(96, bindings))
        assertEquals(GamepadManager.ACTION_REWIND, GamepadManager.resolveMappedActionIdForKeyCode(97, bindings))
        assertEquals("start", GamepadManager.resolveMappedActionIdForKeyCode(108, bindings))
        assertEquals("select", GamepadManager.resolveMappedActionIdForKeyCode(109, bindings))
        assertEquals("cross", GamepadManager.resolveMappedActionIdForKeyCode(96, emptyMap()))
    }

    @Test
    fun stickDirectionActionsAreMappableToPhysicalButtons() {
        val actions = GamepadManager.mappableButtonActions().associateBy { it.id }

        assertEquals(110, actions.getValue("left_stick_up").padKey)
        assertEquals(112, actions.getValue("left_stick_down").padKey)
        assertEquals(113, actions.getValue("left_stick_left").padKey)
        assertEquals(111, actions.getValue("left_stick_right").padKey)
        assertEquals(120, actions.getValue("right_stick_up").padKey)
        assertEquals(122, actions.getValue("right_stick_down").padKey)
        assertEquals(123, actions.getValue("right_stick_left").padKey)
        assertEquals(121, actions.getValue("right_stick_right").padKey)

        val bindings = GamepadBindingRules.assign(
            emptyMap(),
            "left_stick_up",
            KeyEvent.KEYCODE_DPAD_UP
        )
        assertEquals(
            "left_stick_up",
            GamepadManager.resolveMappedActionIdForKeyCode(KeyEvent.KEYCODE_DPAD_UP, bindings)
        )
    }

    @Test
    fun bindingAStickDirectionReplacesTheButtonOnItsOldAction() {
        val bindings = GamepadBindingRules.assign(
            mapOf("square" to KeyEvent.KEYCODE_BUTTON_X),
            "right_stick_right",
            KeyEvent.KEYCODE_BUTTON_X
        )

        assertNull(bindings["square"])
        assertEquals(
            "right_stick_right",
            GamepadManager.resolveMappedActionIdForKeyCode(KeyEvent.KEYCODE_BUTTON_X, bindings)
        )
    }

    @Test
    fun paddlesAndScanCodeOnlyKeysHaveBindingCodesOfTheirOwn() {
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, GamepadManager.physicalKeyCode(KeyEvent.KEYCODE_BUTTON_A, 304))
        val paddle = GamepadManager.physicalKeyCode(KeyEvent.KEYCODE_UNKNOWN, 0x2c4)
        assertTrue(GamepadManager.isScanButtonCode(paddle))
        assertEquals("cross", GamepadManager.resolveMappedActionIdForKeyCode(paddle, mapOf("cross" to paddle)))
        assertNull(GamepadManager.resolveMappedActionIdForKeyCode(paddle, emptyMap()))
        assertTrue(GamepadManager.isAxisButtonCode(GamepadManager.axisButtonCode(32)))
    }

    @Test
    fun anAxisCountsAsAButtonOnlyWhenItIsPushedFromRest() {
        assertTrue(GamepadManager.axisButtonPressed(baseline = 0f, value = 0.8f))
        assertFalse("rests at its end", GamepadManager.axisButtonPressed(baseline = 1f, value = 1f))
        assertFalse(GamepadManager.axisButtonPressed(baseline = 0f, value = 0.5f))
    }

    @Test
    fun aKeyWithoutANameSentWithATriggerMeansTheTrigger() {
        assertEquals(null, GamepadManager.capturedTrigger(0.3f, 0f, unnamedKeyPressed = false))
        assertEquals(true, GamepadManager.capturedTrigger(0.7f, 0f, unnamedKeyPressed = false))
        assertEquals(true, GamepadManager.capturedTrigger(0.01f, 0f, unnamedKeyPressed = true))
        assertEquals(false, GamepadManager.capturedTrigger(0f, 0.01f, unnamedKeyPressed = true))
        assertEquals(null, GamepadManager.capturedTrigger(0f, 0f, unnamedKeyPressed = true))
    }

    @Test
    fun systemKeysAreNeverBound() {
        for (key in listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_VOLUME_UP)) {
            assertTrue(GamepadManager.isReservedSystemKey(key))
        }
        assertFalse(GamepadManager.isReservedSystemKey(KeyEvent.KEYCODE_BUTTON_A))
    }

    private companion object {
        // GamepadManager builds its scope on Dispatchers.Main when the class loads. On the plain
        // JVM, kotlinx-coroutines-test (pulled in by the Compose UI test library) only provides
        // Main once one is set, so set one for this class.
        @OptIn(ExperimentalCoroutinesApi::class)
        @JvmStatic @BeforeClass fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

        @OptIn(ExperimentalCoroutinesApi::class)
        @JvmStatic @AfterClass fun resetMainDispatcher() = Dispatchers.resetMain()
    }
}
