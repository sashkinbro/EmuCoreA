// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.common.helppreview

import android.graphics.Canvas
import kotlin.math.sin

// Input and network options of the PSP core, drawn as small diagrams on the dark panel.

/** A small PSP with the game running on its screen; [s] is half its height. */
private fun player(c: Canvas, x: Float, y: Float, s: Float, t: Float, u: Float, a: Float = 1f) {
    PspKit.psp(c, x, y, s, a = a, u = u)
    MiscKit.box2.set(PspKit.screen)
    MiscKit.game(c, MiscKit.box2, t, a)
}

/** Wi-Fi arcs above a player. */
private fun waves(c: Canvas, x: Float, y: Float, s: Float, t: Float, on: Boolean) {
    MiscKit.wifi(c, x, y, s, if (on) Ck.TEAL else Ck.MUTED, if (on) 0.6f + 0.4f * sin(t * 4f) else 0.5f)
}

// ---------------------------------------------------------------------------------------------------
// Input
// ---------------------------------------------------------------------------------------------------

/**
 * Confirmation button: an in-game Yes / No dialog. The button that confirms (Cross or Circle) is shown next to
 * Yes; the thumb presses it and the choice is accepted.
 */
internal val pspConfirmButtonDrawer = PreviewDrawer { c, w, h, t, circle, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    val loop = 2.6f
    val lt = t % loop
    val press = Ck.window(lt, 1.0f, 1.6f, 0.12f)
    // Dialog.
    val l = w * 0.08f
    val r = w * 0.56f
    val top = h * 0.22f
    val b = h * 0.78f
    Ck.card(c, l, top, r, b, u * 3f)
    val rowH = (b - top) / 3.2f
    val confirm = if (circle) Ck.CIR else Ck.CROSS
    val cancel = if (circle) Ck.CROSS else Ck.CIR
    for (i in 0 until 2) {
        val y = top + rowH * (0.9f + i * 1.3f)
        val chosen = i == 0 && press > 0f
        if (chosen) MiscKit.rr(c, l + u * 3f, y - rowH * 0.48f, r - u * 3f, y + rowH * 0.48f, u * 2f, Ck.alpha(Ck.TEAL, 0.25f * press))
        Ck.faceButton(c, l + u * 9f, y, rowH * 0.28f, if (i == 0) confirm else cancel, 1f, if (i == 0) press else 0f)
        MiscKit.rr(c, l + u * 15f, y - u * 1.4f, l + u * 15f + (r - l) * (if (i == 0) 0.42f else 0.3f), y + u * 1.4f, u * 1.4f,
            Ck.alpha(Ck.WHITE, 0.55f))
    }
    if (lt > 1.15f) Ck.check(c, r - u * 2f, top + u * 2f, u * 5f * Ck.ease((lt - 1.15f) / 0.2f))
    // The face buttons with the thumb on the confirming one.
    val fx = w * 0.79f
    val fy = h * 0.5f
    val g = h * 0.17f
    for (k in 0 until 4) {
        Ck.faceButton(c, Ck.faceX(k, fx, g), Ck.faceY(k, fy, g), h * 0.075f, k, 1f, if (k == confirm) press else 0f)
    }
    val tx = Ck.faceX(confirm, fx, g)
    val ty = Ck.faceY(confirm, fy, g)
    Ck.finger(c, tx + u * 2f, ty + u * 3f - (1f - press) * u * 4f, h * 0.1f, press)
}

/**
 * Circle vs square gate: a gamepad stick swept around its rim traces a circle, but PSP games expect a square
 * range and only reach full speed in the corners. Off, the traced circle stays inside the corners; with
 * compensation the path stretches out to them.
 */
