// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.common.helppreview

import com.sbro.emucorea.ui.common.helppreview.EmuKit.AMBER
import com.sbro.emucorea.ui.common.helppreview.EmuKit.GREEN
import com.sbro.emucorea.ui.common.helppreview.EmuKit.INK
import com.sbro.emucorea.ui.common.helppreview.EmuKit.MUTED
import com.sbro.emucorea.ui.common.helppreview.EmuKit.TEAL
import com.sbro.emucorea.ui.common.helppreview.EmuKit.alpha
import com.sbro.emucorea.ui.common.helppreview.EmuKit.frac
import com.sbro.emucorea.ui.common.helppreview.EmuKit.sideX
import com.sbro.emucorea.ui.common.helppreview.EmuKit.stroke
import kotlin.math.sin

// App options of the PSP emulator that have no shared preview: target frame rate, rewind, firmware, DLC.

private val PLAIN = SceneOptions()

/** Target frame rate: Auto runs the game at its own 60 FPS; a 30 FPS target runs the whole game at half speed. */
internal val pspTargetFpsDrawer = PreviewDrawer { c, w, h, t, auto, scene, d ->
    val u = h / 100f
    scene.draw(c, w, h, if (auto) t else t * 0.5f, PLAIN)
    EmuKit.readout(c, sideX(w, auto), overlayY(d, u, 6f), if (auto) "60" else "30", "FPS", if (auto) GREEN else AMBER, u, 8f)
}

/**
 * Rewind: the game plays, then the rewind control is held. Off, nothing happens and the game runs on; on, the
 * picture runs backwards through the saved snapshots (ticks on the bar) and play resumes from there.
 */
internal val pspRewindDrawer = PreviewDrawer { c, w, h, t, on, scene, d ->
    Ck.d = d
    val u = h / 100f
    val loop = 5f
    val cycle = kotlin.math.floor(t / loop)
    val lt = t - cycle * loop
    val holdA = 2.4f
    val holdB = 3.6f
    // Game time: forward, then back at double speed while held (on), then forward again.
    val gt = when {
        !on || lt < holdA -> lt
        lt < holdB -> holdA - (lt - holdA) * 1.6f
        else -> holdA - (holdB - holdA) * 1.6f + (lt - holdB)
    }
    scene.draw(c, w, h, cycle * 3f + gt, PLAIN)
    val held = lt in holdA..holdB
    // Timeline with snapshot ticks.
    val l = w * 0.1f
    val r = w * 0.9f
    val y = h * 0.1f
    MiscKit.rr(c, l - u * 2f, y - u * 4f, r + u * 2f, y + u * 4f, u * 3f, 0xC00E141C.toInt())
    val span = 5f
    MiscKit.rr(c, l, y - u * 0.8f, r, y + u * 0.8f, u * 0.8f, alpha(INK, 0.2f))
    val head = l + (r - l) * (gt / span).coerceIn(0f, 1f)
    MiscKit.rr(c, l, y - u * 0.8f, head, y + u * 0.8f, u * 0.8f, if (on && held) AMBER else TEAL)
    if (on) {
        var s = 0.5f
        while (s < span) {
            val x = l + (r - l) * s / span
            if (s <= kotlin.math.max(gt, if (lt > holdA) holdA else 0f)) MiscKit.dot(c, x, y - u * 2.6f, u * 0.7f, alpha(INK, 0.7f))
            s += 0.5f
        }
    }
    MiscKit.dot(c, head, y, u * 1.8f, INK)
    // The rewind button, pressed while held.
    val bx = w * 0.88f
    val by = h * 0.62f
    val press = if (held) 1f else 0f
    MiscKit.dot(c, bx, by, u * 7f, alpha(if (held) TEAL else 0xFF1C2532.toInt(), 0.9f))
    MiscKit.ring(c, bx, by, u * 7f, alpha(INK, 0.5f), u * 0.5f)
    // Two left-pointing triangles: the rewind glyph.
    for (k in 0 until 2) {
        val ox = bx - u * 1.6f + k * u * 3.2f
        Ck.arrowHead(c, ox, by, u * 2.4f, 180f, INK)
    }
    if (held) Ck.finger(c, bx + u * 2f, by + u * 3f, h * 0.08f, press)
    if (!on && held) Ck.ban(c, bx, by - u * 12f, u * 4.5f)
}

/**
 * PSP firmware: not installed, the PSP screen shows the game's text in a plain fallback font and the PS1 game
 * and system sounds are crossed out; installed (6.61), the game's own font, PS1 games and the sounds work.
 */
