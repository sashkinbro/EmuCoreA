// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.common

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn

internal fun appScreenEnterTransition(): EnterTransition =
    fadeIn(animationSpec = tween(durationMillis = 260, delayMillis = 70, easing = EaseOut)) +
        scaleIn(initialScale = 0.96f, animationSpec = tween(260, delayMillis = 70, easing = EaseOut))

internal fun appScreenExitTransition(): ExitTransition = ExitTransition.None

internal fun appScreenPopEnterTransition(): EnterTransition =
    scaleIn(initialScale = 0.96f, animationSpec = tween(260, delayMillis = 70, easing = EaseOut))

internal fun appScreenPopExitTransition(): ExitTransition =
    fadeOut(animationSpec = tween(durationMillis = 260, delayMillis = 70, easing = EaseOut))