internal val pspCircularGateDrawer = PreviewDrawer { c, w, h, t, after, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    Ck.gamepad(c, w * 0.17f, h * 0.5f, h * 0.2f, 0.9f)
    // The PSP's square range.
    val cx = w * 0.62f
    val cy = h * 0.5f
    val r = h * 0.34f
    MiscKit.rr(c, cx - r, cy - r, cx + r, cy + r, u * 2f, 0xFF101A27.toInt())
    MiscKit.rrStroke(c, cx - r, cy - r, cx + r, cy + r, u * 2f, Ck.alpha(Ck.WHITE, 0.3f), u * 0.6f)
    MiscKit.line(c, cx - r, cy, cx + r, cy, Ck.alpha(Ck.WHITE, 0.1f), u * 0.4f)
    MiscKit.line(c, cx, cy - r, cx, cy + r, Ck.alpha(Ck.WHITE, 0.1f), u * 0.4f)
    // The traced path.
    val n = 72
    var px = 0f
    var py = 0f
    val col = if (after) Ck.GREEN else Ck.AMBER
    for (i in 0..n) {
        val a = i * 2f * PIF / n
        val (x, y) = gate(a, after)
        val sx = cx + x * r
        val sy = cy + y * r
        if (i > 0) MiscKit.line(c, px, py, sx, sy, Ck.alpha(col, 0.75f), u * 0.8f)
        px = sx; py = sy
    }
    // The stick position travelling round the rim.
    val a = t * 1.4f
    val (x, y) = gate(a, after)
    Ck.glow(c, cx + x * r, cy + y * r, u * 2.4f, col, 1f)
    MiscKit.dot(c, cx + x * r, cy + y * r, u * 2.2f, col)
    // Corner markers: reached or not.
    for (k in 0 until 4) {
        val qx = cx + (if (k % 2 == 0) -r else r)
        val qy = cy + (if (k < 2) -r else r)
        MiscKit.dot(c, qx, qy, u * 1.6f, if (after) Ck.GREEN else Ck.alpha(Ck.WHITE, 0.25f))
    }
}

private const val PIF = 3.1415927f

/** A point on the stick's path at angle [a]: the round gate, or the round gate stretched to the square. */
private fun gate(a: Float, square: Boolean): Pair<Float, Float> {
    val x = kotlin.math.cos(a)
    val y = sin(a)
    if (!square) return x to y
    val m = maxOf(kotlin.math.abs(x), kotlin.math.abs(y))
    return x / m to y / m
}

// ---------------------------------------------------------------------------------------------------
// Network
// ---------------------------------------------------------------------------------------------------

/** Networking/WLAN: two PSPs. Off, their Wi-Fi is dead and they cannot see each other; on, they play together. */
internal val pspWlanDrawer = PreviewDrawer { c, w, h, t, on, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    val s = h * 0.13f
    val ax = w * 0.22f
    val bx = w * 0.78f
    val y = h * 0.58f
    player(c, ax, y, s, t, u)
    player(c, bx, y, s, t + 1.3f, u)
    waves(c, ax, y - s * 1.9f, s * 0.7f, t, on)
    waves(c, bx, y - s * 1.9f, s * 0.7f, t + 0.5f, on)
    val x0 = ax + s * 2.6f
    val x1 = bx - s * 2.6f
    MiscKit.link(c, x0, y, x1, y, on)
    if (on) {
        MiscKit.stream(c, x0, y - u * 2.5f, x1, y - u * 2.5f, t, u * 2.2f, Ck.TEAL)
        MiscKit.stream(c, x1, y + u * 2.5f, x0, y + u * 2.5f, t + 0.3f, u * 2.2f, Ck.AMBER)
    } else {
        Ck.ban(c, w * 0.5f, y, u * 7f)
    }
}

/** The MAC address of the emulated PSP, with one digit highlighted, on a small plate. */
private fun macPlate(c: Canvas, cx: Float, cy: Float, u: Float, custom: Boolean, t: Float) {
    val text = if (custom) "a0:00:00:00:00:00" else "00:00:00:00:00:00"
    val size = u * 6.8f
    Ck.text.textSize = size
    val tw = Ck.text.measureText(text)
    MiscKit.rr(c, cx - tw / 2f - u * 3f, cy - u * 6f, cx + tw / 2f + u * 3f, cy + u * 6f, u * 2f, 0xFF101A27.toInt())
    MiscKit.rrStroke(c, cx - tw / 2f - u * 3f, cy - u * 6f, cx + tw / 2f + u * 3f, cy + u * 6f, u * 2f,
        Ck.alpha(Ck.WHITE, 0.25f), u * 0.5f)
    // The edited (first) digit's cursor.
    val cw = Ck.text.measureText("0")
    val blink = Ck.frac(t * 1.5f) < 0.65f
    if (blink) MiscKit.rr(c, cx - tw / 2f - u * 0.4f, cy - u * 4.6f, cx - tw / 2f + cw + u * 0.4f, cy + u * 4.6f, u,
        Ck.alpha(if (custom) Ck.TEAL else Ck.AMBER, 0.35f))
    Ck.label(c, text, cx, cy, size, Ck.INK)
}