internal val pspFirmwareDrawer = PreviewDrawer { c, w, h, t, installed, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    PspKit.psp(c, w * 0.5f, h * 0.37f, h * 0.2f, u = u)
    val sc = PspKit.screen
    c.save()
    c.clipRect(sc)
    if (installed) {
        // A calm wave behind the menu, as the system menu draws it.
        for (k in 0 until 3) {
            stroke.color = alpha(TEAL, 0.25f + 0.15f * k)
            stroke.strokeWidth = u * 0.6f
            var px = sc.left
            var py = sc.centerY()
            val steps = 24
            for (i in 1..steps) {
                val x = sc.left + sc.width() * i / steps
                val yy = sc.centerY() + sc.height() * 0.18f * sin(i * 0.35f + t * (0.8f + 0.3f * k) + k)
                c.drawLine(px, py, x, yy, stroke)
                px = x; py = yy
            }
        }
    }
    PspKit.pseudoText(c, sc.left + sc.width() * 0.1f, sc.top + sc.height() * 0.16f, sc.width() * 0.8f,
        sc.height() * 0.11f, 2, cjk = false, color = alpha(INK, if (installed) 0.95f else 0.55f), seed = if (installed) 4 else 2)
    c.restore()
    // What the firmware brings: its version, PS1 games and system sounds.
    val y = h * 0.82f
    val xs = floatArrayOf(w * 0.22f, w * 0.5f, w * 0.78f)
    Ck.tag(c, if (installed) "6.61" else "—", xs[0], y, u * 7f, if (installed) Ck.TEAL else Ck.MUTED)
    Ck.tag(c, "PS1", xs[1], y, u * 7f, if (installed) Ck.TEAL else Ck.MUTED)
    AudioAppKit.dp = d
    AudioAppKit.speaker(c, xs[2] - u * 3f, y, u * 10f, if (installed) TEAL else MUTED)
    if (installed) {
        AudioAppKit.soundArcs(c, xs[2] + u * 2f, y, u * 10f, TEAL, 2, t * 2f)
        for (x in xs.drop(1)) Ck.check(c, x + u * 9f, y - u * 6f, u * 4.5f)
    } else {
        for (x in xs.drop(1)) Ck.ban(c, x + u * 9f, y - u * 6f, u * 4.5f)
    }
}

/**
 * PS1 games: with a 3.95–5.55 firmware only disc images (.cue, .chd) run and a PS1 Classics EBOOT is refused;
 * with 6.00–6.61 both start.
 */
internal val pspFirmwarePs1Drawer = PreviewDrawer { c, w, h, t, full, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    val rows = arrayOf(".cue", ".chd", "EBOOT.PBP")
    val l = w * 0.12f
    val r = w * 0.88f
    for (i in rows.indices) {
        val y = h * (0.25f + i * 0.25f)
        val ok = full || i < 2
        Ck.card(c, l, y - u * 9f, r, y + u * 9f, u * 3f)
        if (i < 2) MiscKit.disc(c, l + u * 11f, y, u * 6f, t * 0.6f + i, Ck.BLUE)
        else MiscKit.folder(c, l + u * 11f, y, u * 10f, Ck.AMBER)
        Ck.label(c, rows[i], l + u * 22f, y, u * 5.5f, if (ok) Ck.INK else Ck.MUTED, android.graphics.Paint.Align.LEFT)
        val start = ok && frac(t / 3f + i * 0.2f) < 0.6f
        if (ok) {
            Ck.check(c, r - u * 9f, y, u * 4.5f)
            if (start) Ck.glow(c, r - u * 9f, y, u * 4.5f, Ck.GREEN, 0.6f)
        } else {
            Ck.ban(c, r - u * 9f, y, u * 4.5f)
        }
    }
}

/**
 * Hide DLC: the library on a phone. Off, the add-on packages (DLC tag) sit between the games; on, they are
 * gone and only the games remain.
 */
private val DLC = booleanArrayOf(false, true, false, false, true, true, false, false, true, false, false, false, true, false, false, false)

internal val pspHideDlcDrawer = PreviewDrawer { c, w, h, t, hide, _, d ->
    AudioAppKit.backdrop(c, w, h, d)
    AudioAppKit.dp = d
    val long = h * 1.5f
    AudioAppKit.phone(c, w / 2f, h * 0.07f + long / 2f, long, false)
    AudioAppKit.beginScreen(c)
    val s = AudioAppKit.screen
    AudioAppKit.statusBar(c, s)
    val cols = 3
    val gap = s.width() * 0.04f
    val cw = (s.width() - gap * (cols + 1)) / cols
    val ch = cw * 1.38f
    val top = s.top + s.width() * 0.16f
    var slot = 0
    for (i in DLC.indices) {
        if (hide && DLC[i]) continue
        val col = slot % cols
        val row = slot / cols
        val l = s.left + gap + col * (cw + gap)
        val tp = top + row * (ch + gap)
        if (tp > s.bottom) break
        AudioAppKit.cover(c, l, tp, l + cw, tp + ch, if (DLC[i]) i - 1 else i, cw * 0.1f, if (DLC[i]) 0.15f else 0f)
        if (DLC[i]) {
            val pulse = 0.75f + 0.25f * sin(t * 3f + i)
            AudioAppKit.chip(c, "DLC", l + cw / 2f, tp + ch * 0.86f, cw * 0.17f, 0xFF1A1205.toInt(), alpha(AMBER, pulse))
        }
        slot++
    }
    AudioAppKit.endScreen(c, false)
}
