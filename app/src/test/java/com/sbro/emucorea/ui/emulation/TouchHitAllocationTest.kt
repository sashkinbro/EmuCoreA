package com.sbro.emucorea.ui.emulation

import androidx.compose.ui.geometry.Rect
import java.lang.management.ManagementFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A finger moving over the pad checks which buttons it is on without allocating. Measured
 * with the JVM's per-thread allocation counter over many moves.
 */
class TouchHitAllocationTest {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    private fun allocatedBy(block: () -> Unit): Long {
        block() // warm up (class loading, JIT)
        block()
        val before = threads.getThreadAllocatedBytes(Thread.currentThread().id)
        block()
        return threads.getThreadAllocatedBytes(Thread.currentThread().id) - before
    }

    private val bounds = (0 until 24).associate { "button$it" to Rect(it * 50f, 0f, it * 50f + 60f, 60f) }

    @Test fun movingInsideTheSameButtonsAllocatesNothing() {
        var changes = 0
        val input = TouchButtonInput(
            hitTargets = TouchButtonHitIndex(bounds)::targetsAt,
            isTapToHold = { false },
            onPressChange = { _, _ -> changes++ },
            onClick = {},
            onHaptic = { _, _ -> }
        )
        // The finger ids of a long session are large, so a boxed Long key would allocate.
        val pointerId = 1_000_000L
        input.down(pointerId, 55f, 30f)
        assertEquals(setOf("button0", "button1"), input.pressedTargets)
        changes = 0
        val shown = input.pressedTargets
        val bytes = allocatedBy {
            for (i in 0 until 20_000) input.move(pointerId, 51f + (i % 8), 30f + (i % 7))
        }
        assertEquals("moves inside the same buttons were seen as changes", 0, changes)
        assertSame(shown, input.pressedTargets)
        assertTrue("allocated $bytes bytes for 20000 moves", bytes < 1_024)
    }

    @Test fun theIndexFindsTheSameButtonsAsTheRects() {
        val index = TouchButtonHitIndex(bounds)
        for (x in -10..1230 step 5) for (y in listOf(-1f, 0f, 30f, 59.9f, 60f)) {
            assertEquals("$x, $y", touchButtonTargetsAt(bounds, x.toFloat(), y), index.targetsAt(x.toFloat(), y))
        }
    }
}
