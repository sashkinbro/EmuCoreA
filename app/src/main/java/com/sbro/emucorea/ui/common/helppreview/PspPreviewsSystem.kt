// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.common.helppreview

import android.graphics.Canvas
import android.graphics.Paint
import com.sbro.emucorea.ui.common.helppreview.EmuKit.AMBER
import com.sbro.emucorea.ui.common.helppreview.EmuKit.CORAL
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
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

// System options of the PSP core: memory access, clocks, the Memory Stick, ISO caching, game language and model.

private val PLAIN = SceneOptions()

/** Black over the picture, for fades and freezes. */
private fun shade(c: Canvas, w: Float, h: Float, a: Float) {
    if (a <= 0.01f) return
    fill.style = Paint.Style.FILL
    fill.color = alpha(0xFF000000.toInt(), a.coerceIn(0f, 1f))
    c.drawRect(0f, 0f, w, h, fill)
}

/**
 * Ignore bad memory accesses: every few seconds the game reads an address outside the PSP's RAM (the coral end
 * of the memory map). Off, the emulator stops there and the picture freezes with an error; on, the read is
 * ignored with a small flash and the game keeps running.
 */
internal val pspBadMemoryDrawer = PreviewDrawer { c, w, h, t, after, scene, d ->
    val u = h / 100f
    val loop = 5f
    val lt = t % loop
    val hitAt = 1.8f
    val frozen = !after && lt > hitAt
    scene.draw(c, w, h, if (frozen) floor(t / loop) * loop + hitAt else t, PLAIN)
    if (frozen) shade(c, w, h, 0.45f * ease((lt - hitAt) / 0.3f))
    // The memory map: RAM (teal) and the invalid range past its end (coral, hatched).
    val cx = sideX(w, after)
    val cy = overlayY(d, u, 9f)
    val l = cx - u * 26f
    val r = cx + u * 26f
    EmuKit.card(c, l - u * 3f, cy - u * 9f, r + u * 3f, cy + u * 9f, u)
    val split = l + (r - l) * 0.72f
    rect.set(l, cy - u * 3f, split, cy + u * 3f)
    fill.color = alpha(TEAL, 0.45f)
    c.drawRoundRect(rect, u, u, fill)
    rect.set(split + u, cy - u * 3f, r, cy + u * 3f)
    fill.color = alpha(CORAL, 0.3f)
    c.drawRoundRect(rect, u, u, fill)
    stroke.color = alpha(CORAL, 0.6f)
    stroke.strokeWidth = u * 0.5f
    var x = split + u * 2.5f
    while (x < r) { c.drawLine(x, cy + u * 2.6f, x + u * 2.4f, cy - u * 2.6f, stroke); x += u * 2.4f }
    // Reads: a dot dropping into the map every 0.6 s; the one at [hitAt] lands past the end.
    for (i in 0 until 8) {
        val at = i * 0.6f
        val p = (lt - at) / 0.45f
        if (p !in 0f..1f) continue
        val bad = kotlin.math.abs(at - hitAt) < 0.05f
        val tx = if (bad) (split + r) / 2f else l + (split - l) * (0.15f + 0.7f * EmuKit.hash(i))
        EmuKit.glow(c, tx, cy - u * 9f + u * 9f * ease(p), u * 1.1f, if (bad) CORAL else INK, 0.8f)
    }
    if (lt > hitAt) {
        val k = ease((lt - hitAt) / 0.25f)
        if (after) {
            // Ignored: a ring flashes where it landed and fades.
            val f = ((lt - hitAt) / 0.6f).coerceIn(0f, 1f)
            stroke.color = alpha(AMBER, 1f - f)
            stroke.strokeWidth = u * 0.7f
            c.drawCircle((split + r) / 2f, cy, u * 3f + f * u * 6f, stroke)
            EmuKit.badge(c, cx, h * 0.62f, u * 6f * k, ok = true, u = u)
        } else {
            EmuKit.badge(c, cx, h * 0.62f, u * 8f * k, ok = false, u = u)
        }
    }
}

/**
 * Real clock sync: the game's clock (teal hand) against the real clock (white hand). Unsynced, the emulated
 * clock runs ahead and waits in jerks, and frames pile up as input lag; forced in sync the hands move together.
 */
