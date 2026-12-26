// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.common.helppreview

import android.graphics.Canvas
import com.sbro.emucorea.ui.common.helppreview.GfxKit.AMBER
import com.sbro.emucorea.ui.common.helppreview.GfxKit.BLUE
import com.sbro.emucorea.ui.common.helppreview.GfxKit.MUTED
import com.sbro.emucorea.ui.common.helppreview.GfxKit.PLAIN
import com.sbro.emucorea.ui.common.helppreview.GfxKit.TEAL

// Hardware renderer fixes: what each glitch looks like before the fix and the clean picture after it.

/** A badge plate in this side's corner; returns its centre x (centre y is [badgeY]). */
private fun badge(c: Canvas, w: Float, d: Float, after: Boolean, hw: Float, hh: Float): Float {
    val cx = GfxKit.badgeX(after, w, hw, d)
    GfxIcons.plate(c, cx, GfxKit.badgeTop(d) + hh, hw, hh, d)
    return cx
}

private fun badgeY(d: Float, hh: Float) = GfxKit.badgeTop(d) + hh

/**
 * Hardware download mode: the accurate mode copies frames back from the GPU (moving dots), so glow effects
 * work but the picture hitches; a fast mode skips the copy: smooth, but the glow is gone.
 */
internal val gfxDownloadMode = PreviewDrawer { c, w, h, t, after, scene, d ->
    val cycle = t % 1.7f
    val shown = if (!after && cycle > 1.45f) t - (cycle - 1.45f) else t
    scene.draw(c, w, h, shown, PLAIN)
    if (!after) GfxPost.bloom(c, scene, w, h, shown, 0.55f)
    val hw = 36f * d
    val hh = 13f * d
    val cx = badge(c, w, d, after, hw, hh)
    val cy = badgeY(d, hh)
    val gx = cx - hw + 13f * d
    val px = cx + hw - 11f * d
    GfxIcons.chip(c, gx, cy, 10f * d, BLUE, gpu = true, spin = t * 6f)
    GfxIcons.chip(c, px, cy, 10f * d, AMBER, gpu = false)
    val x0 = gx + 11f * d
    val x1 = px - 10f * d
    GfxKit.stroke.color = if (after) 0x33FFFFFF else 0x66FFFFFF
    GfxKit.stroke.strokeWidth = 1.5f * d
    c.drawLine(x0, cy, x1, cy, GfxKit.stroke)
    if (after) {
        GfxIcons.cross(c, (x0 + x1) / 2f, cy, 5f * d, MUTED)
    } else {
        for (k in 0 until 3) {
            val f = ((t * 1.2f + k / 3f) % 1f)
            GfxKit.fill.color = TEAL
            c.drawCircle(x0 + (x1 - x0) * f, cy, 2.2f * d, GfxKit.fill)
        }
    }
}
