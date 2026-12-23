package com.sbro.emucorea.ui.emulation

import com.sbro.emucorea.ui.emulation.EmulationSpeedLevel.Fast
import com.sbro.emucorea.ui.emulation.EmulationSpeedLevel.Full
import com.sbro.emucorea.ui.emulation.EmulationSpeedLevel.Low
import com.sbro.emucorea.ui.emulation.EmulationSpeedLevel.Reduced
import com.sbro.emucorea.ui.emulation.EmulationSpeedLevel.Turbo
import org.junit.Assert.assertEquals
import org.junit.Test

class EmulationSpeedLevelTest {
    private fun levels(vararg rates: Float): List<EmulationSpeedLevel> {
        var level = Full
        return rates.map { rate -> emulationSpeedLevel(rate * 100f / 60f, level).also { level = it } }
    }

    @Test
    fun theLevelCountsLostFrames() {
        val expected = mapOf(59f to Full, 57.2f to Full, 56.8f to Reduced, 55.2f to Reduced, 54.8f to Low, 61f to Full, 64f to Fast, 120f to Turbo)
        for ((rate, level) in expected) assertEquals("$rate", listOf(level), levels(rate))
    }

    @Test
    fun theLevelDoesNotFlickerAroundALimit() {
        assertEquals(listOf(Reduced, Reduced, Reduced, Full), levels(56.8f, 57.2f, 57.8f, 58.2f))
        assertEquals(listOf(Low, Low, Reduced, Reduced), levels(54.8f, 55.8f, 56.2f, 55.2f))
    }

    @Test
    fun noFigureKeepsTheLevel() = assertEquals(listOf(Low, Low), levels(50f, 0f))
}
