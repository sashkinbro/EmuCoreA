// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.common.helppreview

import android.graphics.Canvas
import android.graphics.Paint
import com.sbro.emucorea.ui.common.helppreview.EmuKit.AMBER
import com.sbro.emucorea.ui.common.helppreview.EmuKit.GREEN
import com.sbro.emucorea.ui.common.helppreview.EmuKit.INK
import com.sbro.emucorea.ui.common.helppreview.EmuKit.MUTED
import com.sbro.emucorea.ui.common.helppreview.EmuKit.TEAL
import com.sbro.emucorea.ui.common.helppreview.EmuKit.alpha
import com.sbro.emucorea.ui.common.helppreview.EmuKit.ease
import com.sbro.emucorea.ui.common.helppreview.EmuKit.fill
import com.sbro.emucorea.ui.common.helppreview.EmuKit.frac
import com.sbro.emucorea.ui.common.helppreview.EmuKit.rect
import com.sbro.emucorea.ui.common.helppreview.EmuKit.sideX
import com.sbro.emucorea.ui.common.helppreview.EmuKit.stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val PLAIN = SceneOptions()
private val TENTHS = Array(100) { "${it / 10}.${it % 10}" }

/** Black over the picture, for fades between phases. */
private fun fade(c: Canvas, w: Float, h: Float, a: Float) {
    if (a <= 0.005f) return
    fill.style = Paint.Style.FILL
    fill.color = alpha(0xFF000000.toInt(), a)
    c.drawRect(0f, 0f, w, h, fill)
}

/** A spinning UMD (the PSP game disc in its shell), scaling in. */
private fun drawDisc(c: Canvas, cx: Float, cy: Float, r: Float, spin: Float, u: Float) {
    if (r > 0.5f) PspKit.umd(c, cx, cy, r, spin, u)
}

/** Fast disc loading; the loading screen is centred for a side-by-side layout when [centered]. */
internal fun fastCdvd(centered: Boolean) = CustomPreview(
    layout = if (centered) PreviewLayout.SideBySide else PreviewLayout.Split,
    drawer = { c, w, h, t, after, scene, d ->
        val u = h / 100f
        val loop = 6f
        val lt = t % loop
        val loadEnd = if (after) 1.1f else 3.8f
        val cx = if (centered) w / 2f else sideX(w, after)
        if (lt < loadEnd) {
            EmuKit.backdrop(c, w, h)
            val raw = lt / loadEnd
            // Strict disc timing loads in fits and starts.
            val p = if (after) raw else (raw - 0.05f * sin(raw * PI.toFloat() * 4f)).coerceIn(0f, 1f)
            val r = h * 0.14f
            val cy = h * 0.56f
            drawDisc(c, cx, cy, r, lt * (if (after) 3f else 1.2f), u)
            rect.set(cx - r * 1.4f, cy - r * 1.4f, cx + r * 1.4f, cy + r * 1.4f)
            stroke.strokeWidth = u * 1.4f
            stroke.color = 0x22FFFFFF
            c.drawArc(rect, 0f, 360f, false, stroke)
            stroke.color = if (after) TEAL else AMBER
            c.drawArc(rect, -90f, 360f * p, false, stroke)
            EmuKit.label(c, EmuKit.num((p * 100f).roundToInt()), cx + u * 1.5f, cy + r * 2.1f, u * 7f, INK, Paint.Align.RIGHT)
            EmuKit.label(c, "%", cx + u * 2.5f, cy + r * 2.1f, u * 4.5f, MUTED, Paint.Align.LEFT)
            // Data streaming off the disc.
            for (i in 0 until 6) {
                val a = frac(lt * (if (after) 2.4f else 0.9f) + i / 6f)
                val ang = i * 1.1f + lt
                fill.color = alpha(if (after) TEAL else AMBER, 1f - a)
                c.drawCircle(cx + cos(ang) * r * (0.4f + a * 1.6f), cy + sin(ang) * r * (0.4f + a * 1.6f), u * 0.9f, fill)
            }
        } else {
            scene.draw(c, w, h, lt - loadEnd + 1.5f, PLAIN)
            fade(c, w, h, 1f - ease((lt - loadEnd) / 0.3f))
        }
        fade(c, w, h, max(1f - lt / 0.15f, (lt - (loop - 0.25f)) / 0.25f))
        val secs = (min(lt, loadEnd) * 10f).toInt().coerceIn(0, 99)
        EmuKit.readout(c, cx, overlayY(d, u, 6f), TENTHS[secs], "s",
            if (lt < loadEnd) INK else if (after) GREEN else AMBER, u, 8f)
    },
    usesScene = true
)