/**
 * MAC address digit: the server checks the PSP's address. The all-zero default is turned away; with a digit
 * changed the address is accepted and the PSP joins.
 */
internal val pspMacDrawer = PreviewDrawer { c, w, h, t, custom, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    val s = h * 0.13f
    val px = w * 0.2f
    val py = h * 0.62f
    player(c, px, py, s, t, u)
    val sx = w * 0.8f
    MiscKit.server(c, sx, py, h * 0.3f, if (custom) Ck.TEAL else Ck.MUTED, custom, t)
    macPlate(c, w * 0.5f, h * 0.2f, u, custom, t)
    val x0 = px + s * 2.5f
    val x1 = sx - h * 0.2f
    val loop = 2.4f
    val k = Ck.frac(t / loop)
    MiscKit.link(c, x0, py, x1, py, custom)
    if (custom) {
        MiscKit.stream(c, x0, py, x1, py, t, u * 2.2f, Ck.TEAL)
        Ck.check(c, sx, py - h * 0.24f, u * 5f)
    } else {
        // The request goes out and bounces back refused.
        val out = k < 0.5f
        val p = if (out) k * 2f else 1f - (k - 0.5f) * 2f
        MiscKit.packet(c, x0, py, x1, py, p, u * 2.2f, if (out) Ck.AMBER else Ck.RED)
        Ck.ban(c, sx, py - h * 0.24f, u * 5f)
    }
}

/**
 * WLAN channel: on Auto each PSP sits on the channel of its own network and they miss each other; set to
 * the same channel (6) on both, they find each other.
 */
internal val pspWlanChannelDrawer = PreviewDrawer { c, w, h, t, fixed, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    val s = h * 0.12f
    val ax = w * 0.2f
    val bx = w * 0.8f
    val y = h * 0.72f
    player(c, ax, y, s, t, u)
    player(c, bx, y, s, t + 0.8f, u)
    // The channel band 1..11 with each player's channel marked.
    val l = w * 0.12f
    val r = w * 0.88f
    val by = h * 0.3f
    MiscKit.line(c, l, by, r, by, Ck.alpha(Ck.WHITE, 0.25f), u * 0.6f)
    for (ch in 1..11) {
        val x = l + (r - l) * (ch - 1) / 10f
        MiscKit.line(c, x, by - u * 1.5f, x, by + u * 1.5f, Ck.alpha(Ck.WHITE, 0.3f), u * 0.5f)
        if (ch == 1 || ch == 6 || ch == 11) Ck.label(c, ch.toString(), x, by + u * 6f, u * 5.5f, Ck.MUTED)
    }
    val chA = if (fixed) 6 else 1
    val chB = if (fixed) 6 else 11
    fun hump(ch: Int, color: Int, phase: Float) {
        val x = l + (r - l) * (ch - 1) / 10f
        val hh = u * (9f + 1.5f * sin(t * 3f + phase))
        MiscKit.box.set(x - (r - l) * 0.11f, by - hh, x + (r - l) * 0.11f, by + hh)
        Ck.stroke.color = color
        Ck.stroke.strokeWidth = u * 0.9f
        c.drawArc(MiscKit.box, 180f, 180f, false, Ck.stroke)
    }
    hump(chA, Ck.TEAL, 0f)
    hump(chB, if (fixed) Ck.TEAL else Ck.AMBER, 1.3f)
    MiscKit.line(c, ax, y - s * 1.3f, l + (r - l) * (chA - 1) / 10f, by + u * 2f, Ck.alpha(Ck.TEAL, 0.5f), u * 0.5f)
    MiscKit.line(c, bx, y - s * 1.3f, l + (r - l) * (chB - 1) / 10f, by + u * 2f,
        Ck.alpha(if (fixed) Ck.TEAL else Ck.AMBER, 0.5f), u * 0.5f)
    val mx = w * 0.5f
    if (fixed) {
        MiscKit.stream(c, ax + s * 2.4f, y, bx - s * 2.4f, y, t, u * 2f, Ck.TEAL)
        Ck.check(c, mx, y - u * 9f, u * 4.5f)
    } else {
        Ck.ban(c, mx, y, u * 5.5f)
    }
}

