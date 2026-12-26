// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.emulation

import androidx.collection.MutableLongObjectMap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

internal fun touchButtonTargetsAt(bounds: Map<String, Rect>, x: Float, y: Float): Set<String> {
    val position = Offset(x, y)
    return bounds.filterValues { it.contains(position) }.keys
}

/**
 * [touchButtonTargetsAt] for the touch loop, which asks on every finger move: coordinates sit in
 * arrays, and each combination of buttons gets its set once, so a move allocates nothing.
 * Main thread only.
 */
internal class TouchButtonHitIndex(private val bounds: Map<String, Rect>) {
    private val ids = bounds.keys.toTypedArray()
    private val edges = FloatArray(ids.size * 4).also { edges ->
        bounds.values.forEachIndexed { index, rect ->
            edges[index * 4] = rect.left
            edges[index * 4 + 1] = rect.top
            edges[index * 4 + 2] = rect.right
            edges[index * 4 + 3] = rect.bottom
        }
    }
    private val sets = MutableLongObjectMap<Set<String>>()

    fun targetsAt(x: Float, y: Float): Set<String> {
        // One bit per button; more than 64 in one group is not a layout anyone can touch.
        if (ids.size > Long.SIZE_BITS) return touchButtonTargetsAt(bounds, x, y)
        var mask = 0L
        for (i in ids.indices) {
            val e = i * 4
            // Same edges as Rect.contains: left and top inside, right and bottom outside.
            if (x >= edges[e] && y >= edges[e + 1] && x < edges[e + 2] && y < edges[e + 3]) mask = mask or (1L shl i)
        }
        if (mask == 0L) return emptySet()
        return sets[mask] ?: ids.filterIndexedTo(LinkedHashSet()) { i, _ -> mask and (1L shl i) != 0L }
            .also { sets[mask] = it }
    }
}

internal class TouchButtonPressOwners {
    private val counts = mutableMapOf<String, Int>()

    fun handler(actionId: String, dispatch: (Boolean) -> Unit): (Boolean) -> Unit {
        var active = false
        return handler@{ pressed ->
            if (active == pressed) return@handler
            active = pressed
            val previousCount = counts[actionId] ?: 0
            val count = previousCount + if (pressed) 1 else -1
            if (count == 0) counts.remove(actionId) else counts[actionId] = count
            if (previousCount == 0 || count == 0) dispatch(pressed)
        }
    }
}

/** The buttons under a point. Its own type, since a function type would box both coordinates on every move. */
internal fun interface TouchHitTargets {
    fun at(x: Float, y: Float): Set<String>
}

/** Tracks each finger independently so a button stays pressed until its last finger leaves. */
internal class TouchButtonInput(
    private val hitTargets: TouchHitTargets,
    private val isTapToHold: (String) -> Boolean,
    private val onPressChange: (String, Boolean) -> Unit,
    private val onClick: (String) -> Unit,
    private val onHaptic: (Set<String>, Boolean) -> Unit
) {
    private val activeTargets = MutableLongObjectMap<Set<String>>()
    private val downTargets = MutableLongObjectMap<Set<String>>()
    private val latchedTargets = mutableSetOf<String>()

    /** Every button shown pressed. The same object until something changes. */
    var pressedTargets: Set<String> = emptySet()
        private set

    private fun heldTargets(): Set<String> {
        val held = LinkedHashSet<String>()
        activeTargets.forEachValue { held += it }
        return held
    }

    private fun refreshPressed() {
        pressedTargets = heldTargets() + latchedTargets
    }

    fun down(pointerId: Long, x: Float, y: Float): Boolean {
        val targets = hitTargets.at(x, y)
        if (targets.isEmpty()) return false
        downTargets[pointerId] = targets
        updateTargets(pointerId, targets)
        return true
    }

    fun move(pointerId: Long, x: Float, y: Float): Boolean {
        if (pointerId !in downTargets) return false
        updateTargets(pointerId, hitTargets.at(x, y))
        return true
    }

    fun up(pointerId: Long, x: Float, y: Float): Boolean {
        val initialTargets = downTargets.remove(pointerId) ?: return false
        val releasedOn = hitTargets.at(x, y)
        updateTargets(pointerId, emptySet())
        (initialTargets intersect releasedOn).forEach { target ->
            if (isTapToHold(target)) {
                val pressed = if (latchedTargets.remove(target)) false else {
                    latchedTargets.add(target)
                    true
                }
                onPressChange(target, pressed)
            } else {
                onClick(target)
            }
        }
        refreshPressed()
        return true
    }

    fun cancelPointers() {
        val released = heldTargets()
        activeTargets.clear()
        downTargets.clear()
        refreshPressed()
        released.filterNot(isTapToHold).forEach { onPressChange(it, false) }
    }

    fun clear() {
        latchedTargets.toList().forEach { onPressChange(it, false) }
        latchedTargets.clear()
        cancelPointers()
    }

    private fun updateTargets(pointerId: Long, targets: Set<String>) {
        if (activeTargets[pointerId].orEmpty() == targets) return
        val previouslyActive = heldTargets()
        if (targets.isEmpty()) activeTargets.remove(pointerId) else activeTargets[pointerId] = targets
        val currentlyActive = heldTargets()
        pressedTargets = currentlyActive + latchedTargets
        val released = previouslyActive - currentlyActive
        val pressed = currentlyActive - previouslyActive
        released.filterNot(isTapToHold).forEach { onPressChange(it, false) }
        if (targets.isEmpty() && released.isNotEmpty()) onHaptic(released, false)
        if (pressed.isNotEmpty()) onHaptic(pressed, true)
        pressed.filterNot(isTapToHold).forEach { onPressChange(it, true) }
    }
}