internal val pspLagSyncDrawer = PreviewDrawer { c, w, h, t, after, _, _ ->
    val u = h / 100f
    EmuKit.backdrop(c, w, h)
    val cx = w * 0.5f
    val cy = h * 0.42f
    val r = h * 0.27f
    fill.style = Paint.Style.FILL
    fill.color = 0xFF101A27.toInt()
    c.drawCircle(cx, cy, r, fill)
    stroke.color = 0x44FFFFFF
    stroke.strokeWidth = u * 0.6f
    c.drawCircle(cx, cy, r, stroke)
    for (i in 0 until 12) {
        val a = i * PI.toFloat() / 6f
        c.drawLine(cx + cos(a) * r * 0.86f, cy + sin(a) * r * 0.86f, cx + cos(a) * r * 0.96f, cy + sin(a) * r * 0.96f, stroke)
    }
    val real = t * 0.35f
    // Unsynced: races ahead, then stalls while the real clock catches up.
    val lead = if (after) 0f else 0.06f + 0.05f * sin(t * 2.2f)
    val emu = real + lead
    fun hand(turns: Float, len: Float, color: Int, width: Float) {
        val a = turns * 2f * PI.toFloat() - PI.toFloat() / 2f
        stroke.color = color
        stroke.strokeWidth = width
        c.drawLine(cx, cy, cx + cos(a) * len, cy + sin(a) * len, stroke)
    }
    if (!after) {
        // The gap between the hands is the lag.
        rect.set(cx - r * 0.7f, cy - r * 0.7f, cx + r * 0.7f, cy + r * 0.7f)
        fill.color = alpha(AMBER, 0.28f)
        c.drawArc(rect, real * 360f - 90f, lead * 360f, true, fill)
    }
    hand(real, r * 0.8f, 0xCCFFFFFF.toInt(), u * 1.2f)
    hand(emu, r * 0.72f, TEAL, u * 1.6f)
    fill.color = INK
    c.drawCircle(cx, cy, u * 1.6f, fill)
    EmuKit.readout(c, cx, h * 0.86f, if (after) "17" else "50", "ms", if (after) GREEN else AMBER, u, 10f)
}

/**
 * Locked CPU speed: a demanding moment of the game. At the game's own clock the CPU card shows 222 MHz and the
 * picture hitches; locked at 333 MHz it has headroom and runs smoothly.
 */
internal val pspCpuClockDrawer = PreviewDrawer { c, w, h, t, after, scene, d ->
    val u = h / 100f
    // Before: frames come late in bursts (hitches); after: every frame on time.
    val st = if (after) t else {
        val f = floor(t * 20f) / 20f
        f - 0.06f * (frac(t * 0.9f) * frac(t * 0.9f))
    }
    scene.draw(c, w, h, st, PLAIN)
    val cx = sideX(w, after)
    val cy = overlayY(d, u, 10f)
    EmuKit.card(c, cx - u * 27f, cy - u * 10f, cx + u * 27f, cy + u * 10f, u)
    EmuKit.chip(c, cx - u * 17f, cy, u * 10f, if (after) GREEN else AMBER, "CPU", u)
    EmuKit.label(c, if (after) "333" else "222", cx + u * 3f, cy - u * 1.5f, u * 8f, if (after) GREEN else AMBER)
    EmuKit.label(c, "MHz", cx + u * 3f, cy + u * 5.5f, u * 4.5f, alpha(INK, 0.7f))
    // A load bar: full and pulsing red before, comfortable after.
    val load = if (after) 0.62f + 0.04f * sin(t * 3f) else 0.97f + 0.03f * sin(t * 9f)
    rect.set(cx + u * 12f, cy - u * 6f, cx + u * 16f, cy + u * 6f)
    fill.color = 0x33FFFFFF
    c.drawRoundRect(rect, u, u, fill)
    rect.set(cx + u * 12f, cy + u * 6f - u * 12f * load.coerceIn(0f, 1f), cx + u * 16f, cy + u * 6f)
    fill.color = if (after) GREEN else CORAL
    c.drawRoundRect(rect, u, u, fill)
}