/**
 * Built-in PRO ad hoc server: off, both players reach a community server out on the internet; on, the server
 * runs inside this app and the other player connects to it directly over the local network.
 */
internal val pspBuiltinServerDrawer = PreviewDrawer { c, w, h, t, builtin, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    val s = h * 0.12f
    val ax = w * 0.2f
    val bx = w * 0.8f
    val y = h * 0.7f
    player(c, ax, y, s, t, u)
    player(c, bx, y, s, t + 0.9f, u)
    if (builtin) {
        // The server sits on top of this player's device.
        MiscKit.server(c, ax, y - s * 3.4f, h * 0.24f, Ck.TEAL, true, t)
        MiscKit.link(c, ax + s * 2.4f, y, bx - s * 2.4f, y, true)
        MiscKit.stream(c, bx - s * 2.4f, y, ax + s * 2.4f, y, t, u * 2f, Ck.TEAL)
        MiscKit.link(c, ax, y - s * 1.1f, ax, y - s * 2.3f, true)
    } else {
        val cx = w * 0.5f
        val cy = h * 0.24f
        PspKit.cloud(c, cx, cy, h * 0.13f, 0xFF27384D.toInt())
        MiscKit.server(c, cx, cy, h * 0.16f, Ck.TEAL, true, t)
        MiscKit.link(c, ax + s, y - s * 1.2f, cx - h * 0.14f, cy + h * 0.06f, true, Ck.BLUE)
        MiscKit.link(c, bx - s, y - s * 1.2f, cx + h * 0.14f, cy + h * 0.06f, true, Ck.BLUE)
        val k = Ck.frac(t * 0.5f)
        MiscKit.packet(c, ax + s, y - s * 1.2f, cx - h * 0.14f, cy + h * 0.06f, k, u * 1.8f, Ck.BLUE)
        MiscKit.packet(c, cx + h * 0.14f, cy + h * 0.06f, bx - s, y - s * 1.2f, k, u * 1.8f, Ck.BLUE)
    }
}

/**
 * PRO ad hoc server address: socom.cc is a community server on the internet; localhost points the game at
 * this device, for several instances running side by side on it.
 */
internal val pspServerAddressDrawer = PreviewDrawer { c, w, h, t, local, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    if (!local) {
        val s = h * 0.13f
        val px = w * 0.2f
        val py = h * 0.62f
        player(c, px, py, s, t, u)
        val cx = w * 0.74f
        val cy = h * 0.42f
        PspKit.cloud(c, cx, cy, h * 0.2f, 0xFF27384D.toInt())
        MiscKit.server(c, cx, cy, h * 0.24f, Ck.TEAL, true, t)
        MiscKit.link(c, px + s * 2.4f, py, cx - h * 0.2f, cy + h * 0.05f, true, Ck.BLUE)
        MiscKit.stream(c, px + s * 2.4f, py, cx - h * 0.2f, cy + h * 0.05f, t, u * 2f, Ck.BLUE)
        Ck.tag(c, "socom.cc", cx, cy + h * 0.3f, u * 6f, Ck.TEAL)
    } else {
        // One phone running two instances; the server is the phone itself.
        val cx = w * 0.5f
        val cy = h * 0.5f
        MiscKit.phone(c, cx, cy, h * 0.86f)
        val sc = Ck.screen
        val half = (sc.height() - u * 6f) / 2f
        MiscKit.box2.set(sc.left + u * 2f, sc.top + u * 2f, sc.right - u * 2f, sc.top + u * 2f + half)
        MiscKit.game(c, MiscKit.box2, t, 1f, u)
        MiscKit.box2.set(sc.left + u * 2f, sc.bottom - u * 2f - half, sc.right - u * 2f, sc.bottom - u * 2f)
        MiscKit.game(c, MiscKit.box2, t + 1.1f, 1f, u)
        val sx = w * 0.8f
        MiscKit.server(c, sx, cy, h * 0.22f, Ck.TEAL, true, t)
        val ex = cx + h * 0.24f
        MiscKit.link(c, ex, cy - half * 0.5f, sx - h * 0.14f, cy, true)
        MiscKit.link(c, ex, cy + half * 0.5f, sx - h * 0.14f, cy, true)
        MiscKit.stream(c, ex, cy - half * 0.5f, sx - h * 0.14f, cy, t, u * 1.8f, Ck.TEAL, n = 2)
        MiscKit.stream(c, ex, cy + half * 0.5f, sx - h * 0.14f, cy, t + 0.5f, u * 1.8f, Ck.TEAL, n = 2)
        Ck.tag(c, "localhost", sx, cy + h * 0.26f, u * 6f, Ck.TEAL)
    }
}

