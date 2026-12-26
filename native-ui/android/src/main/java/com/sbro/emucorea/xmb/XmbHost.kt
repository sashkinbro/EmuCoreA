// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.xmb

import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.ViewConfiguration

/**
 * Host-side hooks the native scene can call. The application installs the
 * listener and launches the selected game; the preview only logs it.
 *
 * UI-affecting hooks may be invoked from the OpenGL render thread (e.g. after
 * a launch flash completes inside nativeDraw), so they are marshaled onto the
 * Android main Looper.
 */
object XmbHost {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var gameListener: ((Int) -> Unit)? = null

    @Volatile
    private var focusListener: ((Int) -> Unit)? = null

    @Volatile
    private var exitListener: (() -> Unit)? = null

    @Volatile
    private var saveListener: ((Int) -> Unit)? = null

    @Volatile
    private var deleteSaveListener: ((Int) -> Unit)? = null

    @Volatile
    private var deleteGameListener: ((Int) -> Unit)? = null

    @Volatile
    private var settingsListener: ((IntArray) -> Unit)? = null

    @Volatile
    private var keyListener: ((Int) -> Unit)? = null

    @Volatile
    private var browserListener: ((String) -> Unit)? = null

    @Volatile
    var swapConfirmButton: Boolean = false

    /** On a TV: told whether the keys come from a remote, which has the arrows, OK and Back only. */
    @Volatile
    private var remoteListener: ((Boolean) -> Unit)? = null
    private var lastFromRemote: Boolean? = null
    private var okHeld = false
    private val okHoldReached = Runnable {
        if (okHeld) {
            okHeld = false
            keyListener?.invoke(7)
        }
    }

    /** Set on a TV only. A remote's OK then acts when it is let go, or as the options key when it is held. */
    fun setRemoteListener(listener: ((Boolean) -> Unit)?) {
        remoteListener = listener
        lastFromRemote = null
        okHeld = false
        mainHandler.removeCallbacks(okHoldReached)
    }

    private fun isRemote(event: KeyEvent): Boolean {
        val sources = event.device?.sources ?: return true
        return (sources and InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD &&
            (sources and InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK
    }

    /** The OK of a remote. False for every other key. */
    private fun handleRemoteOk(event: KeyEvent, listener: (Int) -> Unit): Boolean {
        val ok = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER ||
            event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        if (!ok) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            okHeld = true
            mainHandler.removeCallbacks(okHoldReached)
            mainHandler.postDelayed(okHoldReached, ViewConfiguration.getLongPressTimeout().toLong())
        } else if (event.action == KeyEvent.ACTION_UP) {
            mainHandler.removeCallbacks(okHoldReached)
            // The OK that opened the menu is let go here, but was not pressed here.
            if (okHeld && !event.isCanceled) listener(4)
            okHeld = false
        }
        return true
    }

    fun setGameListener(listener: ((Int) -> Unit)?) {
        gameListener = listener
    }

    fun setFocusListener(listener: ((Int) -> Unit)?) {
        focusListener = listener
    }

    fun setExitListener(listener: (() -> Unit)?) {
        exitListener = listener
    }

    fun setSaveListener(listener: ((Int) -> Unit)?) {
        saveListener = listener
    }

    fun setDeleteSaveListener(listener: ((Int) -> Unit)?) {
        deleteSaveListener = listener
    }

    fun setDeleteGameListener(listener: ((Int) -> Unit)?) {
        deleteGameListener = listener
    }

    fun setSettingsListener(listener: ((IntArray) -> Unit)?) {
        settingsListener = listener
    }

    fun setKeyListener(listener: ((Int) -> Unit)?) {
        keyListener = listener
    }

    @JvmStatic
    fun isActive(): Boolean = keyListener != null

    fun setBrowserListener(listener: ((String) -> Unit)?) {
        browserListener = listener
    }

    @JvmStatic
    fun onOpenBrowser(url: String) {
        mainHandler.post { browserListener?.invoke(url) }
    }

    @JvmStatic
    fun onGameSelected(index: Int) {
        mainHandler.post { gameListener?.invoke(index) }
    }

    @JvmStatic
    fun onGameFocused(index: Int) {
        mainHandler.post { focusListener?.invoke(index) }
    }

    @JvmStatic
    fun onExitRequested() {
        mainHandler.post { exitListener?.invoke() }
    }

    @JvmStatic
    fun onSaveSelected(index: Int) {
        mainHandler.post { saveListener?.invoke(index) }
    }

    @JvmStatic
    fun onDeleteSave(index: Int) {
        mainHandler.post { deleteSaveListener?.invoke(index) }
    }

    @JvmStatic
    fun onDeleteGame(index: Int) {
        mainHandler.post { deleteGameListener?.invoke(index) }
    }

    @JvmStatic
    fun onSettingsChanged(settings: IntArray) {
        val copy = settings.copyOf()
        mainHandler.post { settingsListener?.invoke(copy) }
    }

    /** Dispatches a hardware key to the active XMB host, if any. */
    @JvmStatic
    fun handleKeyEvent(event: KeyEvent): Boolean {
        val listener = keyListener ?: return false
        remoteListener?.let { onSource ->
            val fromRemote = isRemote(event)
            if (event.action == KeyEvent.ACTION_DOWN && lastFromRemote != fromRemote) {
                lastFromRemote = fromRemote
                onSource(fromRemote)
            }
            if (fromRemote && handleRemoteOk(event, listener)) return true
        }
        val code = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> 0
            KeyEvent.KEYCODE_DPAD_DOWN -> 1
            KeyEvent.KEYCODE_DPAD_LEFT -> 2
            KeyEvent.KEYCODE_DPAD_RIGHT -> 3
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> 4
            KeyEvent.KEYCODE_BUTTON_START -> 4 // starts the selected game, as on the PSP
            KeyEvent.KEYCODE_BUTTON_A -> if (swapConfirmButton) 5 else 4
            KeyEvent.KEYCODE_BUTTON_B -> if (swapConfirmButton) 4 else 5
            KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_SPACE -> 6
            else -> -1
        }
        if (code < 0) {
            return false
        }
        if (event.action != KeyEvent.ACTION_DOWN) {
            return true
        }
        if (event.repeatCount > 0 && code >= 4) {
            return true
        }
        listener(code)
        return true
    }
}
