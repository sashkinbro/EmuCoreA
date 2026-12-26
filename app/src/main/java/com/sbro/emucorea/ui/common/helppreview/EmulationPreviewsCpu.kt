// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.common.helppreview

import com.sbro.emucorea.R
import com.sbro.emucorea.ui.common.helppreview.EmuKit.AMBER
import com.sbro.emucorea.ui.common.helppreview.EmuKit.GREEN
import com.sbro.emucorea.ui.common.helppreview.EmuKit.INK
import com.sbro.emucorea.ui.common.helppreview.EmuKit.TEAL
import com.sbro.emucorea.ui.common.helppreview.EmuKit.alpha
import com.sbro.emucorea.ui.common.helppreview.EmuKit.sideX
import kotlin.math.roundToInt
import kotlin.math.sin

/** The processor a recompiler can be switched for, and how slow its interpreter feels. */
internal enum class RecUnit(val tag: String, val slow: Float, val color: Int) {
    /** The PSP's main processor. */
    CPU("CPU", 0.24f, TEAL)
}

/**
 * Recompiler off/on: with the interpreter the game crawls in slow motion and the speed dial sits low;
 * with the recompiler it runs at full speed. A chip tagged with the processor sits beside the dial.
 */
internal fun recompilerPreview(unit: RecUnit, centered: Boolean = false) = CustomPreview(
    drawer = { c, w, h, t, after, scene, _ ->
        val u = h / 100f
        // Interpreted code is slow and a little uneven; recompiled code runs at the game's own pace.
        val st = if (after) t else t * unit.slow + 0.05f * sin(t * 5.3f)
        scene.draw(c, w, h, st, SceneOptions())
        val speed = if (after) 1f else unit.slow + 0.03f * sin(t * 7.1f)
        val cx = if (centered) w / 2f else sideX(w, after)
        val cy = if (centered) h * 0.2f else h * 0.32f
        EmuKit.card(c, cx - u * 29f, cy - u * 11f, cx + u * 29f, cy + u * 11f, u)
        EmuKit.chip(c, cx - u * 18f, cy, u * 11f, unit.color, unit.tag, u)
        val gx = cx + u * 4f
        EmuKit.gauge(c, gx, cy + u * 4f, u * 9f, speed, if (after) GREEN else AMBER, u)
        val pct = (speed * 100f).roundToInt()
        EmuKit.label(c, EmuKit.num(pct), cx + u * 20f, cy - u * 1.5f, u * 8f, if (after) GREEN else AMBER)
        EmuKit.label(c, "%", cx + u * 20f, cy + u * 6f, u * 5f, alpha(INK, 0.7f))
    },
    usesScene = true,
    layout = if (centered) PreviewLayout.SideBySide else PreviewLayout.Split,
    labels = R.string.help_preview_off to R.string.help_preview_on
)