/**
 * Server IP digit: the custom address is built a digit at a time. All zeros points nowhere; with the digits
 * set the PSP reaches the server at that address.
 */
internal val pspServerIpDrawer = PreviewDrawer { c, w, h, t, set, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    val text = if (set) "192.168.001.010" else "000.000.000.000"
    val size = u * 6.8f
    Ck.text.textSize = size
    val tw = Ck.text.measureText(text)
    val cx = w * 0.5f
    val cy = h * 0.2f
    MiscKit.rr(c, cx - tw / 2f - u * 3f, cy - u * 6f, cx + tw / 2f + u * 3f, cy + u * 6f, u * 2f, 0xFF101A27.toInt())
    MiscKit.rrStroke(c, cx - tw / 2f - u * 3f, cy - u * 6f, cx + tw / 2f + u * 3f, cy + u * 6f, u * 2f,
        Ck.alpha(Ck.WHITE, 0.25f), u * 0.5f)
    val cw = Ck.text.measureText("0")
    if (Ck.frac(t * 1.5f) < 0.65f) {
        MiscKit.rr(c, cx - tw / 2f - u * 0.4f, cy - u * 4.6f, cx - tw / 2f + cw + u * 0.4f, cy + u * 4.6f, u,
            Ck.alpha(if (set) Ck.TEAL else Ck.AMBER, 0.35f))
    }
    Ck.label(c, text, cx, cy, size, Ck.INK)
    val s = h * 0.13f
    val px = w * 0.2f
    val py = h * 0.64f
    player(c, px, py, s, t, u)
    val sx = w * 0.8f
    MiscKit.server(c, sx, py, h * 0.3f, if (set) Ck.TEAL else Ck.MUTED, set, t)
    val x0 = px + s * 2.5f
    val x1 = sx - h * 0.2f
    MiscKit.link(c, x0, py, x1, py, set)
    if (set) {
        MiscKit.stream(c, x0, py, x1, py, t, u * 2.2f, Ck.TEAL)
    } else {
        val k = Ck.frac(t * 0.6f)
        MiscKit.packet(c, x0, py, x0 + (x1 - x0) * 0.55f, py, k, u * 2.2f, Ck.AMBER, 1f - k)
        Ck.ban(c, (x0 + x1) / 2f, py, u * 5f)
    }
}

