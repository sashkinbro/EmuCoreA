// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.core

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.sbro.emucorea.data.AppPreferences
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign

object GamepadManager {
    data class MappableButtonAction(
        val id: String,
        val padKey: Int?,
        val defaultKeyCodes: List<Int>
    )

    data class GamepadShortcutAction(
        val padIndex: Int,
        val actionId: String
    )

    data class ConnectedGamepad(
        val padIndex: Int,
        val deviceId: Int,
        val name: String
    )

    data class AvailableGamepad(
        val key: String,
        val deviceId: Int,
        val name: String,
        val isExternal: Boolean,
        val padIndex: Int? = null
    )

    private data class BindingCaptureState(
        val padIndex: Int,
        val onCaptured: (Int) -> Unit,
        /** A pressed key without a name that may only repeat a trigger; its release or the trigger decides. */
        var unnamedKey: Int? = null
    )

    private data class AnalogState(
        var prevLeftX: Float = 0f,
        var prevLeftY: Float = 0f,
        var prevRightX: Float = 0f,
        var prevRightY: Float = 0f,
        var prevLT: Float = 0f,
        var prevRT: Float = 0f,
        var prevLTPadKey: Int? = PadKey.L2,
        var prevRTPadKey: Int? = PadKey.R2,
        var prevRightStickYFromTriggers: Float = 0f,
        var prevHatX: Float = 0f,
        var prevHatY: Float = 0f,
        val leftPull: TriggerPull = TriggerPull(),
        val rightPull: TriggerPull = TriggerPull(),
        /** Keys an axis has pressed through [dispatchSyntheticKey] and still has to release. */
        val pressedKeys: MutableSet<Int> = mutableSetOf()
    )

    /** What never changes while a device stays connected. Asking Android again costs a call to another process. */
    private class DeviceProfile(val isController: Boolean, val layout: GamepadLayout?)

    private data class RightStickTriggerReset(
        val padIndex: Int,
        val releaseRightStickY: Boolean,
        val releaseL2PadKey: Int?,
        val releaseR2PadKey: Int?
    )

    private const val MAX_PAD_SLOTS = 1
    const val ACTION_QUICK_SAVE = "quick_save"
    const val ACTION_QUICK_LOAD = "quick_load"
    const val ACTION_FAST_FORWARD = "fast_forward"
    const val ACTION_REWIND = "rewind"
    /** Hotkey-only actions (Select + partner); never bound as plain buttons. */
    const val ACTION_PAUSE = "pause"
    const val ACTION_OPEN_MENU = "open_menu"
    const val ACTION_OPEN_GUIDE = "open_guide"
    // Negative codes stand for scancode-only keys (KEYCODE_UNKNOWN); codes in
    // [AXIS_CODE_BASE, AXIS_CODE_BASE + 0xFFFF] stand for a generic axis pushed past a threshold.
    private const val SCAN_CODE_BASE = 0x10000
    private const val AXIS_CODE_BASE = 0x20000
    private const val AXIS_BUTTON_PRESS = 0.65f
    private const val AXIS_BUTTON_RELEASE = 0.35f
    private const val AXIS_BUTTON_MIN_DELTA = 0.5f
    private const val AXIS_REST_MAX = 0.35f
    private val BINDABLE_BUTTON_AXES = intArrayOf(
        MotionEvent.AXIS_GENERIC_1, MotionEvent.AXIS_GENERIC_2, MotionEvent.AXIS_GENERIC_3,
        MotionEvent.AXIS_GENERIC_4, MotionEvent.AXIS_GENERIC_5, MotionEvent.AXIS_GENERIC_6,
        MotionEvent.AXIS_GENERIC_7, MotionEvent.AXIS_GENERIC_8, MotionEvent.AXIS_GENERIC_9,
        MotionEvent.AXIS_GENERIC_10, MotionEvent.AXIS_GENERIC_11, MotionEvent.AXIS_GENERIC_12,
        MotionEvent.AXIS_GENERIC_13, MotionEvent.AXIS_GENERIC_14, MotionEvent.AXIS_GENERIC_15,
        MotionEvent.AXIS_GENERIC_16, MotionEvent.AXIS_THROTTLE, MotionEvent.AXIS_RUDDER
    )
    private val RESERVED_SYSTEM_KEY_CODES = setOf(
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_POWER,
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
        KeyEvent.KEYCODE_APP_SWITCH, KeyEvent.KEYCODE_ASSIST, KeyEvent.KEYCODE_SLEEP,
        KeyEvent.KEYCODE_WAKEUP
    )
    private val FINGERPRINT_UINPUT_DEVICE_TOKENS = setOf(
        "uinput-fpc",
        "uinput-goodix",
        "uinput-synaptics",
        "uinput-elan",
        "uinput-vfs",
        "uinput-atrus"
    )
    private val GAMEPAD_BUTTON_KEY_CODES = intArrayOf(
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_BUTTON_X,
        KeyEvent.KEYCODE_BUTTON_Y,
        KeyEvent.KEYCODE_BUTTON_L1,
        KeyEvent.KEYCODE_BUTTON_R1,
        KeyEvent.KEYCODE_BUTTON_L2,
        KeyEvent.KEYCODE_BUTTON_R2,
        KeyEvent.KEYCODE_BUTTON_THUMBL,
        KeyEvent.KEYCODE_BUTTON_THUMBR,
        KeyEvent.KEYCODE_BUTTON_SELECT,
        KeyEvent.KEYCODE_BUTTON_START,
        KeyEvent.KEYCODE_BUTTON_1,
        KeyEvent.KEYCODE_BUTTON_2,
        KeyEvent.KEYCODE_BUTTON_3,
        KeyEvent.KEYCODE_BUTTON_4,
        KeyEvent.KEYCODE_BUTTON_5,
        KeyEvent.KEYCODE_BUTTON_6,
        KeyEvent.KEYCODE_BUTTON_7,
        KeyEvent.KEYCODE_BUTTON_8,
        KeyEvent.KEYCODE_BUTTON_9,
        KeyEvent.KEYCODE_BUTTON_10,
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT
    )
    private val JOYSTICK_AXIS_CODES = intArrayOf(
        MotionEvent.AXIS_X,
        MotionEvent.AXIS_Y,
        MotionEvent.AXIS_Z,
        MotionEvent.AXIS_RX,
        MotionEvent.AXIS_RY,
        MotionEvent.AXIS_RZ,
        MotionEvent.AXIS_LTRIGGER,
        MotionEvent.AXIS_RTRIGGER,
        MotionEvent.AXIS_BRAKE,
        MotionEvent.AXIS_GAS,
        MotionEvent.AXIS_HAT_X,
        MotionEvent.AXIS_HAT_Y
    )
    /** The core acts on each press of these, so a trigger bound to one presses it once a pull. */
    private val ONE_PRESS_KEYS = setOf(PadKey.AnalogToggle, PadKey.FastForward, PadKey.Rewind)
    private val ANALOG_STICK_DIRECTION_KEYS = setOf(
        PadKey.LeftStickUp,
        PadKey.LeftStickRight,
        PadKey.LeftStickDown,
        PadKey.LeftStickLeft,
        PadKey.RightStickUp,
        PadKey.RightStickRight,
        PadKey.RightStickDown,
        PadKey.RightStickLeft
    )

    @Volatile
    private var emulationInputEnabled = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile
    private var initialized = false
    @Volatile
    private var bindingCaptureState: BindingCaptureState? = null
    @Volatile
    private var buttonHapticsEnabled = false
    @Volatile
    private var buttonHapticsStrength = AppPreferences.DEFAULT_TOUCH_HAPTICS_STRENGTH
    @Volatile
    private var buttonHapticsPreset = AppPreferences.DEFAULT_TOUCH_HAPTICS_PRESET
    @Volatile
    private var customBindingsByPad: Map<Int, Map<String, Int>> = emptyMap()
    @Volatile
    private var customShortcutBindingsByPadAndKeyCode: Map<Int, Map<Int, String>> = emptyMap()
    @Volatile
    private var analogDeadzone = AppPreferences.DEFAULT_GAMEPAD_STICK_DEADZONE / 100f
    @Volatile
    private var leftStickSensitivity = AppPreferences.DEFAULT_GAMEPAD_STICK_SENSITIVITY / 100f
    @Volatile
    private var rightStickSensitivity = AppPreferences.DEFAULT_GAMEPAD_STICK_SENSITIVITY / 100f
    @Volatile
    private var leftNegativeDeadzone = AppPreferences.DEFAULT_GAMEPAD_STICK_NEGATIVE_DEADZONE / 100f
    @Volatile
    private var rightNegativeDeadzone = AppPreferences.DEFAULT_GAMEPAD_STICK_NEGATIVE_DEADZONE / 100f
    @Volatile
    private var leftAntiDeadzone = AppPreferences.DEFAULT_GAMEPAD_STICK_ANTI_DEADZONE / 100f
    @Volatile
    private var rightAntiDeadzone = AppPreferences.DEFAULT_GAMEPAD_STICK_ANTI_DEADZONE / 100f
    @Volatile
    private var leftStickCurve = AppPreferences.DEFAULT_GAMEPAD_STICK_CURVE / 100f
    @Volatile
    private var rightStickCurve = AppPreferences.DEFAULT_GAMEPAD_STICK_CURVE / 100f
    @Volatile
    private var invertLeftStick = false
    @Volatile
    private var invertRightStick = false
    @Volatile
    private var invertLeftStickHorizontal = false
    @Volatile
    private var invertRightStickHorizontal = false
    @Volatile
    private var rightStickUpToR2 = false
    @Volatile
    private var rightStickDownToL2 = false
    @Volatile
    private var singleGamepadReplacesTouch = true
    private var preferExternalGamepadAsPlayerOne = AppPreferences.DEFAULT_PREFER_EXTERNAL_GAMEPAD_PLAYER_ONE
    @Volatile
    private var deviceAssignmentKeysByPad: Map<Int, String> = emptyMap()
    @Volatile
    private var ignoredDeviceKeys: Set<String> = emptySet()

