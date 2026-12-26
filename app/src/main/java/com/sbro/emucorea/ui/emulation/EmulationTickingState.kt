// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.emulation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy

/**
 * The state without what changes by itself while a game runs: the play time and the performance figures
 * change every second, a toast comes and goes. The screen and its menu read this one; the few places that
 * show those values read them from the full state in a [RecomposeScope] of their own.
 */
internal fun EmulationUiState.withoutTickingValues(): EmulationUiState = copy(
    activePlayTimeMs = 0L,
    fps = "",
    speedPercent = 0f,
    speedLevel = EmulationSpeedLevel.Full,
    performanceOverlayText = "",
    performanceOverlayHeader = "",
    toastMessage = null
)

@Composable
internal fun State<EmulationUiState>.rememberCalmState(): State<EmulationUiState> = remember(this) {
    derivedStateOf(structuralEqualityPolicy()) { value.withoutTickingValues() }
}

/** State read in [content] recomposes only [content], not what is around it. */
@Composable
internal fun RecomposeScope(content: @Composable () -> Unit) = content()