/**
 * Memory Stick inserted: the game saves. With no stick in the slot the save screen fails; with one inserted
 * the stick slides in, the save bar fills and a check appears.
 */
internal val pspMemstickInsertedDrawer = PreviewDrawer { c, w, h, t, inserted, _, d ->
    Ck.begin(c, w, h, d, panel = false)
    val u = h / 100f
    EmuKit.backdrop(c, w, h)
    val loop = 4.5f
    val lt = t % loop
    val s = h * 0.2f
    val px = w * 0.42f
    val py = h * 0.47f
    PspKit.psp(c, px, py, s, u = u)
    val sc = PspKit.screen
    // Save dialog on the PSP's screen.
    val dw = sc.width() * 0.7f
    val dh = sc.height() * 0.5f
    val dcx = sc.centerX()
    val dcy = sc.centerY()
    rect.set(dcx - dw / 2f, dcy - dh / 2f, dcx + dw / 2f, dcy + dh / 2f)
    fill.color = 0xFF1A2738.toInt()
    c.drawRoundRect(rect, u, u, fill)
    Ck.icon(c, Ck.ICON_SAVE, dcx - dw * 0.3f, dcy, dh * 0.42f, INK)
    val bl = dcx - dw * 0.1f
    val br = dcx + dw * 0.4f
    rect.set(bl, dcy - u * 1.2f, br, dcy + u * 1.2f)
    fill.color = 0x33FFFFFF
    c.drawRoundRect(rect, u, u, fill)
    // The slot on the side of the PSP and the stick.
    val slotX = w * 0.86f
    val slotY = py + s * 0.1f
    val stickS = s * 0.5f
    if (inserted) {
        val slide = ease((lt - 0.2f) / 0.7f)
        PspKit.memoryStick(c, slotX, slotY - (1f - slide) * h * 0.25f, stickS, TEAL, u)
        val p = ((lt - 1.1f) / 1.6f).coerceIn(0f, 1f)
        rect.set(bl, dcy - u * 1.2f, bl + (br - bl) * p, dcy + u * 1.2f)
        fill.color = GREEN
        c.drawRoundRect(rect, u, u, fill)
        if (lt > 2.8f) EmuKit.badge(c, slotX, h * 0.18f, u * 6f * ease((lt - 2.8f) / 0.25f), ok = true, u = u)
    } else {
        rect.set(slotX - stickS * 0.62f, slotY - stickS, slotX + stickS * 0.62f, slotY + stickS)
        stroke.color = 0x55FFFFFF
        stroke.strokeWidth = u * 0.5f
        stroke.pathEffect = PspKit.dash(u)
        c.drawRoundRect(rect, u, u, stroke)
        stroke.pathEffect = null
        if (lt > 1.2f) EmuKit.badge(c, slotX, h * 0.18f, u * 6f * ease((lt - 1.2f) / 0.25f), ok = false, u = u)
    }
}

/**
 * Memory Stick size: a capacity bar with the saves already on the stick and a big new save arriving. On a
 * small stick it does not fit and the game refuses; on a large one it drops in with room to spare.
 */