    @Volatile
    private var perGameBindingsActive = false
    @Volatile
    private var savedGlobalBindingsByPad: Map<Int, Map<String, Int>> = emptyMap()
    @Volatile
    private var savedGlobalAnalogDeadzone: Float = analogDeadzone
    @Volatile
    private var savedGlobalLeftStickSensitivity: Float = leftStickSensitivity
    @Volatile
    private var savedGlobalRightStickSensitivity: Float = rightStickSensitivity
    @Volatile
    private var savedGlobalLeftNegativeDeadzone: Float = leftNegativeDeadzone
    @Volatile
    private var savedGlobalRightNegativeDeadzone: Float = rightNegativeDeadzone
    @Volatile
    private var savedGlobalLeftAntiDeadzone: Float = leftAntiDeadzone
    @Volatile
    private var savedGlobalRightAntiDeadzone: Float = rightAntiDeadzone
    @Volatile
    private var savedGlobalLeftStickCurve: Float = leftStickCurve
    @Volatile
    private var savedGlobalRightStickCurve: Float = rightStickCurve

    private val connectionLock = Any()
    private var appContext: Context? = null
    private val deviceToPadIndex = linkedMapOf<Int, Int>()
    private val deviceProfiles = ConcurrentHashMap<Int, DeviceProfile>()
    /** Devices the last [refreshConnectedGamepads] saw, with or without a pad slot. */
    @Volatile
    private var knownDeviceIds: Set<Int> = emptySet()
    private val analogStatesByDeviceId = mutableMapOf<Int, AnalogState>()

    @Suppress("ConstPropertyName")
    private object PadKey {
        const val Up = 19
        const val Right = 22
        const val Down = 20
        const val Left = 21
        const val Triangle = 100
        const val Circle = 97
        const val Cross = 96
        const val Square = 99
        const val Select = 109
        const val Start = 108
        const val L1 = 102
        const val L2 = 104
        const val R1 = 103
        const val R2 = 105
        const val L3 = 106
        const val R3 = 107
        const val LeftStickUp = 110
        const val LeftStickRight = 111
        const val LeftStickDown = 112
        const val LeftStickLeft = 113
        const val RightStickUp = 120
        const val RightStickRight = 121
        const val RightStickDown = 122
        const val RightStickLeft = 123
        const val AnalogToggle = 125
        const val FastForward = 126
        const val Rewind = 127
        const val Walk = com.sbro.emucorea.data.PadKeys.WALK
    }