/** A home router between the PSP and the internet; [open] shows a forwarded (open) port on it. */
private fun routerScene(c: Canvas, w: Float, h: Float, t: Float, u: Float, open: Boolean, portText: String?) {
    val s = h * 0.12f
    val px = w * 0.19f
    val py = h * 0.66f
    player(c, px, py, s, t, u)
    val rx = w * 0.5f
    val ry = h * 0.66f
    PspKit.router(c, rx, ry, h * 0.12f, u, if (open) 1f else 0.25f)
    val gx = w * 0.84f
    val gy = h * 0.42f
    PspKit.cloud(c, gx, gy, h * 0.13f, 0xFF27384D.toInt())
    MiscKit.globe(c, gx, gy, h * 0.08f, Ck.BLUE)
    MiscKit.link(c, px + s * 2.4f, py, rx - h * 0.13f, ry, true)
    MiscKit.link(c, rx + h * 0.13f, ry, gx - h * 0.1f, gy + h * 0.06f, open, Ck.BLUE)
    // A remote player's packet coming in: through an open port, or stopped at the router.
    val k = Ck.frac(t * 0.45f)
    if (open) {
        if (k < 0.5f) MiscKit.packet(c, gx - h * 0.1f, gy + h * 0.06f, rx + h * 0.13f, ry, k * 2f, u * 2f, Ck.AMBER)
        else MiscKit.packet(c, rx - h * 0.13f, ry, px + s * 2.4f, py, (k - 0.5f) * 2f, u * 2f, Ck.AMBER)
    } else {
        MiscKit.packet(c, gx - h * 0.1f, gy + h * 0.06f, rx + h * 0.15f, ry, Ck.ease(k * 1.4f), u * 2f, Ck.AMBER,
            if (k > 0.75f) (1f - k) * 4f else 1f)
        if (k > 0.65f) Ck.ban(c, rx + h * 0.15f, ry - h * 0.14f, u * 4.5f)
    }
    if (portText != null) {
        Ck.tag(c, portText, rx, ry + h * 0.17f, u * 6f, if (open) Ck.TEAL else Ck.MUTED)
    }
}

/** UPnP: off, the router's ports stay closed and remote players are stopped; on, the app opens them itself. */
internal val pspUpnpDrawer = PreviewDrawer { c, w, h, t, on, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    routerScene(c, w, h, t, u, on, null)
    if (on) {
        // The "open port" request going to the router when the game starts.
        val k = Ck.frac(t * 0.45f)
        if (k < 0.3f) MiscKit.note(c, w * 0.22f, h * 0.38f, w * 0.48f, h * 0.38f, k / 0.3f, "UPnP", u * 5.5f, Ck.TEAL, 1f)
    }
}

/** UPnP original port: the router opens the PSP's own port number (on) or one moved up by the port offset. */
internal val pspUpnpOriginalPortDrawer = PreviewDrawer { c, w, h, t, original, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    routerScene(c, w, h, t, u, true, if (original) ":3658" else ":13658")
    Ck.tag(c, if (original) "PSP" else "+10000", w * 0.5f, h * 0.24f, u * 5f, if (original) Ck.GREEN else Ck.AMBER)
}

/**
 * Port offset: a ruler of port numbers with the range Android keeps for itself (below 1024) in red. Offset 0
 * puts the game's port there and it is blocked; 10000 moves it up into the free range.
 */
internal val pspPortOffsetDrawer = PreviewDrawer { c, w, h, t, shifted, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    val l = w * 0.08f
    val r = w * 0.92f
    val y = h * 0.5f
    // Logarithmic ruler 100 .. 65535 so the low range is visible.
    fun xOf(port: Float) = l + (r - l) * ((kotlin.math.ln(port) - kotlin.math.ln(100f)) / (kotlin.math.ln(65535f) - kotlin.math.ln(100f)))
    MiscKit.rr(c, l, y - u * 3f, xOf(1024f), y + u * 3f, u * 1.5f, Ck.alpha(Ck.RED, 0.35f))
    MiscKit.rr(c, xOf(1024f), y - u * 3f, r, y + u * 3f, u * 1.5f, Ck.alpha(Ck.GREEN, 0.2f))
    for (p in intArrayOf(1024, 10000, 65535)) {
        val x = xOf(p.toFloat())
        MiscKit.line(c, x, y + u * 3f, x, y + u * 6f, Ck.alpha(Ck.WHITE, 0.4f), u * 0.5f)
        Ck.label(c, p.toString(), x, y + u * 10f, u * 5.5f, Ck.MUTED)
    }
    val port = if (shifted) 10312f else 312f
    val x = xOf(port) + sin(t * 2f) * u * 0.3f
    val drop = Ck.ease(Ck.frac(t * 0.4f) * 3f)
    val col = if (shifted) Ck.GREEN else Ck.RED
    Ck.glow(c, x, y, u * 3f, col, 1f)
    MiscKit.dot(c, x, y - (1f - drop) * u * 12f, u * 2.6f, col)
    Ck.tag(c, ":" + port.toInt().toString(), x, y - u * 14f, u * 6.5f, col)
    if (drop >= 1f) {
        if (shifted) Ck.check(c, x, h * 0.85f, u * 5f) else Ck.ban(c, x + u * 2f, h * 0.85f, u * 5f)
    }
}

