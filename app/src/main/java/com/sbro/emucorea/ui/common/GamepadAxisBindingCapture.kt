package com.sbro.emucorea.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import com.sbro.emucorea.core.GamepadManager

/**
 * Lets a trigger or a d-pad that is only an axis be bound while a dialog waits for a button. A dialog
 * is a window of its own, so what the controller sends there never reaches the activity.
 */
@Composable
fun GamepadAxisBindingCapture() {
    val window = LocalView.current.rootView
    DisposableEffect(window) {
        window.setOnGenericMotionListener { _, event -> GamepadManager.handleMotionBindingCapture(event) }
        onDispose { window.setOnGenericMotionListener(null) }
    }
}