    private val mappableActions = listOf(
        MappableButtonAction("cross", PadKey.Cross, listOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_1)),
        MappableButtonAction("circle", PadKey.Circle, listOf(KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_2)),
        MappableButtonAction("square", PadKey.Square, listOf(KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_3)),
        MappableButtonAction("triangle", PadKey.Triangle, listOf(KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_4)),
        MappableButtonAction("l1", PadKey.L1, listOf(KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_5)),
        MappableButtonAction("r1", PadKey.R1, listOf(KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_6)),
        MappableButtonAction("l2", PadKey.L2, listOf(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_7)),
        MappableButtonAction("r2", PadKey.R2, listOf(KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_8)),
        MappableButtonAction("l3", PadKey.L3, listOf(KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_11)),
        MappableButtonAction("r3", PadKey.R3, listOf(KeyEvent.KEYCODE_BUTTON_THUMBR, KeyEvent.KEYCODE_BUTTON_12)),
        MappableButtonAction("select", PadKey.Select, listOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_9)),
        MappableButtonAction("start", PadKey.Start, listOf(KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_10)),
        MappableButtonAction("left_input_toggle", PadKey.AnalogToggle, emptyList()),
        MappableButtonAction("walk", PadKey.Walk, emptyList()),
        MappableButtonAction(ACTION_QUICK_SAVE, null, emptyList()),
        MappableButtonAction(ACTION_QUICK_LOAD, null, emptyList()),
        MappableButtonAction(ACTION_OPEN_GUIDE, null, emptyList()),
        MappableButtonAction(ACTION_FAST_FORWARD, PadKey.FastForward, listOf(KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_10)),
        MappableButtonAction(ACTION_REWIND, PadKey.Rewind, listOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_9)),
        MappableButtonAction("dpad_up", PadKey.Up, listOf(KeyEvent.KEYCODE_DPAD_UP)),
        MappableButtonAction("dpad_down", PadKey.Down, listOf(KeyEvent.KEYCODE_DPAD_DOWN)),
        MappableButtonAction("dpad_left", PadKey.Left, listOf(KeyEvent.KEYCODE_DPAD_LEFT)),
        MappableButtonAction("dpad_right", PadKey.Right, listOf(KeyEvent.KEYCODE_DPAD_RIGHT)),
        MappableButtonAction("left_stick_up", PadKey.LeftStickUp, emptyList()),
        MappableButtonAction("left_stick_down", PadKey.LeftStickDown, emptyList()),
        MappableButtonAction("left_stick_left", PadKey.LeftStickLeft, emptyList()),
        MappableButtonAction("left_stick_right", PadKey.LeftStickRight, emptyList()),
        MappableButtonAction("right_stick_up", PadKey.RightStickUp, emptyList()),
        MappableButtonAction("right_stick_down", PadKey.RightStickDown, emptyList()),
        MappableButtonAction("right_stick_left", PadKey.RightStickLeft, emptyList()),
        MappableButtonAction("right_stick_right", PadKey.RightStickRight, emptyList())
    )
    private val actionsById = mappableActions.associateBy { it.id }
    private val shortcutActionIds = setOf(ACTION_QUICK_SAVE, ACTION_QUICK_LOAD, ACTION_OPEN_GUIDE)
    private val _gamepadShortcutActions = MutableSharedFlow<GamepadShortcutAction>(extraBufferCapacity = 8)
    val gamepadShortcutActions: SharedFlow<GamepadShortcutAction> = _gamepadShortcutActions
    private val _connectedGamepadCountState = MutableStateFlow(0)
    val connectedGamepadCountState: StateFlow<Int> = _connectedGamepadCountState
    private val _availableGamepadsState = MutableStateFlow<List<AvailableGamepad>>(emptyList())
    val availableGamepadsState: StateFlow<List<AvailableGamepad>> = _availableGamepadsState
    private val _gamepadDeviceAssignmentsState = MutableStateFlow<Map<Int, String>>(emptyMap())
    val gamepadDeviceAssignmentsState: StateFlow<Map<Int, String>> = _gamepadDeviceAssignmentsState
    private val _ignoredGamepadDevicesState = MutableStateFlow<Set<String>>(emptySet())
    val ignoredGamepadDevicesState: StateFlow<Set<String>> = _ignoredGamepadDevicesState
    private var connectedGamepadSnapshot: List<ConnectedGamepad> = emptyList()

    fun ensureInitialized(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        val preferences = AppPreferences(context.applicationContext)
        scope.launch {
            preferences.gamepadBindingsByPad.collectLatest { bindingsByPad ->
                val previousBindingsByPad = customBindingsByPad
                customBindingsByPad = bindingsByPad
                customShortcutBindingsByPadAndKeyCode = bindingsByPad.mapValues { (_, bindings) ->
                    bindings.entries.mapNotNull { (actionId, keyCode) ->
                        actionId.takeIf { it in shortcutActionIds }?.let { keyCode to it }
                    }.toMap()
                }
                resetChangedBindingStates(previousBindingsByPad, bindingsByPad)
            }
        }
        scope.launch {
            preferences.gamepadDeviceAssignments.collectLatest { assignments ->
                deviceAssignmentKeysByPad = assignments
                _gamepadDeviceAssignmentsState.value = assignments
                refreshConnectedGamepads()
            }
        }
        scope.launch {
            preferences.ignoredGamepadDevices.collectLatest { ignored ->
                ignoredDeviceKeys = ignored
                _ignoredGamepadDevicesState.value = ignored
                refreshConnectedGamepads()
            }
        }
        // Runtime-only gamepad controls are pushed by EmulationViewModel so per-game
        // profiles are not overwritten by unrelated global DataStore updates.
        scope.launch {
            preferences.touchHapticsStrength.collectLatest { value ->
                buttonHapticsStrength = value.coerceIn(10, 100)
            }
        }
        scope.launch {
            preferences.gamepadStickDeadzone.collectLatest { value ->
                analogDeadzone = (value.coerceIn(0, 35) / 100f)
            }
        }
        scope.launch {
            preferences.gamepadLeftStickSensitivity.collectLatest { value ->
                leftStickSensitivity = value.coerceIn(50, 200) / 100f
            }
        }
        scope.launch {
            preferences.gamepadRightStickSensitivity.collectLatest { value ->
                rightStickSensitivity = value.coerceIn(50, 200) / 100f
            }
        }
        scope.launch {
            preferences.gamepadLeftStickNegativeDeadzone.collectLatest { value ->
                val normalized = value.coerceIn(0, 30) / 100f
                if (perGameBindingsActive) savedGlobalLeftNegativeDeadzone = normalized else leftNegativeDeadzone = normalized
            }
        }
        scope.launch {
            preferences.gamepadRightStickNegativeDeadzone.collectLatest { value ->
                val normalized = value.coerceIn(0, 30) / 100f
                if (perGameBindingsActive) savedGlobalRightNegativeDeadzone = normalized else rightNegativeDeadzone = normalized
            }
        }
        scope.launch {
            preferences.gamepadLeftStickAntiDeadzone.collectLatest { value ->
                val normalized = value.coerceIn(0, 50) / 100f
                if (perGameBindingsActive) savedGlobalLeftAntiDeadzone = normalized else leftAntiDeadzone = normalized
            }
        }
        scope.launch {
            preferences.gamepadRightStickAntiDeadzone.collectLatest { value ->
                val normalized = value.coerceIn(0, 50) / 100f
                if (perGameBindingsActive) savedGlobalRightAntiDeadzone = normalized else rightAntiDeadzone = normalized
            }
        }
        scope.launch {
            preferences.gamepadLeftStickCurve.collectLatest { value ->
                val normalized = value.coerceIn(50, 200) / 100f
                if (perGameBindingsActive) savedGlobalLeftStickCurve = normalized else leftStickCurve = normalized
            }
        }
        scope.launch {
            preferences.gamepadRightStickCurve.collectLatest { value ->
                val normalized = value.coerceIn(50, 200) / 100f
                if (perGameBindingsActive) savedGlobalRightStickCurve = normalized else rightStickCurve = normalized
            }
        }
        scope.launch {
            preferences.invertLeftStick.collectLatest { enabled ->
                invertLeftStick = enabled
            }
        }
        scope.launch {
            preferences.invertRightStick.collectLatest { enabled ->
                invertRightStick = enabled
            }
        }
        scope.launch {
            preferences.invertLeftStickHorizontal.collectLatest { enabled ->
                invertLeftStickHorizontal = enabled
            }
        }
        scope.launch {
            preferences.invertRightStickHorizontal.collectLatest { enabled ->
                invertRightStickHorizontal = enabled
            }
        }
        scope.launch {
            preferences.enableAutoGamepad.collectLatest { enabled ->
                singleGamepadReplacesTouch = enabled
                refreshConnectedGamepads()
            }
        }
        scope.launch {
            preferences.preferExternalGamepadPlayerOne.collectLatest { enabled ->
                preferExternalGamepadAsPlayerOne = enabled
                refreshConnectedGamepads()
            }
        }
        (context.applicationContext.getSystemService(Context.INPUT_SERVICE) as InputManager)
            .registerInputDeviceListener(deviceListener, Handler(Looper.getMainLooper()))
        refreshConnectedGamepads()
    }

    fun mappableButtonActions(): List<MappableButtonAction> =
        mappableActions.filterNot { it.id in setOf("l2", "r2", "l3", "r3") }

    /**
     * Every controller action a physical keyboard or mouse may drive. The gamepad
     * editor hides the trigger/stick-click actions, but keyboard and mouse bindings
     * can still address them because the core accepts those buttons.
     */
    fun keyboardMouseMappableActions(): List<MappableButtonAction> = mappableActions

    /** Stored binding code for an event: scancode-only keys (KEYCODE_UNKNOWN) become negative synthetic codes. */
    internal fun physicalKeyCode(keyCode: Int, scanCode: Int): Int =
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN && scanCode > 0) -(SCAN_CODE_BASE or (scanCode and 0xFFFF)) else keyCode

    internal fun physicalKeyCode(event: KeyEvent): Int = physicalKeyCode(event.keyCode, event.scanCode)

    internal fun axisButtonCode(axis: Int): Int = AXIS_CODE_BASE or axis

    internal fun isAxisButtonCode(code: Int): Boolean = code >= AXIS_CODE_BASE && code < AXIS_CODE_BASE + 0x10000

    internal fun isScanButtonCode(code: Int): Boolean = code <= -SCAN_CODE_BASE

    internal fun isReservedSystemKey(keyCode: Int): Boolean = keyCode in RESERVED_SYSTEM_KEY_CODES

    /** True when the key code is bound to some action for the pad that owns the event's device. */
    fun isKeyBound(event: KeyEvent): Boolean {
        val padIndex = resolvePadIndexForDevice(event.deviceId) ?: return false
        return isKeyBoundForPad(padIndex, physicalKeyCode(event))
    }

    private fun isKeyBoundForPad(padIndex: Int, code: Int): Boolean =
        customBindingsByPad[normalizePadIndex(padIndex)]?.values?.contains(code) == true

    /**
     * Wider than [isGameController]: also accepts secondary nodes of a controller (paddles, M1/M2,
     * Share often arrive on a keyboard-class node). Only for binding capture and mapped-key handling.
     */
    fun isBindableInputDevice(device: InputDevice?, keyCode: Int): Boolean {
        if (device == null || device.isVirtual || isFingerprintUinputDevice(device)) return false
        if (isReservedSystemKey(keyCode)) return false
        val sources = device.sources
        val hasSource =
            (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
                (sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
        if (!hasSource) return false
        if (keyCode <= KeyEvent.KEYCODE_UNKNOWN) {
            // Scancode-only keys are accepted from controllers (or their sibling nodes), never plain keyboards.
            val controllerSource =
                (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                    (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            if (!controllerSource && resolveSiblingPadIndex(device.id) == null) return false
        }
        return keyCode == KeyEvent.KEYCODE_UNKNOWN ||
            keyCode < 0 ||
            isAxisButtonCode(keyCode) ||
            KeyEvent.isGamepadButton(keyCode) ||
            keyCode in KeyEvent.KEYCODE_BUTTON_1..KeyEvent.KEYCODE_BUTTON_16 ||
            keyCode == KeyEvent.KEYCODE_BUTTON_MODE ||
            keyCode == KeyEvent.KEYCODE_BUTTON_C ||
            keyCode == KeyEvent.KEYCODE_BUTTON_Z
    }

    private fun isCapturableDevice(device: InputDevice?, keyCode: Int): Boolean {
        if (isReservedSystemKey(keyCode)) return false
        return isGameController(device) || isBindableInputDevice(device, keyCode)
    }

    /**
     * The button that does [actionId], or null if none does. A binding holds the code the pad sends;
     * it is shown as what is printed on the button of the pad that is connected now.
     */
    fun bindingLabel(padIndex: Int, actionId: String, customBindings: Map<String, Int>): String? {
        val sent = customBindings[actionId]
            ?: return actionsById[actionId]?.defaultKeyCodes?.firstOrNull()?.let(::keyCodeLabel)
        val deviceId = connectedGamepads().firstOrNull { it.padIndex == normalizePadIndex(padIndex) }?.deviceId
        return keyCodeLabel(if (deviceId == null) sent else standardKeyCode(deviceId, sent))
    }

    internal fun keyCodeLabel(keyCode: Int): String {
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_1 -> "A"
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_2 -> "B"
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_3 -> "X"
            KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_4 -> "Y"
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_5 -> "L1"
            KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_6 -> "R1"
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_7 -> "L2"
            KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_8 -> "R2"
            KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_11 -> "L3"
            KeyEvent.KEYCODE_BUTTON_THUMBR, KeyEvent.KEYCODE_BUTTON_12 -> "R3"
            KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_9 -> "Select"
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_10 -> "Start"
            KeyEvent.KEYCODE_DPAD_UP -> "D-Pad Up"
            KeyEvent.KEYCODE_DPAD_DOWN -> "D-Pad Down"
            KeyEvent.KEYCODE_DPAD_LEFT -> "D-Pad Left"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "D-Pad Right"
            KeyEvent.KEYCODE_BUTTON_13 -> "Button 13"
            KeyEvent.KEYCODE_BUTTON_14 -> "Button 14"
            KeyEvent.KEYCODE_BUTTON_15 -> "Button 15"
            KeyEvent.KEYCODE_BUTTON_16 -> "Button 16"
            KeyEvent.KEYCODE_BUTTON_C -> "C"
            KeyEvent.KEYCODE_BUTTON_Z -> "Z"
            KeyEvent.KEYCODE_BUTTON_MODE -> "Mode"
            in Int.MIN_VALUE..-SCAN_CODE_BASE -> "Key #${(-keyCode) and 0xFFFF}"
            in AXIS_CODE_BASE until AXIS_CODE_BASE + 0x10000 ->
                "Axis " + MotionEvent.axisToString(keyCode - AXIS_CODE_BASE).removePrefix("AXIS_").replace('_', ' ')
            else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_").replace('_', ' ')
        }
    }

    fun connectedGamepads(): List<ConnectedGamepad> = synchronized(connectionLock) {
        connectedGamepadSnapshot
    }

    fun connectedControllerName(padIndex: Int): String? {
        val normalizedPadIndex = normalizePadIndex(padIndex)
        return connectedGamepads().firstOrNull { it.padIndex == normalizedPadIndex }?.name
    }

    fun startBindingCapture(onCaptured: (Int) -> Unit) {
        startBindingCapture(0, onCaptured)
    }

    fun startBindingCapture(padIndex: Int, onCaptured: (Int) -> Unit) {
        axisCaptureBaselines.clear()
        bindingCaptureState = BindingCaptureState(normalizePadIndex(padIndex), onCaptured)
    }

    fun cancelBindingCapture() {
        bindingCaptureState = null
    }

    fun handleBindingCapture(event: KeyEvent): Boolean {
        val captureState = bindingCaptureState ?: return false
        val code = physicalKeyCode(event)
        // BACK/HOME/volume/etc. are never captured; BACK falls through so the dialog cancels.
        if (!isCapturableDevice(event.device, code)) return false
        val eventPadIndex = resolvePadIndexForDevice(event.deviceId)
            // Controllers without a slot stay swallowed; only secondary nodes fall through.
            ?: return isGameController(event.device)
        if (eventPadIndex != captureState.padIndex) {
            // Keep another player's input from leaking into the binding dialog or
            // overwriting the selected player's mapping.
            return true
        }
        if (event.action == KeyEvent.ACTION_UP && code == captureState.unnamedKey) {
            bindingCaptureState = null
            captureState.onCaptured(code)
            return true
        }
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return true
        if (isScanButtonCode(code) && hasTriggerAxes(event.device)) {
            // Xbox pads over Bluetooth send such a key with every pull, just before the axis moves.
            captureState.unnamedKey = code
            return true
        }
        captureState.onCaptured(code)
        bindingCaptureState = null
        return true
    }

    fun handleMotionBindingCapture(event: MotionEvent): Boolean {
        val captureState = bindingCaptureState ?: return false
        if (!isGameController(event.device) || event.action != MotionEvent.ACTION_MOVE) return false
        if (resolvePadIndexForDevice(event.deviceId) != captureState.padIndex) return true
        val layout = profileOf(event.device).layout ?: return true
        layout.read(event)
        val pulledLeft = capturedTrigger(layout.leftTrigger, layout.rightTrigger, captureState.unnamedKey != null)
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val capturedKey = when {
            pulledLeft != null -> layout.triggerKeyCode(pulledLeft)
            hatY < -0.5f -> KeyEvent.KEYCODE_DPAD_UP
            hatY > 0.5f -> KeyEvent.KEYCODE_DPAD_DOWN
            hatX < -0.5f -> KeyEvent.KEYCODE_DPAD_LEFT
            hatX > 0.5f -> KeyEvent.KEYCODE_DPAD_RIGHT
            else -> captureAxisButton(event)
        }
        if (capturedKey != null) {
            bindingCaptureState = null
            captureState.onCaptured(capturedKey)
        }
        return true
    }

    /** True for the left trigger, false for the right one, null if neither is pulled enough to be meant. */
    internal fun capturedTrigger(left: Float, right: Float, unnamedKeyPressed: Boolean): Boolean? {
        val enough = if (unnamedKeyPressed) 0f else 0.65f
        return if (left > enough && left >= right) true else if (right > enough) false else null
    }

    private val axisCaptureBaselines = mutableMapOf<Int, FloatArray>()

    /** Resting values are recorded on the first event per device, so only a real push counts. */
    private fun captureAxisButton(event: MotionEvent): Int? {
        val baseline = axisCaptureBaselines.getOrPut(event.deviceId) {
            FloatArray(BINDABLE_BUTTON_AXES.size) { event.getAxisValue(BINDABLE_BUTTON_AXES[it]) }
        }
        BINDABLE_BUTTON_AXES.forEachIndexed { index, axis ->
            if (axisButtonPressed(baseline[index], event.getAxisValue(axis))) return axisButtonCode(axis)
        }
        return null
    }

    internal fun axisButtonPressed(baseline: Float, value: Float): Boolean =
        baseline <= AXIS_REST_MAX && value > AXIS_BUTTON_PRESS && value - baseline > AXIS_BUTTON_MIN_DELTA

    fun isGameController(device: InputDevice?): Boolean {
        return device != null && profileOf(device).isController
    }

    private fun profileOf(device: InputDevice): DeviceProfile = deviceProfiles[device.id] ?: run {
        val isController = readsAsController(device)
        DeviceProfile(isController, if (isController) GamepadLayout.of(device) else null)
            .also { deviceProfiles[device.id] = it }
    }

    private fun readsAsController(device: InputDevice): Boolean {
        if (device.isVirtual) return false
        if (isFingerprintUinputDevice(device)) return false
        val sources = device.sources
        val hasControllerSource =
            (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        return hasControllerSource && (hasRecognizedGamepadButton(device) || hasRecognizedJoystickAxis(device))
    }

    /** The usual key code for what is printed on the pressed button; see [GamepadLayout.standardKeyCode]. */
    internal fun standardKeyCode(event: KeyEvent): Int = standardKeyCode(event.deviceId, event.keyCode)

    private fun standardKeyCode(deviceId: Int, keyCode: Int): Int =
        deviceProfiles[deviceId]?.layout?.standardKeyCode(keyCode) ?: keyCode

    private val deviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = onDeviceChanged(deviceId)
        override fun onInputDeviceRemoved(deviceId: Int) = onDeviceChanged(deviceId)
        override fun onInputDeviceChanged(deviceId: Int) = onDeviceChanged(deviceId)
    }

    private fun onDeviceChanged(deviceId: Int) {
        deviceProfiles.remove(deviceId)
        refreshConnectedGamepads()
    }

    fun isGamepadConnected(): Boolean = connectedGamepads().isNotEmpty()

    fun resolveTouchPadIndex(): Int? {
        val connectedCount = synchronized(connectionLock) { deviceToPadIndex.size }
        return when {
            connectedCount <= 0 -> 0
            connectedCount == 1 && !singleGamepadReplacesTouch -> 0
            else -> null
        }
    }

    fun setEmulationInputEnabled(enabled: Boolean) {
        emulationInputEnabled = enabled
        if (!enabled) {
            synchronized(connectionLock) {
                heldAxisButtons.clear()
                axisBaselines.clear()
            }
            resetAnalogState()
            EmulatorBridge.resetKeyStatus()
        }
        KeyboardMouseManager.setEmulationInputEnabled(enabled)
    }

    /** Allows keyboard/mouse mappings and touch buttons to reuse the existing shortcut flow. */
    fun triggerShortcutAction(padIndex: Int, actionId: String) {
        if (!emulationInputEnabled) return
        if (actionId != ACTION_QUICK_SAVE && actionId != ACTION_QUICK_LOAD && actionId != ACTION_OPEN_GUIDE) return
        _gamepadShortcutActions.tryEmit(GamepadShortcutAction(normalizePadIndex(padIndex), actionId))
    }

    fun setRightStickTriggerMapping(upToR2: Boolean, downToL2: Boolean) {
        val changed = rightStickUpToR2 != upToR2 || rightStickDownToL2 != downToL2
        rightStickUpToR2 = upToR2
        rightStickDownToL2 = downToL2
        if (changed) {
            resetRightStickTriggerState()
        }
    }

    fun setButtonHapticsEnabled(
        enabled: Boolean,
        strengthPercent: Int = buttonHapticsStrength,
        preset: Int = buttonHapticsPreset
    ) {
        buttonHapticsEnabled = enabled
        buttonHapticsStrength = strengthPercent.coerceIn(10, 100)
        buttonHapticsPreset = preset.coerceIn(
            AppPreferences.TOUCH_HAPTICS_PRESET_SOFT,
            AppPreferences.TOUCH_HAPTICS_PRESET_STRONG
        )
    }

    fun applyPerGameOverrides(
        bindingsByPad: Map<Int, Map<String, Int>>?,
        deadzone: Int?,
        leftSensitivity: Int?,
        rightSensitivity: Int?,
        leftNegativeDeadzone: Int? = null,
        rightNegativeDeadzone: Int? = null,
        leftAntiDeadzone: Int? = null,
        rightAntiDeadzone: Int? = null,
        leftStickCurve: Int? = null,
        rightStickCurve: Int? = null
    ) {
        if (!perGameBindingsActive) {
            savedGlobalBindingsByPad = customBindingsByPad
            savedGlobalAnalogDeadzone = analogDeadzone
            savedGlobalLeftStickSensitivity = leftStickSensitivity
            savedGlobalRightStickSensitivity = rightStickSensitivity
            savedGlobalLeftNegativeDeadzone = this.leftNegativeDeadzone
            savedGlobalRightNegativeDeadzone = this.rightNegativeDeadzone
            savedGlobalLeftAntiDeadzone = this.leftAntiDeadzone
            savedGlobalRightAntiDeadzone = this.rightAntiDeadzone
            savedGlobalLeftStickCurve = this.leftStickCurve
            savedGlobalRightStickCurve = this.rightStickCurve
            perGameBindingsActive = true
        }
        if (bindingsByPad != null && bindingsByPad.isNotEmpty()) {
            val previousBindingsByPad = customBindingsByPad
            customBindingsByPad = bindingsByPad
            customShortcutBindingsByPadAndKeyCode = bindingsByPad.mapValues { (_, bindings) ->
                bindings.entries.mapNotNull { (actionId, keyCode) ->
                    actionId.takeIf { it in shortcutActionIds }?.let { keyCode to it }
                }.toMap()
            }
            resetChangedBindingStates(previousBindingsByPad, bindingsByPad)
        }
        if (deadzone != null) {
            analogDeadzone = deadzone.coerceIn(0, 35) / 100f
        }
        if (leftSensitivity != null) {
            leftStickSensitivity = leftSensitivity.coerceIn(50, 200) / 100f
        }
        if (rightSensitivity != null) {
            rightStickSensitivity = rightSensitivity.coerceIn(50, 200) / 100f
        }
        if (leftNegativeDeadzone != null) {
            this.leftNegativeDeadzone = leftNegativeDeadzone.coerceIn(0, 30) / 100f
        }
        if (rightNegativeDeadzone != null) {
            this.rightNegativeDeadzone = rightNegativeDeadzone.coerceIn(0, 30) / 100f
        }
        if (leftAntiDeadzone != null) {
            this.leftAntiDeadzone = leftAntiDeadzone.coerceIn(0, 50) / 100f
        }
        if (rightAntiDeadzone != null) {
            this.rightAntiDeadzone = rightAntiDeadzone.coerceIn(0, 50) / 100f
        }
        if (leftStickCurve != null) {
            this.leftStickCurve = leftStickCurve.coerceIn(50, 200) / 100f
        }
        if (rightStickCurve != null) {
            this.rightStickCurve = rightStickCurve.coerceIn(50, 200) / 100f
        }
    }

    fun clearPerGameOverrides() {
        if (!perGameBindingsActive) return
        perGameBindingsActive = false
        val previousBindingsByPad = customBindingsByPad
        customBindingsByPad = savedGlobalBindingsByPad
        customShortcutBindingsByPadAndKeyCode = savedGlobalBindingsByPad.mapValues { (_, bindings) ->
            bindings.entries.mapNotNull { (actionId, keyCode) ->
                actionId.takeIf { it in shortcutActionIds }?.let { keyCode to it }
            }.toMap()
        }
        analogDeadzone = savedGlobalAnalogDeadzone
        leftStickSensitivity = savedGlobalLeftStickSensitivity
        rightStickSensitivity = savedGlobalRightStickSensitivity
        leftNegativeDeadzone = savedGlobalLeftNegativeDeadzone
        rightNegativeDeadzone = savedGlobalRightNegativeDeadzone
        leftAntiDeadzone = savedGlobalLeftAntiDeadzone
        rightAntiDeadzone = savedGlobalRightAntiDeadzone
        leftStickCurve = savedGlobalLeftStickCurve
        rightStickCurve = savedGlobalRightStickCurve
        resetChangedBindingStates(previousBindingsByPad, savedGlobalBindingsByPad)
    }

    fun isEmulationInputEnabled(): Boolean = emulationInputEnabled

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (!emulationInputEnabled) return false
        val code = physicalKeyCode(event)
        val isController = isGameController(event.device)
        if (!isController && !isBindableInputDevice(event.device, code)) return false

        val padIndex = resolvePadIndexForDevice(event.deviceId) ?: return false
        val physicalKey = event.deviceId to code
        if (event.action == KeyEvent.ACTION_UP) {
            // The partner of a fired Select hotkey never reached the game; swallow its release too.
            val firedAction = synchronized(connectionLock) { hotkeyHeldKeys.remove(physicalKey) }
            if (firedAction != null) {
                if (firedAction == ACTION_FAST_FORWARD) EmulatorBridge.setPadButton(padIndex, PadKey.FastForward, 0, false)
                return true
            }
        }
        // Secondary/keyboard-class nodes only act on keys the user explicitly bound.
        if (!isController && !isKeyBoundForPad(padIndex, code)) return false
        mapKeyCodeToShortcutActionId(padIndex, code)?.let { actionId ->
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                playGamepadButtonHaptic()
                _gamepadShortcutActions.tryEmit(GamepadShortcutAction(padIndex, actionId))
            }
            return true
        }
        val actionId = resolveMappedActionIdForKeyCode(
            code, customBindingsByPad[normalizePadIndex(padIndex)].orEmpty(), standardKeyCode(event.deviceId, code)
        ) ?: return false
        val rawPadKey = actionsById[actionId]?.padKey ?: return false
        if (shouldUseAnalogTriggerAxisForRightStickMapping(event.device, rawPadKey)) {
            return true
        }
        val padKey = remapTriggerPadKeyForRightStick(rawPadKey)
        val pressed = event.action == KeyEvent.ACTION_DOWN
        if (pressed && tryFireHotkey(padIndex, padKey, physicalKey, event)) return true
        val range = if (pressed && padKey in ANALOG_STICK_DIRECTION_KEYS) 255 else 0

        if (padKey == PadKey.Select) {
            synchronized(connectionLock) {
                if (pressed) selectHeldKeys.add(physicalKey) else selectHeldKeys.remove(physicalKey)
            }
        }
        if (pressed && event.repeatCount == 0) {
            playGamepadButtonHaptic()
        }
        // A trigger that sends a key and an axis is one press: once its axis works, the axis does it.
        val pressedByAxis = if (pressed) {
            triggerOf(event.deviceId, code)?.let { left ->
                deviceProfiles[event.deviceId]?.layout?.hasMoved(left) == true && !actsAsKey(padIndex, actionId)
            } == true
        } else {
            isPressedByAxis(event.deviceId, code)
        }
        if (!pressedByAxis) EmulatorBridge.setPadButton(padIndex, padKey, range, pressed)
        return true
    }

    /** True for the left trigger, false for the right one, null if [keyCode] is neither. */
    private fun triggerOf(deviceId: Int, keyCode: Int): Boolean? = when (standardKeyCode(deviceId, keyCode)) {
        KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_7 -> true
        KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_8 -> false
        else -> null
    }

    private fun isPressedByAxis(deviceId: Int, keyCode: Int): Boolean {
        val left = triggerOf(deviceId, keyCode) ?: return false
        val state = synchronized(connectionLock) { analogStatesByDeviceId[deviceId] } ?: return false
        return if (left) state.prevLT != 0f && !state.leftPull.actsAsKey else state.prevRT != 0f && !state.rightPull.actsAsKey
    }

    /** True if [actionId] takes one press, not a position: an axis that does it has to act as a key. */
    private fun actsAsKey(padIndex: Int, actionId: String): Boolean {
        val padKey = actionsById[actionId]?.padKey ?: return true
        return padKey in ONE_PRESS_KEYS || (padKey == PadKey.Select && hotkeysEnabled) || firesHotkey(padIndex, padKey)
    }

    private val heldAxisButtons = mutableSetOf<Pair<Int, Int>>()
    private val axisBaselines = mutableMapOf<Pair<Int, Int>, Float>()
    @Volatile
    private var boundAxisCodesByPad: Map<Int, Set<Int>> = emptyMap()

    private fun updateBoundAxisCodes() {
        boundAxisCodesByPad = customBindingsByPad
            .mapValues { (_, bindings) -> bindings.values.filter(::isAxisButtonCode).toSet() }
            .filterValues { it.isNotEmpty() }
    }

    /** Feeds generic-axis "buttons" (see [axisButtonCode]) through the normal key path. */
    private fun dispatchBoundAxisButtons(event: MotionEvent, padIndex: Int) {
        val bound = boundAxisCodesByPad[normalizePadIndex(padIndex)].orEmpty()
        if (bound.isEmpty() && synchronized(connectionLock) { heldAxisButtons.isEmpty() }) return
        val deviceId = event.deviceId
        val stale = synchronized(connectionLock) {
            heldAxisButtons.filter { it.first == deviceId && it.second !in bound }
                .also { heldAxisButtons.removeAll(it.toSet()) }
        }
        stale.forEach { dispatchSyntheticKey(deviceId, it.second, false) }
        for (code in bound) {
            val value = event.getAxisValue(code - AXIS_CODE_BASE)
            val key = deviceId to code
            val baseline = synchronized(connectionLock) { axisBaselines.getOrPut(key) { value } }
            val held = synchronized(connectionLock) { key in heldAxisButtons }
            if (!held && axisButtonPressed(baseline, value)) {
                synchronized(connectionLock) { heldAxisButtons.add(key) }
                dispatchSyntheticKey(deviceId, code, true)
            } else if (held && value < AXIS_BUTTON_RELEASE) {
                synchronized(connectionLock) { heldAxisButtons.remove(key) }
                dispatchSyntheticKey(deviceId, code, false)
            }
        }
    }

    private fun dispatchSyntheticKey(deviceId: Int, code: Int, down: Boolean) {
        val now = SystemClock.uptimeMillis()
        handleKeyEvent(
            KeyEvent(now, now, if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, code, 0, 0, deviceId, 0)
        )
    }


    @Volatile
    private var hotkeysEnabled = false
    @Volatile
    private var hotkeyActionsByPartner: Map<Int, String> = emptyMap()
    /** physical key (device, key code) -> hotkey action it fired, until that key is released. */
    private val hotkeyHeldKeys = mutableMapOf<Pair<Int, Int>, String>()
    /** Physical keys currently holding Select, keyed by (device, key code); the pad index is resolved per device. */
    private val selectHeldKeys = mutableSetOf<Pair<Int, Int>>()

    /** Select + partner hotkeys; [hotkeys] maps action id -> partner pad key. */
    fun setHotkeys(enabled: Boolean, hotkeys: Map<String, Int>) {
        hotkeysEnabled = enabled
        hotkeyActionsByPartner = hotkeys.entries.associate { it.value to it.key }
    }

    /** True if [padKey] pressed now, with Select held, is a hotkey. */
    private fun firesHotkey(padIndex: Int, padKey: Int): Boolean {
        if (!hotkeysEnabled || padKey == PadKey.Select || padKey !in hotkeyActionsByPartner) return false
        return synchronized(connectionLock) {
            selectHeldKeys.any { (deviceId, _) -> resolvePadIndexForDevice(deviceId) == padIndex }
        }
    }

    private fun tryFireHotkey(padIndex: Int, padKey: Int, physicalKey: Pair<Int, Int>, event: KeyEvent): Boolean {
        if (!firesHotkey(padIndex, padKey)) return false
        val action = hotkeyActionsByPartner[padKey] ?: return false
        if (event.repeatCount > 0) return true
        // The game saw Select go down; let it go up now so the combo does not also act as Select.
        EmulatorBridge.setPadButton(padIndex, PadKey.Select, 0, false)
        synchronized(connectionLock) { hotkeyHeldKeys[physicalKey] = action }
        playGamepadButtonHaptic()
        if (action == ACTION_FAST_FORWARD) {
            EmulatorBridge.setPadButton(padIndex, PadKey.FastForward, 0, true)
        } else {
            _gamepadShortcutActions.tryEmit(GamepadShortcutAction(padIndex, action))
        }
        return true
    }

    fun handleMotionEvent(event: MotionEvent): Boolean {
        if (!emulationInputEnabled) return false
        if (!isGameController(event.device)) return false
        if (event.action != MotionEvent.ACTION_MOVE) return false

        val layout = profileOf(event.device).layout ?: return false
        val padIndex = resolvePadIndexForDevice(event.deviceId) ?: return false
        layout.read(event)
        val state = synchronized(connectionLock) {
            analogStatesByDeviceId.getOrPut(event.deviceId) { AnalogState() }
        }
        dispatchBoundAxisButtons(event, padIndex)

        val leftX = processStickAxis(
            value = event.getAxisValue(MotionEvent.AXIS_X),
            sensitivity = leftStickSensitivity,
            negativeDeadzone = leftNegativeDeadzone,
            antiDeadzone = leftAntiDeadzone,
            curve = leftStickCurve
        ).let { if (invertLeftStickHorizontal) -it else it }
        val leftY = processStickAxis(
            value = event.getAxisValue(MotionEvent.AXIS_Y),
            sensitivity = leftStickSensitivity,
            negativeDeadzone = leftNegativeDeadzone,
            antiDeadzone = leftAntiDeadzone,
            curve = leftStickCurve
        ).let { if (invertLeftStick) -it else it }
        if (leftX != state.prevLeftX || leftY != state.prevLeftY) {
            dispatchAnalogStick(
                padIndex = padIndex,
                x = leftX,
                y = leftY,
                upKey = PadKey.LeftStickUp,
                rightKey = PadKey.LeftStickRight,
                downKey = PadKey.LeftStickDown,
                leftKey = PadKey.LeftStickLeft
            )
            state.prevLeftX = leftX
            state.prevLeftY = leftY
        }

        val rightX = processStickAxis(
            value = layout.rightX,
            sensitivity = rightStickSensitivity,
            negativeDeadzone = rightNegativeDeadzone,
            antiDeadzone = rightAntiDeadzone,
            curve = rightStickCurve
        ).let { if (invertRightStickHorizontal) -it else it }
        val physicalRightY = processStickAxis(
            value = layout.rightY,
            sensitivity = rightStickSensitivity,
            negativeDeadzone = rightNegativeDeadzone,
            antiDeadzone = rightAntiDeadzone,
            curve = rightStickCurve
        )
        val rightY = physicalRightY.let { if (invertRightStick) -it else it }
        val physicalLT = layout.leftTrigger
        val physicalRT = layout.rightTrigger
        // A trigger at rest needs no mapping, and most events only move a stick.
        val mappedLTPadKey = if (physicalLT == 0f && !state.leftPull.isPulled) state.prevLTPadKey else
            mapTriggerAxis(event.deviceId, padIndex, layout, left = true, physicalLT, state)?.let(::remapTriggerPadKeyForRightStick)
        val mappedRTPadKey = if (physicalRT == 0f && !state.rightPull.isPulled) state.prevRTPadKey else
            mapTriggerAxis(event.deviceId, padIndex, layout, left = false, physicalRT, state)?.let(::remapTriggerPadKeyForRightStick)
        val ltControlsRightStick = mappedLTPadKey == PadKey.RightStickDown
        val rtControlsRightStick = mappedRTPadKey == PadKey.RightStickUp
        val rightStickYFromTriggers = (
            (if (ltControlsRightStick) physicalLT else 0f) -
                (if (rtControlsRightStick) physicalRT else 0f)
            ).coerceIn(-1f, 1f)
        val rightStickY = (rightY + rightStickYFromTriggers).coerceIn(-1f, 1f)
        if (rightX != state.prevRightX || rightStickY != state.prevRightY) {
            dispatchAnalogStick(
                padIndex = padIndex,
                x = rightX,
                y = rightStickY,
                upKey = PadKey.RightStickUp,
                rightKey = PadKey.RightStickRight,
                downKey = PadKey.RightStickDown,
                leftKey = PadKey.RightStickLeft
            )
            state.prevRightX = rightX
            state.prevRightY = rightStickY
        }

        val lt = if (ltControlsRightStick) 0f else physicalLT
        val rt = if (rtControlsRightStick) 0f else physicalRT
        if (mappedLTPadKey != state.prevLTPadKey) {
            if (state.prevLT != 0f) state.prevLTPadKey?.let { dispatchAnalogButton(padIndex, it, 0f) }
            state.prevLTPadKey = mappedLTPadKey
            state.prevLT = 0f
        }
        if (mappedRTPadKey != state.prevRTPadKey) {
            if (state.prevRT != 0f) state.prevRTPadKey?.let { dispatchAnalogButton(padIndex, it, 0f) }
            state.prevRTPadKey = mappedRTPadKey
            state.prevRT = 0f
        }
        if (lt != state.prevLT) {
            mappedLTPadKey?.let { dispatchAnalogButton(padIndex, it, lt) }
            state.prevLT = lt
        }
        if (rt != state.prevRT) {
            mappedRTPadKey?.let { dispatchAnalogButton(padIndex, it, rt) }
            state.prevRT = rt
        }
        state.prevRightStickYFromTriggers = rightStickYFromTriggers

        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        if (hatX != state.prevHatX || hatY != state.prevHatY) {
            dispatchHat(event.deviceId, padIndex, KeyEvent.KEYCODE_DPAD_LEFT, PadKey.Left, state.prevHatX < -0.5f, hatX < -0.5f, state)
            dispatchHat(event.deviceId, padIndex, KeyEvent.KEYCODE_DPAD_RIGHT, PadKey.Right, state.prevHatX > 0.5f, hatX > 0.5f, state)
            dispatchHat(event.deviceId, padIndex, KeyEvent.KEYCODE_DPAD_UP, PadKey.Up, state.prevHatY < -0.5f, hatY < -0.5f, state)
            dispatchHat(event.deviceId, padIndex, KeyEvent.KEYCODE_DPAD_DOWN, PadKey.Down, state.prevHatY > 0.5f, hatY > 0.5f, state)
            state.prevHatX = hatX
            state.prevHatY = hatY
        }

        return true
    }

    private fun playGamepadButtonHaptic() {
        if (!buttonHapticsEnabled) return
        val context = appContext ?: return
        AndroidTouchHaptics.playButton(
            context = context,
            strengthPercent = buttonHapticsStrength,
            preset = buttonHapticsPreset,
            phase = AndroidTouchHaptics.ButtonPhase.PRESS
        )
    }

    private fun dispatchAnalogStick(
        padIndex: Int,
        x: Float,
        y: Float,
        upKey: Int,
        rightKey: Int,
        downKey: Int,
        leftKey: Int
    ) {
        dispatchAnalogButton(padIndex, upKey, (-y).coerceAtLeast(0f))
        dispatchAnalogButton(padIndex, rightKey, x.coerceAtLeast(0f))
        dispatchAnalogButton(padIndex, downKey, y.coerceAtLeast(0f))
        dispatchAnalogButton(padIndex, leftKey, (-x).coerceAtLeast(0f))
    }

    private fun dispatchAnalogButton(padIndex: Int, key: Int, value: Float) {
        val range = (value.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        EmulatorBridge.setPadButton(padIndex, key, range, range > 0)
    }

    /** The d-pad of most pads is a pair of axes; bound to something else, it acts as the key it stands for. */
    private fun dispatchHat(deviceId: Int, padIndex: Int, keyCode: Int, padKey: Int, was: Boolean, pressed: Boolean, state: AnalogState) {
        if (was == pressed) return
        val asKey = if (pressed) isKeyBoundForPad(padIndex, keyCode) || firesHotkey(padIndex, padKey) else keyCode in state.pressedKeys
        if (asKey) dispatchAxisKey(deviceId, keyCode, pressed, state) else EmulatorBridge.setPadButton(padIndex, padKey, 0, pressed)
    }

    private fun resetChangedBindingStates(
        previousBindingsByPad: Map<Int, Map<String, Int>>,
        bindingsByPad: Map<Int, Map<String, Int>>
    ) {
        updateBoundAxisCodes()
        if (previousBindingsByPad == bindingsByPad) return
        val changedPadIndices = (previousBindingsByPad.keys + bindingsByPad.keys)
            .filterTo(mutableSetOf()) { padIndex ->
                previousBindingsByPad[padIndex] != bindingsByPad[padIndex]
            }
        if (changedPadIndices.isEmpty()) return

        val pressedKeys = synchronized(connectionLock) {
            deviceToPadIndex.filterValues { it in changedPadIndices }.keys.flatMap { deviceId ->
                analogStatesByDeviceId.remove(deviceId)?.pressedKeys.orEmpty().map { deviceId to it }
            }
        }
        pressedKeys.forEach { (deviceId, keyCode) -> dispatchSyntheticKey(deviceId, keyCode, false) }
        if (emulationInputEnabled) {
            changedPadIndices.forEach(EmulatorBridge::resetPadState)
        }
    }

    private fun resetRightStickTriggerState() {
        val resets = synchronized(connectionLock) {
            analogStatesByDeviceId.mapNotNull { (deviceId, state) ->
                val padIndex = deviceToPadIndex[deviceId] ?: return@mapNotNull null
                val reset = RightStickTriggerReset(
                    padIndex = padIndex,
                    releaseRightStickY = state.prevRightStickYFromTriggers != 0f,
                    releaseL2PadKey = state.prevLTPadKey.takeIf { state.prevLT != 0f },
                    releaseR2PadKey = state.prevRTPadKey.takeIf { state.prevRT != 0f }
                )
                state.prevRightY = 0f
                state.prevLT = 0f
                state.prevRT = 0f
                state.prevRightStickYFromTriggers = 0f
                reset
            }
        }
        if (!emulationInputEnabled) return

        resets.forEach { reset ->
            if (reset.releaseRightStickY) {
                EmulatorBridge.setPadButton(reset.padIndex, PadKey.RightStickUp, 0, false)
                EmulatorBridge.setPadButton(reset.padIndex, PadKey.RightStickDown, 0, false)
            }
            reset.releaseL2PadKey?.let { padKey ->
                EmulatorBridge.setPadButton(reset.padIndex, padKey, 0, false)
            }
            reset.releaseR2PadKey?.let { padKey ->
                EmulatorBridge.setPadButton(reset.padIndex, padKey, 0, false)
            }
        }
    }

    private fun mapKeyCodeToShortcutActionId(padIndex: Int, keyCode: Int): String? {
        return customShortcutBindingsByPadAndKeyCode[normalizePadIndex(padIndex)]?.get(keyCode)
    }

    private fun shouldUseAnalogTriggerAxisForRightStickMapping(device: InputDevice?, padKey: Int): Boolean {
        return when (padKey) {
            PadKey.L2 -> rightStickDownToL2 && hasTriggerAxes(device)
            PadKey.R2 -> rightStickUpToR2 && hasTriggerAxes(device)
            else -> false
        }
    }

    /** The pad button a trigger pulled to [value] presses that far, or null if it presses none or acts as a key. */
    private fun mapTriggerAxis(
        deviceId: Int, padIndex: Int, layout: GamepadLayout, left: Boolean, value: Float, state: AnalogState
    ): Int? {
        val actionId = resolveMappedActionIdForTriggerAxis(
            triggerActionId = if (left) "l2" else "r2",
            customBindings = customBindingsByPad[normalizePadIndex(padIndex)].orEmpty(),
            standardKeyCode = layout::standardKeyCode
        )
        val pull = if (left) state.leftPull else state.rightPull
        val changed = pull.update(value) { actionId != null && actsAsKey(padIndex, actionId) }
        // Most pads send a key with the axis; for the others the axis has to press it.
        if (changed && !layout.triggersHaveKeys) dispatchAxisKey(deviceId, layout.triggerKeyCode(left), pull.isDown, state)
        return if (pull.actsAsKey) null else actionId?.let { actionsById[it]?.padKey }
    }

    private fun dispatchAxisKey(deviceId: Int, keyCode: Int, pressed: Boolean, state: AnalogState) {
        if (pressed) state.pressedKeys.add(keyCode) else if (!state.pressedKeys.remove(keyCode)) return
        dispatchSyntheticKey(deviceId, keyCode, pressed)
    }

    /** A binding is kept as the [keyCode] the pad sends; the defaults go by [standardKeyCode]. */
    internal fun resolveMappedActionIdForKeyCode(
        keyCode: Int,
        customBindings: Map<String, Int>,
        standardKeyCode: Int = keyCode
    ): String? {
        customBindings.entries.firstOrNull { (_, mappedKeyCode) -> mappedKeyCode == keyCode }
            ?.let { return it.key }
        val defaultAction = mappableActions.firstOrNull { standardKeyCode in it.defaultKeyCodes } ?: return null
        return defaultAction.id.takeUnless { it in customBindings }
    }

    internal fun resolveMappedActionIdForTriggerAxis(
        triggerActionId: String,
        customBindings: Map<String, Int>,
        standardKeyCode: (Int) -> Int = { it }
    ): String? {
        val triggerAction = actionsById[triggerActionId] ?: return null
        customBindings.entries.firstOrNull { (_, keyCode) -> standardKeyCode(keyCode) in triggerAction.defaultKeyCodes }
            ?.let { return it.key }
        return triggerActionId.takeUnless { it in customBindings }
    }

    private fun remapTriggerPadKeyForRightStick(padKey: Int): Int {
        return when (padKey) {
            PadKey.L2 -> if (rightStickDownToL2) PadKey.RightStickDown else PadKey.L2
            PadKey.R2 -> if (rightStickUpToR2) PadKey.RightStickUp else PadKey.R2
            else -> padKey
        }
    }

    /**
     * Full per-stick shaping pipeline, in order:
     *  1. Negative deadzone: expands the raw input before the inner deadzone, so the
     *     stick leaves the deadzone sooner and reports movement earlier. This is the
     *     countermeasure for a game (or pad) whose built-in deadzone swallows small
     *     deflections; true center still reads 0 because the inner deadzone below
     *     re-zeroes it.
     *  2. Inner deadzone (existing): ignores center noise.
     *  3. Response curve: exponent applied to the post-deadzone magnitude. 1.0 is
     *     linear, above 1.0 gives finer control near center, below 1.0 reacts faster.
     *  4. Sensitivity: linear output scale (existing).
     *  5. Anti-deadzone: lifts any non-zero output to a minimum floor, so a game with
     *     its own large deadzone responds the instant the stick moves. True center
     *     (output == 0) always stays 0.
     */
    internal fun shapeStickAxis(
        value: Float,
        deadzone: Float,
        sensitivity: Float,
        negativeDeadzone: Float = 0f,
        antiDeadzone: Float = 0f,
        curve: Float = 1f
    ): Float {
        val raw = value.coerceIn(-1f, 1f)
        val negative = negativeDeadzone.coerceIn(0f, 0.3f)
        val expanded = if (negative > 0f) {
            (raw / (1f - negative)).coerceIn(-1f, 1f)
        } else {
            raw
        }
        val deadzoned = applyDeadzone(expanded, deadzone)
        if (deadzoned == 0f) return 0f
        val exponent = curve.coerceIn(0.5f, 2f)
        val curved = if (exponent != 1f) {
            sign(deadzoned) * abs(deadzoned).pow(exponent)
        } else {
            deadzoned
        }
        val scaled = (curved * sensitivity.coerceIn(0.5f, 2f)).coerceIn(-1f, 1f)
        val anti = antiDeadzone.coerceIn(0f, 0.5f)
        if (anti <= 0f || scaled == 0f) return scaled
        return (sign(scaled) * (anti + abs(scaled) * (1f - anti))).coerceIn(-1f, 1f)
    }

    private fun processStickAxis(
        value: Float,
        sensitivity: Float,
        negativeDeadzone: Float = 0f,
        antiDeadzone: Float = 0f,
        curve: Float = 1f
    ): Float = shapeStickAxis(
        value = value,
        deadzone = analogDeadzone,
        sensitivity = sensitivity,
        negativeDeadzone = negativeDeadzone,
        antiDeadzone = antiDeadzone,
        curve = curve
    )

    private fun applyDeadzone(value: Float, deadzoneFraction: Float): Float {
        val deadzone = deadzoneFraction.coerceIn(0f, 0.35f)
        val magnitude = abs(value)
        if (magnitude <= deadzone) return 0f
        val normalized = ((magnitude - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)
        return normalized * sign(value)
    }

    private fun normalizePadIndex(padIndex: Int): Int = padIndex.coerceIn(0, MAX_PAD_SLOTS - 1)

    private fun isFingerprintUinputDevice(device: InputDevice): Boolean {
        val name = device.name.lowercase(Locale.ROOT)
        return FINGERPRINT_UINPUT_DEVICE_TOKENS.any { token ->
            name == token || name.startsWith("$token ") || name.startsWith("$token-") || name.startsWith("${token}_")
        }
    }

    private fun hasRecognizedGamepadButton(device: InputDevice): Boolean {
        return try {
            device.hasKeys(*GAMEPAD_BUTTON_KEY_CODES).any { it }
        } catch (_: Exception) {
            false
        }
    }

    private fun gamepadDeviceKey(device: InputDevice): String {
        val descriptor = runCatching { device.descriptor }.getOrNull()
        if (!descriptor.isNullOrBlank()) return descriptor
        return "${device.vendorId}:${device.productId}:${device.name}"
    }

    @SuppressLint("NewApi")
    private fun isExternalDevice(device: InputDevice): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && device.isExternal

    private fun hasRecognizedJoystickAxis(device: InputDevice): Boolean {
        return device.motionRanges.any { range ->
            (range.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
                range.axis in JOYSTICK_AXIS_CODES
        }
    }

    private fun hasTriggerAxes(device: InputDevice?): Boolean =
        device != null && profileOf(device).layout?.hasTriggerAxes == true

    private fun resolvePadIndexForDevice(deviceId: Int): Int? {
        // The listener keeps the slots current; an event can only be quicker than its first call.
        if (deviceId !in knownDeviceIds) refreshConnectedGamepads()
        return synchronized(connectionLock) { deviceToPadIndex[deviceId] } ?: resolveSiblingPadIndex(deviceId)
    }

    /** Secondary evdev nodes of an assigned controller share its pad (same descriptor, else same vendor:product). */
    private fun resolveSiblingPadIndex(deviceId: Int): Int? {
        val device = InputDevice.getDevice(deviceId) ?: return null
        if (device.isVirtual) return null
        // A second controller is a player of its own, for whom there is no slot here.
        if (isGameController(device)) return null
        val key = gamepadDeviceKey(device)
        val keyMatches = linkedSetOf<Int>()
        val candidates = linkedSetOf<Int>()
        synchronized(connectionLock) {
            for ((otherId, pad) in deviceToPadIndex) {
                val other = InputDevice.getDevice(otherId) ?: continue
                if (gamepadDeviceKey(other) == key) {
                    keyMatches.add(pad)
                } else if (device.vendorId != 0 && device.vendorId == other.vendorId &&
                    device.productId == other.productId
                ) candidates.add(pad)
            }
        }
        // Identical pads can share a key (blank descriptor): only a unique match is trustworthy.
        if (keyMatches.isNotEmpty()) return keyMatches.singleOrNull()
        return candidates.singleOrNull()
    }

    private fun refreshConnectedGamepads(): List<ConnectedGamepad> {
        val releasedAssignments = mutableListOf<Pair<Int, Int>>()
        val liveDeviceIds = InputDevice.getDeviceIds().toSet()
        deviceProfiles.keys.retainAll(liveDeviceIds)
        val connectedSnapshot = synchronized(connectionLock) {
            heldAxisButtons.removeAll { it.first !in liveDeviceIds }
            axisBaselines.keys.removeAll { it.first !in liveDeviceIds }
            selectHeldKeys.removeAll { it.first !in liveDeviceIds }
            hotkeyHeldKeys.keys.removeAll { it.first !in liveDeviceIds }
            val connectedDevices = buildList {
                for (deviceId in liveDeviceIds) {
                    val device = InputDevice.getDevice(deviceId) ?: continue
                    if (isGameController(device)) {
                        add(device)
                    }
                }
            }
            val previousAssignments = deviceToPadIndex.toMap()
            val deviceKeysByDeviceId = connectedDevices.associate { it.id to gamepadDeviceKey(it) }
            val externalDeviceIds = connectedDevices
                .filter { isExternalDevice(it) }
                .mapTo(mutableSetOf()) { it.id }
            val updatedAssignments = assignConnectedGamepadSlots(
                previousAssignments = previousAssignments,
                connectedDeviceIds = connectedDevices.map { it.id },
                singleGamepadReplacesTouch = singleGamepadReplacesTouch,
                preferExternalGamepadAsPlayerOne = preferExternalGamepadAsPlayerOne,
                externalDeviceIds = externalDeviceIds,
                deviceKeysByDeviceId = deviceKeysByDeviceId,
                padDeviceKeys = deviceAssignmentKeysByPad,
                ignoredDeviceKeys = ignoredDeviceKeys
            )

            previousAssignments.forEach { (deviceId, padIndex) ->
                if (updatedAssignments[deviceId] != padIndex) {
                    analogStatesByDeviceId.remove(deviceId)
                    releasedAssignments += (padIndex to deviceId)
                }
            }

            deviceToPadIndex.clear()
            deviceToPadIndex.putAll(updatedAssignments)
            knownDeviceIds = liveDeviceIds

            val snapshot = connectedDevices.mapNotNull { device ->
                val padIndex = deviceToPadIndex[device.id] ?: return@mapNotNull null
                ConnectedGamepad(
                    padIndex = padIndex,
                    deviceId = device.id,
                    name = device.name.ifBlank { "Controller ${padIndex + 1}" }
                )
            }.sortedBy { it.padIndex }
            connectedGamepadSnapshot = snapshot
            _availableGamepadsState.value = connectedDevices.map { device ->
                AvailableGamepad(
                    key = deviceKeysByDeviceId.getValue(device.id),
                    deviceId = device.id,
                    name = device.name.ifBlank { "Controller" },
                    isExternal = isExternalDevice(device),
                    padIndex = deviceToPadIndex[device.id]
                )
            }
            snapshot
        }

        releasedAssignments.forEach { (padIndex, _) ->
            if (emulationInputEnabled) {
                EmulatorBridge.resetPadState(padIndex)
            }
        }

        _connectedGamepadCountState.value = connectedSnapshot.size
        return connectedSnapshot
    }

    private fun resetAnalogState() {
        synchronized(connectionLock) {
            analogStatesByDeviceId.clear()
        }
    }

    internal fun assignConnectedGamepadSlots(
        previousAssignments: Map<Int, Int>,
        connectedDeviceIds: List<Int>,
        singleGamepadReplacesTouch: Boolean,
        preferExternalGamepadAsPlayerOne: Boolean = false,
        externalDeviceIds: Set<Int> = emptySet(),
        deviceKeysByDeviceId: Map<Int, String> = emptyMap(),
        padDeviceKeys: Map<Int, String> = emptyMap(),
        ignoredDeviceKeys: Set<String> = emptySet()
    ): LinkedHashMap<Int, Int> {
        val connectedIds = connectedDeviceIds.distinct().filterNot { deviceId ->
            deviceKeysByDeviceId[deviceId]?.let { it in ignoredDeviceKeys } == true
        }
        val connectedIdSet = connectedIds.toSet()
        val stableDeviceIds = buildList {
            addAll(
                previousAssignments.entries
                    .sortedBy { it.value }
                    .map { it.key }
                    .filter { it in connectedIdSet }
            )
            connectedIds.forEach { deviceId ->
                if (deviceId !in previousAssignments) {
                    add(deviceId)
                }
            }
        }
        val orderedDeviceIds = if (preferExternalGamepadAsPlayerOne) {
            stableDeviceIds.filter { it in externalDeviceIds } +
                stableDeviceIds.filterNot { it in externalDeviceIds }
        } else {
            stableDeviceIds
        }
        val assignments = linkedMapOf<Int, Int>()
        val assignedDeviceIds = mutableSetOf<Int>()
        padDeviceKeys.toSortedMap().forEach { (padIndex, deviceKey) ->
            if (padIndex !in 0 until MAX_PAD_SLOTS || deviceKey.isBlank()) return@forEach
            val deviceId = orderedDeviceIds.firstOrNull { candidate ->
                candidate !in assignedDeviceIds && deviceKeysByDeviceId[candidate] == deviceKey
            } ?: return@forEach
            assignments[deviceId] = padIndex
            assignedDeviceIds += deviceId
        }
        val claimedPadIndices = assignments.values.toSet()
        val remainingPadIndices = desiredPadIndices(
            connectedGamepadCount = orderedDeviceIds.size,
            singleGamepadReplacesTouch = singleGamepadReplacesTouch
        ).filterNot { it in claimedPadIndices }
        orderedDeviceIds.asSequence()
            .filterNot { it in assignedDeviceIds }
            .zip(remainingPadIndices.asSequence())
            .forEach { (deviceId, padIndex) -> assignments[deviceId] = padIndex }
        return assignments
    }

    private fun desiredPadIndices(
        connectedGamepadCount: Int,
        singleGamepadReplacesTouch: Boolean = this.singleGamepadReplacesTouch
    ): List<Int> {
        val visibleGamepadCount = connectedGamepadCount.coerceIn(0, MAX_PAD_SLOTS)
        // Touch visibility is independent of the PSP's single controller port.
        return if (visibleGamepadCount <= 0) emptyList() else listOf(0)
    }
}