/**
 * Minimum timeout: a reply on a slow connection. With the default timeout (0) the wait runs out before the
 * reply arrives and the player is dropped; with 1000 ms the reply makes it in time.
 */
internal val pspTimeoutDrawer = PreviewDrawer { c, w, h, t, longer, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    val s = h * 0.12f
    val ax = w * 0.19f
    val bx = w * 0.81f
    val y = h * 0.42f
    player(c, ax, y, s, t, u)
    player(c, bx, y, s, t + 0.7f, u)
    val x0 = ax + s * 2.4f
    val x1 = bx - s * 2.4f
    val loop = 3.2f
    val lt = t % loop
    MiscKit.link(c, x0, y, x1, y, true, Ck.BLUE)
    // Request out, slow reply back.
    if (lt < 0.8f) MiscKit.packet(c, x0, y, x1, y, lt / 0.8f, u * 2f, Ck.TEAL)
    val replyAt = 0.8f
    val replyLen = 1.6f
    val limit = if (longer) 2.8f else 1.7f
    val replyP = (lt - replyAt) / replyLen
    if (lt > replyAt && lt < limit) MiscKit.packet(c, x1, y, x0, y, replyP.coerceIn(0f, 1f), u * 2f, Ck.AMBER)
    // The timeout bar under the link.
    val bl = w * 0.2f
    val br = w * 0.8f
    val by = h * 0.76f
    MiscKit.rr(c, bl, by - u * 1.6f, br, by + u * 1.6f, u * 1.6f, Ck.alpha(Ck.WHITE, 0.12f))
    val k = (lt / limit).coerceIn(0f, 1f)
    val failed = !longer && lt > limit
    MiscKit.rr(c, bl, by - u * 1.6f, bl + (br - bl) * k, by + u * 1.6f, u * 1.6f, if (failed) Ck.RED else Ck.TEAL)
    MiscKit.clock(c, bl - u * 5f, by, u * 3f, Ck.MUTED, t)
    if (lt > replyAt + replyLen && longer) Ck.check(c, ax, y - s * 2f, u * 4.5f)
    if (failed) Ck.ban(c, bx, y - s * 2f, u * 4.5f)
}

/**
 * Forced first connect: off, the PSP only connects when the game asks, so the lobby waits; on, it connected
 * at start-up and the lobby is ready at once. A stopwatch counts the wait.
 */
internal val pspFirstConnectDrawer = PreviewDrawer { c, w, h, t, forced, _, d ->
    Ck.begin(c, w, h, d, panel = true)
    val u = h / 100f
    val loop = 5f
    val lt = t % loop
    val s = h * 0.15f
    val px = w * 0.34f
    val py = h * 0.5f
    PspKit.psp(c, px, py, s, u = u)
    val sc = PspKit.screen
    val ready = if (forced) 0.5f else 3f
    MiscKit.box2.set(sc)
    if (lt >= ready) {
        MiscKit.game(c, MiscKit.box2, t, Ck.ease((lt - ready) / 0.3f))
    } else {
        MiscKit.hourglass(c, sc.centerX(), sc.centerY(), sc.height() * 0.32f, Ck.AMBER, t)
    }
    val sx = w * 0.84f
    MiscKit.server(c, sx, py, h * 0.26f, Ck.TEAL, true, t)
    val x0 = px + s * 2.4f
    val x1 = sx - h * 0.17f
    val connected = if (forced) true else lt > 2.4f
    MiscKit.link(c, x0, py, x1, py, connected)
    if (connected) MiscKit.stream(c, x0, py, x1, py, t, u * 2f, Ck.TEAL)
    val secs = (minOf(lt, ready) * 10f).toInt()
    Ck.label(c, "${secs / 10}.${secs % 10} s", px, h * 0.13f, u * 6f, if (lt >= ready) (if (forced) Ck.GREEN else Ck.AMBER) else Ck.INK)
}
