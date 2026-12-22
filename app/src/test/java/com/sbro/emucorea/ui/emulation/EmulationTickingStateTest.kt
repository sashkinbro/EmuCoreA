package com.sbro.emucorea.ui.emulation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The game screen and its menu are not rebuilt by what changes every second of play. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmulationTickingStateTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aSecondOfPlayRecomposesOnlyWhatShowsIt() {
        val live = mutableStateOf(EmulationUiState(isRunning = true))
        var screen = 0
        var badge = 0
        var shownTime = -1L
        var shownSlot = -1
        compose.setContent {
            val state by live.rememberCalmState()
            screen++
            shownSlot = state.currentSlot
            RecomposeScope {
                badge++
                shownTime = live.value.activePlayTimeMs
            }
        }
        compose.waitForIdle()
        val screenAtStart = screen
        for (second in 1..10) {
            compose.runOnIdle {
                live.value = live.value.copy(
                    activePlayTimeMs = second * 1000L, fps = "$second", speedPercent = second.toFloat(),
                    performanceOverlayText = "text $second", toastMessage = "saved".takeIf { second % 2 == 0 }
                )
            }
            compose.waitForIdle()
        }
        assertEquals(10_000L, shownTime)
        assertEquals(11, badge)
        assertEquals("the screen was rebuilt", screenAtStart, screen)
        compose.runOnIdle { live.value = live.value.copy(currentSlot = 4) }
        compose.waitForIdle()
        assertEquals(4, shownSlot)
        assertEquals(screenAtStart + 1, screen)
    }
}