internal val pspMemstickSizeDrawer = PreviewDrawer { c, w, h, t, large, _, _ ->
    val u = h / 100f
    EmuKit.backdrop(c, w, h)
    val loop = 4f
    val lt = t % loop
    val sx = w * 0.17f
    val sy = h * 0.46f
    val s = h * 0.26f
    PspKit.memoryStick(c, sx, sy, s, if (large) GREEN else AMBER, u)
    EmuKit.label(c, if (large) "16" else "1", sx, sy + s * 0.12f, s * 0.32f, INK)
    EmuKit.label(c, "GB", sx, sy + s * 0.42f, s * 0.18f, alpha(INK, 0.75f))
    // Capacity bar.
    val l = w * 0.34f
    val r = w * 0.92f
    val y = h * 0.46f
    val bh = h * 0.12f
    rect.set(l, y - bh / 2f, r, y + bh / 2f)
    fill.color = 0x26FFFFFF
    c.drawRoundRect(rect, u * 1.5f, u * 1.5f, fill)
    stroke.color = 0x44FFFFFF
    stroke.strokeWidth = u * 0.5f
    c.drawRoundRect(rect, u * 1.5f, u * 1.5f, stroke)
    val used = if (large) 0.12f else 0.78f
    val save = if (large) 0.03f else 0.32f
    rect.set(l, y - bh / 2f, l + (r - l) * used, y + bh / 2f)
    fill.color = 0xFF3A4C66.toInt()
    c.drawRoundRect(rect, u * 1.5f, u * 1.5f, fill)
    // The new save drops in from above.
    val drop = ease((lt - 0.4f) / 0.9f)
    val fits = used + save <= 1f
    val nx0 = l + (r - l) * used
    val nx1 = nx0 + (r - l) * save
    val ny = y - h * 0.3f * (1f - drop)
    rect.set(nx0, ny - bh / 2f, min(nx1, r + u * 6f), ny + bh / 2f)
    fill.color = alpha(if (fits) TEAL else CORAL, 0.9f)
    c.drawRoundRect(rect, u * 1.5f, u * 1.5f, fill)
    if (drop >= 1f) {
        val k = ease((lt - 1.4f) / 0.25f)
        EmuKit.badge(c, (l + r) / 2f, h * 0.78f, u * 6f * k, ok = fits, u = u)
    }
}

/**
 * Cache full ISO in RAM: off, the game keeps reading from storage while it plays and the frame-time line spikes
 * on every read; on, the whole image is copied into RAM first (a longer load) and the line stays flat.
 */
internal val pspCacheIsoDrawer = PreviewDrawer { c, w, h, t, cached, _, _ ->
    val u = h / 100f
    EmuKit.backdrop(c, w, h)
    val loop = 6f
    val lt = t % loop
    val loadEnd = if (cached) 1.8f else 0.6f
    val stX = w * 0.16f
    val ramX = w * 0.84f
    val y = h * 0.3f
    PspKit.umd(c, stX, y, h * 0.11f, lt * 0.7f, u)
    EmuKit.chip(c, ramX, y, h * 0.2f, if (cached) TEAL else MUTED, "RAM", u)
    // Fill level of the RAM copy.
    val copy = if (cached) ((lt) / loadEnd).coerceIn(0f, 1f) else 0f
    if (cached) {
        rect.set(ramX - h * 0.1f, y + h * 0.13f, ramX + h * 0.1f, y + h * 0.15f)
        fill.color = 0x33FFFFFF
        c.drawRect(rect, fill)
        rect.right = rect.left + h * 0.2f * copy
        fill.color = TEAL
        c.drawRect(rect, fill)
    }
    PspKit.link(c, stX + h * 0.13f, y, ramX - h * 0.13f, y, 0x33FFFFFF, u)
    // Data moving: during the copy (cached) a dense stream, while playing (not cached) occasional reads.
    for (i in 0 until 10) {
        val p = frac(lt * 1.4f + i / 10f)
        val on = if (cached) lt < loadEnd else lt > loadEnd && (i % 3 == 0)
        if (on) PspKit.packet(c, stX + h * 0.13f, y, ramX - h * 0.13f, y, p, u * 1f, if (cached) TEAL else AMBER)
    }
    // Frame-time line while playing.
    val gl = w * 0.08f
    val gr = w * 0.92f
    val gy = h * 0.72f
    val gh = h * 0.16f
    stroke.color = 0x22FFFFFF
    stroke.strokeWidth = u * 0.4f
    c.drawLine(gl, gy, gr, gy, stroke)
    if (lt > loadEnd) {
        val n = 40
        val shown = ((lt - loadEnd) / (loop - loadEnd) * n).toInt().coerceIn(1, n)
        stroke.color = if (cached) GREEN else AMBER
        stroke.strokeWidth = u * 0.8f
        var px = gl
        var py = gy
        for (i in 1..shown) {
            val x = gl + (gr - gl) * i / n
            val spike = !cached && i % 9 == 4
            val yy = gy - (if (spike) gh else gh * 0.12f)
            c.drawLine(px, py, x, yy, stroke)
            px = x; py = yy
        }
    } else {
        EmuKit.label(c, EmuKit.num((lt / loadEnd * 100f).toInt().coerceIn(0, 100)), w * 0.5f + u, gy - gh * 0.5f, u * 7f, INK, Paint.Align.RIGHT)
        EmuKit.label(c, "%", w * 0.5f + u * 2f, gy - gh * 0.5f, u * 4.5f, MUTED, Paint.Align.LEFT)
    }
}

/**
 * Game language: a dialog box in the game shows its text in the language picked: Latin word shapes for English,
 * square characters for Japanese. (Shapes only: the picture has no real words.)
 */
internal val pspLanguageDrawer = PreviewDrawer { c, w, h, t, japanese, scene, d ->
    Ck.begin(c, w, h, d, panel = false)
    val u = h / 100f
    scene.draw(c, w, h, t, PLAIN)
    val l = w * 0.08f
    val r = w * 0.92f
    val top = h * 0.62f
    val b = h * 0.92f
    rect.set(l, top, r, b)
    fill.color = 0xE00B121B.toInt()
    c.drawRoundRect(rect, u * 3f, u * 3f, fill)
    stroke.color = alpha(TEAL, 0.7f)
    stroke.strokeWidth = u * 0.6f
    c.drawRoundRect(rect, u * 3f, u * 3f, stroke)
    // The text types itself out.
    val shown = ((t % 4f) / 2.2f).coerceIn(0f, 1f)
    c.save()
    c.clipRect(l, top, l + (r - l) * (0.05f + 0.95f * shown), b)
    PspKit.pseudoText(c, l + u * 4f, top + u * 4.5f, r - l - u * 10f, u * 4.6f, 3, japanese, alpha(INK, 0.9f), seed = if (japanese) 7 else 3)
    c.restore()
    // Next-page arrow blinking.
    if (shown >= 1f && frac(t * 1.5f) < 0.6f) Ck.arrowHead(c, r - u * 5f, b - u * 4f, u * 2.4f, 90f, TEAL)
}

/**
 * PSP model: the original PSP-1000 with 32 MB of RAM against the slimmer PSP-2000/3000 with 64 MB. The memory
 * bar under each fills with the game's data.
 */
internal val pspModelDrawer = PreviewDrawer { c, w, h, t, slim, _, d ->
    Ck.begin(c, w, h, d, panel = false)
    val u = h / 100f
    EmuKit.backdrop(c, w, h)
    PspKit.psp(c, w * 0.5f, h * 0.38f, h * 0.2f * (if (slim) 1f else 1.04f), slim = slim, u = u)
    val sc = PspKit.screen
    fill.color = alpha(if (slim) TEAL else AMBER, 0.15f)
    c.drawRect(sc, fill)
    EmuKit.label(c, if (slim) "64" else "32", sc.centerX(), sc.centerY(), sc.height() * 0.42f, if (slim) TEAL else AMBER)
    // RAM bar.
    val l = w * 0.12f
    val r = w * 0.88f
    val y = h * 0.8f
    val bh = h * 0.08f
    val cap = if (slim) 1f else 0.5f
    rect.set(l, y - bh / 2f, l + (r - l) * cap, y + bh / 2f)
    fill.color = 0x26FFFFFF
    c.drawRoundRect(rect, u, u, fill)
    val fillTo = cap * (0.35f + 0.6f * ease(frac(t / 3f) * 1.4f))
    rect.set(l, y - bh / 2f, l + (r - l) * fillTo, y + bh / 2f)
    fill.color = if (slim) TEAL else AMBER
    c.drawRoundRect(rect, u, u, fill)
    EmuKit.label(c, "MB", l + (r - l) * cap + u * 2f, y, u * 5f, alpha(INK, 0.7f), Paint.Align.LEFT)
    if (!slim) {
        // The half the newer model adds, outlined.
        rect.set(l + (r - l) * 0.5f + u * 7f, y - bh / 2f, r, y + bh / 2f)
        stroke.color = 0x22FFFFFF
        stroke.strokeWidth = u * 0.4f
        stroke.pathEffect = PspKit.dash(u)
        c.drawRoundRect(rect, u, u, stroke)
        stroke.pathEffect = null
    }
}
