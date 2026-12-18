package com.sbro.emucorea.ui.onboarding

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The animated picture at the top of an onboarding page. */
internal enum class OnboardingScene { PspWelcome, PspPower, PspShelf, Pro }

/**
 * How wide an onboarding page's content may grow: a phone column on phones, most of the screen on tablets, so
 * the picture and texts scale with the screen instead of staying phone-sized in the middle of a tablet.
 */
@Composable
internal fun onboardingContentMaxWidth(): Dp {
    val width = LocalConfiguration.current.screenWidthDp
    return if (width >= 600) min(width * 0.8f, 720f).dp else 480.dp
}

/**
 * A small looping animation that shows what an onboarding page is about, drawn in code like the setting
 * help previews. [compact] is for pages that have cards under the picture, so it takes less height there.
 */
@Composable
internal fun OnboardingSceneCard(
    scene: OnboardingScene,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    /** A size worked out by the caller (the landscape column); skips the screen-share cap. */
    exactWidth: Dp? = null
) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(scene) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now -> time = (now - start) / 1_000_000_000f }
        }
    }
    val primary = MaterialTheme.colorScheme.primary.toArgb()
    val tertiary = MaterialTheme.colorScheme.tertiary.toArgb()
    val renderer = remember(scene) { OnboardingSceneRenderer(scene) }
    val configuration = LocalConfiguration.current
    val aspect = if (compact) 2f else 16f / 10f
    // Keep the picture inside a share of the screen height, so a short landscape window never loses the title.
    // In landscape the full-size picture has the left column to itself (the title sits on the right), while
    // a compact one shares it with the title.
    val landscape = configuration.screenWidthDp > configuration.screenHeightDp
    val share = when {
        landscape && compact -> 0.52f
        landscape -> 0.62f
        compact -> 0.2f
        else -> 0.3f
    }
    // No fixed size: the picture follows the screen, so a tablet gets a big picture, not a phone-sized one.
    val cap = if (landscape) configuration.screenWidthDp * 0.45f else configuration.screenWidthDp - 48f
    val maxWidth: Dp = min(cap, configuration.screenHeightDp * share * aspect).dp
    val shape = RoundedCornerShape(24.dp)
    // Light themes get a light stage (backdrops, routes, sparkles); devices and screens stay dark, like real ones.
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    Surface(
        // The cap goes first: a fillMaxWidth from the caller would otherwise pin the width and the cap would do nothing.
        modifier = (if (exactWidth != null) Modifier.width(exactWidth) else Modifier.widthIn(max = maxWidth)).then(modifier),
        shape = shape,
        color = if (light) MaterialTheme.colorScheme.surface else Color.Black,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (light) 0.25f else 0.35f))
    ) {
        ComposeCanvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(shape)
        ) {
            val t = time
            drawIntoCanvas { canvas ->
                renderer.draw(canvas.nativeCanvas, size.width, size.height, t, density, primary, tertiary, light)
            }
        }
    }
}

private class OnboardingSceneRenderer(private val scene: OnboardingScene) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER }
    private val path = Path()
    private val path2 = Path()
    private val rect = RectF()
    private var d = 1f

    private var light = false

    fun draw(c: Canvas, w: Float, h: Float, t: Float, density: Float, primary: Int, tertiary: Int, light: Boolean = false) {
        d = density
        this.light = light
        when (scene) {
            OnboardingScene.PspWelcome -> pspWelcome(c, w, h, t, primary, tertiary)
            OnboardingScene.PspPower -> pspPower(c, w, h, t, primary, tertiary)
            OnboardingScene.PspShelf -> pspShelf(c, w, h, t, primary)
            OnboardingScene.Pro -> pro(c, w, h, t, primary)
        }
    }

    // ---- shared bits ----

    /** Marks drawn straight on the stage: white on the dark stage, deep slate on the light one. */
    private fun ink(alpha: Float): Int = withAlpha(if (light) 0xFF334155.toInt() else 0xFFFFFFFF.toInt(), alpha)

    private fun backdrop(c: Canvas, w: Float, h: Float, accent: Int) {
        fill.color = 0xFF000000.toInt()
        fill.shader = if (light) {
            LinearGradient(0f, 0f, 0f, h, mix(0xFFF8FAFD.toInt(), accent, 0.10f), 0xFFE6ECF4.toInt(), Shader.TileMode.CLAMP)
        } else {
            LinearGradient(0f, 0f, 0f, h, mix(0xFF0B0E16.toInt(), accent, 0.22f), 0xFF06070B.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h, fill)
        fill.color = 0xFF000000.toInt()
        fill.shader = RadialGradient(w * 0.5f, h * 0.35f, max(w, h) * 0.6f, withAlpha(accent, if (light) 0.16f else 0.28f), 0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, fill)
        fill.shader = null
    }

    private fun star(p: Path, cx: Float, cy: Float, outer: Float, inner: Float, points: Int, rot: Float) {
        p.reset()
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outer else inner
            val a = rot - PI.toFloat() / 2 + i * PI.toFloat() / points
            val x = cx + cos(a) * r
            val y = cy + sin(a) * r
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
    }

    private fun sparkle(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        star(path2, cx, cy, r, r * 0.28f, 4, 0f)
        // A white sparkle would vanish on the light stage; it becomes a slate one with the same alpha.
        fill.color = if (light && (color and 0xFFFFFF) == 0xFFFFFF) ink(((color ushr 24) and 0xFF) / 255f) else color
        c.drawPath(path2, fill)
    }

    private fun heart(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        path.reset()
        path.moveTo(x, y + s * 0.9f)
        path.cubicTo(x - s * 1.4f, y - s * 0.1f, x - s * 0.6f, y - s * 1.1f, x, y - s * 0.35f)
        path.cubicTo(x + s * 0.6f, y - s * 1.1f, x + s * 1.4f, y - s * 0.1f, x, y + s * 0.9f)
        path.close()
        fill.color = color
        c.drawPath(path, fill)
        stroke.color = 0xFFFFFFFF.toInt()
        stroke.strokeWidth = 1.4f * d
        c.drawPath(path, stroke)
    }

    /** A flat disc seen face-on: silver with a turning highlight, a dark hub ring and an accent edge. */
    private fun discFace(c: Canvas, x: Float, y: Float, r: Float, angle: Float, accent: Int) {
        fill.color = 0xFF000000.toInt()
        fill.shader = RadialGradient(x, y, r, intArrayOf(0xFF1B2030.toInt(), 0xFFDDE2EC.toInt(), 0xFF8B94A6.toInt()), floatArrayOf(0.16f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, fill)
        c.save()
        c.rotate(angle, x, y)
        fill.color = 0xFF000000.toInt()
        fill.shader = SweepGradient(x, y, intArrayOf(0x00FFFFFF, 0x99FFFFFF.toInt(), 0x00FFFFFF, 0x55FFFFFF, 0x00FFFFFF), null)
        c.drawCircle(x, y, r, fill)
        c.restore()
        fill.shader = null
        stroke.color = withAlpha(accent, 0.75f)
        stroke.strokeWidth = 1f * d
        c.drawCircle(x, y, r, stroke)
        fill.color = 0xFF10131C.toInt()
        c.drawCircle(x, y, r * 0.2f, fill)
        stroke.color = withAlpha(0xFFFFFFFF.toInt(), 0.35f)
        c.drawCircle(x, y, r * 0.2f, stroke)
    }

    private fun ramp(p: Float, a: Float, b: Float) = ease(((p - a) / (b - a)).coerceIn(0f, 1f))

    /** Like [ramp] but overshooting a little before it settles, for things that pop into place. */
    private fun pop(p: Float, a: Float, b: Float): Float {
        val s = ((p - a) / (b - a)).coerceIn(0f, 1f) - 1f
        return 1f + 2.70158f * s * s * s + 1.70158f * s * s
    }

    private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

    /** A point at [q] (0..1) along a polyline given as x,y pairs, measured by length. */
    private fun pointOn(tr: FloatArray, q: Float): FloatArray {
        var total = 0f
        var j = 2
        while (j < tr.size) { total += kotlin.math.hypot(tr[j] - tr[j - 2], tr[j + 1] - tr[j - 1]); j += 2 }
        var left = q.coerceIn(0f, 1f) * total
        j = 2
        while (j < tr.size) {
            val seg = kotlin.math.hypot(tr[j] - tr[j - 2], tr[j + 1] - tr[j - 1])
            if (left <= seg || j == tr.size - 2) {
                val f = if (seg > 0f) (left / seg).coerceIn(0f, 1f) else 0f
                return floatArrayOf(tr[j - 2] + (tr[j] - tr[j - 2]) * f, tr[j - 1] + (tr[j + 1] - tr[j - 1]) * f)
            }
            left -= seg
            j += 2
        }
        return floatArrayOf(tr[tr.size - 2], tr[tr.size - 1])
    }

    // ---- Welcome: a wide handheld glides in, a disc cartridge slides into its side, the screen boots ----

    private fun pspWelcome(c: Canvas, w: Float, h: Float, t: Float, accent: Int, second: Int) {
        backdrop(c, w, h, accent)
        val p = (t % 7f) / 7f
        val glide = ramp(p, 0.02f, 0.2f) * (1f - ramp(p, 0.9f, 1f))
        val insert = ramp(p, 0.22f, 0.4f) * (1f - ramp(p, 0.8f, 0.88f))
        val power = ramp(p, 0.42f, 0.5f) * (1f - ramp(p, 0.78f, 0.84f))
        val bw = w * 0.74f
        val bh = h * 0.46f
        val cx = w * 0.43f - (1f - glide) * w * 0.6f
        val cy = h * 0.5f + sin(t * 1.3f) * h * 0.012f * glide
        // Floor glow.
        fill.color = 0xFF000000.toInt()
        fill.shader = RadialGradient(cx, h * 0.5f + bh * 0.8f, bw * 0.6f, withAlpha(accent, (0.12f + 0.3f * power) * glide), withAlpha(accent, 0f), Shader.TileMode.CLAMP)
        c.drawOval(cx - bw * 0.7f, h * 0.5f + bh * 0.55f, cx + bw * 0.7f, h * 0.5f + bh * 1.1f, fill)
        fill.shader = null
        // The disc cartridge, drawn first so the body hides the part that has slid in.
        val uw = bh * 0.62f
        val uh = bh * 0.74f
        val bodyRight = cx + bw / 2
        val ux = lerp(bodyRight + uw * 0.5f + w * 0.2f, bodyRight + uw * 0.2f, insert)
        val uy = cy + bh * 0.02f
        if (glide > 0.01f) {
            rect.set(ux - uw / 2, uy - uh / 2, ux + uw / 2, uy + uh / 2)
            fill.color = 0xFF000000.toInt()
            fill.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, 0xFF3C4356.toInt(), 0xFF1A1E2A.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(rect, 4 * d, 4 * d, fill)
            fill.shader = null
            stroke.color = withAlpha(accent, 0.55f)
            stroke.strokeWidth = 1.2f * d
            c.drawRoundRect(rect, 4 * d, 4 * d, stroke)
            fill.color = 0xFF07090D.toInt()
            c.drawCircle(ux, uy, uw * 0.37f, fill)
            discFace(c, ux, uy, uw * 0.33f, t * 140f, accent)
            fill.color = withAlpha(0xFFFFFFFF.toInt(), 0.22f)
            rect.set(ux - uw * 0.36f, rect.bottom - uh * 0.1f, ux + uw * 0.1f, rect.bottom - uh * 0.06f)
            c.drawRoundRect(rect, 1.5f * d, 1.5f * d, fill)
        }
        // Body.
        rect.set(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2)
        val br = bh * 0.34f
        fill.color = 0xFF000000.toInt()
        fill.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, 0xFF343A4C.toInt(), 0xFF171B26.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, br, br, fill)
        fill.shader = null
        stroke.color = withAlpha(accent, 0.3f + 0.5f * power)
        stroke.strokeWidth = 1.5f * d
        c.drawRoundRect(rect, br, br, stroke)
        stroke.color = withAlpha(0xFFFFFFFF.toInt(), 0.14f)
        stroke.strokeWidth = 1f * d
        c.drawLine(rect.left + br, rect.top + 2.5f * d, rect.right - br, rect.top + 2.5f * d, stroke)
        // Screen, bezel first.
        val sw = bw * 0.5f
        val sh = sw * 9f / 16f
        val scy = cy - bh * 0.02f
        rect.set(cx - sw / 2 - 2.5f * d, scy - sh / 2 - 2.5f * d, cx + sw / 2 + 2.5f * d, scy + sh / 2 + 2.5f * d)
        fill.color = 0xFF07090D.toInt()
        c.drawRoundRect(rect, 6 * d, 6 * d, fill)
        stroke.color = withAlpha(0xFFFFFFFF.toInt(), 0.16f)
        c.drawRoundRect(rect, 6 * d, 6 * d, stroke)
        rect.set(cx - sw / 2, scy - sh / 2, cx + sw / 2, scy + sh / 2)
        c.save()
        path2.reset()
        path2.addRoundRect(rect, 4 * d, 4 * d, Path.Direction.CW)
        c.clipPath(path2)
        if (power > 0f) {
            fill.color = 0xFF000000.toInt()
            fill.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, withAlpha(mix(0xFF0B1226.toInt(), accent, 0.45f), power), withAlpha(mix(0xFF07120F.toInt(), second, 0.35f), power), Shader.TileMode.CLAMP)
            c.drawRect(rect, fill)
            fill.shader = null
            val rib = ramp(p, 0.58f, 0.7f)
            for (k in 0 until 5) {
                path.reset()
                val base = rect.top + sh * (0.2f + 0.15f * k)
                for (i in 0..28) {
                    val u = i / 28f
                    val x = rect.left + rect.width() * u
                    val y = base + sin(u * 6.5f + t * (0.9f + 0.18f * k) + k * 1.7f) * sh * (0.1f + 0.03f * k) + sin(u * 3f - t * 0.6f + k) * sh * 0.06f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                val col = when (k % 3) { 0 -> accent; 1 -> second; else -> 0xFFFFFFFF.toInt() }
                stroke.color = withAlpha(col, 0.16f * rib * power)
                stroke.strokeWidth = 5f * d
                c.drawPath(path, stroke)
                stroke.color = withAlpha(col, 0.75f * rib * power)
                stroke.strokeWidth = (1f + 0.25f * k) * d
                c.drawPath(path, stroke)
            }
            val boot = ramp(p, 0.42f, 0.56f)
            stroke.color = withAlpha(0xFFFFFFFF.toInt(), (1f - boot) * 0.8f * power)
            stroke.strokeWidth = 2.5f * d
            c.drawCircle(cx, scy, sh * (0.15f + 0.9f * boot), stroke)
            val markA = ramp(p, 0.5f, 0.58f) * (1f - ramp(p, 0.64f, 0.72f)) * power
            if (markA > 0f) {
                val mark = sh * 0.2f * (1f + 0.05f * sin(t * 3f))
                stroke.color = withAlpha(accent, markA)
                stroke.strokeWidth = 2f * d
                c.drawCircle(cx, scy, mark * 1.3f, stroke)
                path.reset()
                path.moveTo(cx - mark * 0.4f, scy - mark * 0.6f)
                path.lineTo(cx + mark * 0.65f, scy)
                path.lineTo(cx - mark * 0.4f, scy + mark * 0.6f)
                path.close()
                fill.color = withAlpha(0xFFFFFFFF.toInt(), markA)
                c.drawPath(path, fill)
            }
        }
        c.restore()
        fill.color = 0xFF000000.toInt()
        fill.shader = LinearGradient(rect.left, rect.top, rect.left + rect.width() * 0.5f, rect.bottom, 0x1FFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, 4 * d, 4 * d, fill)
        fill.shader = null
        // D-pad, thumb nub, face buttons and the two small pills.
        val lx = cx - bw * 0.385f
        val rx = cx + bw * 0.385f
        val a = bh * 0.058f
        val dy = cy - bh * 0.1f
        fill.color = 0xFF0C0F16.toInt()
        rect.set(lx - a * 2.5f, dy - a, lx + a * 2.5f, dy + a)
        c.drawRoundRect(rect, a * 0.5f, a * 0.5f, fill)
        rect.set(lx - a, dy - a * 2.5f, lx + a, dy + a * 2.5f)
        c.drawRoundRect(rect, a * 0.5f, a * 0.5f, fill)
        if (power > 0.5f) {
            val dir = floor(t * 1.3f).toInt() % 4
            val (ox, oy) = when (dir) { 0 -> 0f to -1.7f; 1 -> 1.7f to 0f; 2 -> 0f to 1.7f; else -> -1.7f to 0f }
            fill.color = withAlpha(accent, power)
            c.drawCircle(lx + ox * a, dy + oy * a, a * 0.5f, fill)
        }
        val ny = cy + bh * 0.27f
        val tilt = power * bh * 0.012f
        fill.color = 0xFF0C0F16.toInt()
        c.drawCircle(lx, ny, bh * 0.075f, fill)
        fill.color = 0xFF3A4152.toInt()
        c.drawCircle(lx + sin(t * 2.1f) * tilt, ny + cos(t * 1.7f) * tilt, bh * 0.052f, fill)
        val colors = intArrayOf(0xFF4ADE80.toInt(), 0xFFF87171.toInt(), 0xFF60A5FA.toInt(), 0xFFFACC15.toInt())
        val gap = bh * 0.1f
        val pos = arrayOf(floatArrayOf(0f, -1f), floatArrayOf(1f, 0f), floatArrayOf(0f, 1f), floatArrayOf(-1f, 0f))
        val beat = t * 1.8f
        val active = floor(beat).toInt() % 4
        val k = beat - floor(beat)
        for (i in 0 until 4) {
            val bx = rx + pos[i][0] * gap
            val by = dy + pos[i][1] * gap
            val lit = power > 0.5f && i == active && k < 0.5f
            fill.color = if (lit) colors[i] else withAlpha(colors[i], 0.3f + 0.25f * power)
            c.drawCircle(bx, by, bh * (if (lit) 0.046f else 0.04f), fill)
            if (power > 0.5f && i == active) {
                stroke.color = withAlpha(colors[i], (1f - k) * 0.8f * power)
                stroke.strokeWidth = 1.1f * d
                c.drawCircle(bx, by, bh * 0.046f * (1f + k * 1.5f), stroke)
            }
        }
        fill.color = withAlpha(0xFFFFFFFF.toInt(), 0.2f)
        for (i in 0..1) {
            rect.set(rx - bh * 0.2f + i * bh * 0.22f, cy + bh * 0.3f, rx - bh * 0.06f + i * bh * 0.22f, cy + bh * 0.3f + bh * 0.035f)
            c.drawRoundRect(rect, 1.5f * d, 1.5f * d, fill)
        }
        fill.color = withAlpha(0xFF4ADE80.toInt(), power)
        c.drawCircle(cx - bw * 0.2f, cy + bh * 0.36f, 1.3f * d, fill)
    }

    // ---- Emulation: the handheld screen grows into a phone, touch controls pop in, sliders move, a gauge reads 60 ----

    private fun gameScene(c: Canvas, l: Float, tp: Float, r: Float, b: Float, t: Float, accent: Int, second: Int, corner: Float) {
        c.save()
        rect.set(l, tp, r, b)
        path2.reset()
        path2.addRoundRect(rect, corner, corner, Path.Direction.CW)
        c.clipPath(path2)
        val wid = r - l
        val hgt = b - tp
        fill.color = 0xFF000000.toInt()
        fill.shader = LinearGradient(0f, tp, 0f, b, mix(0xFF0A1630.toInt(), accent, 0.35f), mix(0xFF0A1A18.toInt(), second, 0.4f), Shader.TileMode.CLAMP)
        c.drawRect(l, tp, r, b, fill)
        val sx = l + wid * 0.72f
        val sy = tp + hgt * 0.34f
        fill.color = 0xFF000000.toInt()
        fill.shader = RadialGradient(sx, sy, hgt * 0.55f, withAlpha(0xFFFFD27A.toInt(), 0.5f), withAlpha(0xFFFFD27A.toInt(), 0f), Shader.TileMode.CLAMP)
        c.drawCircle(sx, sy, hgt * 0.55f, fill)
        fill.shader = null
        fill.color = 0xFFFFE9B0.toInt()
        c.drawCircle(sx, sy, hgt * 0.085f, fill)
        for (k in 0 until 9) {
            val tw = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 2f + k * 1.9f))
            fill.color = withAlpha(0xFFFFFFFF.toInt(), 0.5f * tw)
            c.drawCircle(l + wid * ((k * 0.37f) % 0.62f + 0.04f), tp + hgt * (0.06f + (k * 0.23f) % 0.3f), 0.8f * d, fill)
        }
        for (layer in 0..1) {
            path.reset()
            path.moveTo(l, b)
            for (i in 0..24) {
                val u = i / 24f
                val y = tp + hgt * (0.64f + 0.13f * layer) + sin(u * (5f + 2f * layer) + t * (0.5f + 0.45f * layer)) * hgt * (0.07f - 0.015f * layer)
                path.lineTo(l + wid * u, y)
            }
            path.lineTo(r, b)
            path.close()
            fill.color = mix(0xFF0B1C2E.toInt(), accent, 0.28f - 0.18f * layer)
            c.drawPath(path, fill)
        }
        c.restore()
    }

    private fun pspPower(c: Canvas, w: Float, h: Float, t: Float, accent: Int, second: Int) {
        backdrop(c, w, h, accent)
        val p = (t % 7f) / 7f
        val out = ramp(p, 0.9f, 1f)
        val ex = ramp(p, 0.05f, 0.27f) * (1f - out)
        val green = 0xFF34D399.toInt()
        // The small handheld, fading as its screen grows.
        val hw = w * 0.74f
        val hh = h * 0.46f
        val hcx = w * 0.43f
        val hcy = h * 0.5f
        val hold = (1f - ex * 1.6f).coerceIn(0f, 1f)
        if (hold > 0f) {
            rect.set(hcx - hw / 2, hcy - hh / 2, hcx + hw / 2, hcy + hh / 2)
            fill.color = withAlpha(0xFF000000.toInt(), hold)
            fill.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, 0xFF343A4C.toInt(), 0xFF171B26.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(rect, hh * 0.34f, hh * 0.34f, fill)
            fill.shader = null
            stroke.color = withAlpha(accent, 0.7f * hold)
            stroke.strokeWidth = 1.5f * d
            c.drawRoundRect(rect, hh * 0.34f, hh * 0.34f, stroke)
            fill.color = withAlpha(0xFF0C0F16.toInt(), hold)
            val a = hh * 0.058f
            rect.set(hcx - hw * 0.385f - a * 2.5f, hcy - hh * 0.1f - a, hcx - hw * 0.385f + a * 2.5f, hcy - hh * 0.1f + a)
            c.drawRoundRect(rect, a * 0.5f, a * 0.5f, fill)
            rect.set(hcx - hw * 0.385f - a, hcy - hh * 0.1f - a * 2.5f, hcx - hw * 0.385f + a, hcy - hh * 0.1f + a * 2.5f)
            c.drawRoundRect(rect, a * 0.5f, a * 0.5f, fill)
            val colors = intArrayOf(0xFF4ADE80.toInt(), 0xFFF87171.toInt(), 0xFF60A5FA.toInt(), 0xFFFACC15.toInt())
            val offs = arrayOf(floatArrayOf(0f, -1f), floatArrayOf(1f, 0f), floatArrayOf(0f, 1f), floatArrayOf(-1f, 0f))
            for (i in 0 until 4) {
                fill.color = withAlpha(colors[i], 0.5f * hold)
                c.drawCircle(hcx + hw * 0.385f + offs[i][0] * hh * 0.1f, hcy - hh * 0.1f + offs[i][1] * hh * 0.1f, hh * 0.04f, fill)
            }
        }
        // The screen rectangle becomes a phone.
        val sw0 = hw * 0.5f
        val sh0 = sw0 * 9f / 16f
        val pw = w * 0.6f
        val ph = pw / 2f
        val pcx = w * 0.36f
        val pcy = h * 0.5f
        val l = lerp(hcx - sw0 / 2, pcx - pw / 2, ex)
        val r = lerp(hcx + sw0 / 2, pcx + pw / 2, ex)
        val tp = lerp(hcy - hh * 0.02f - sh0 / 2, pcy - ph / 2, ex)
        val b = lerp(hcy - hh * 0.02f + sh0 / 2, pcy + ph / 2, ex)
        if (ex > 0f) {
            val fr = 3f * d * ex
            rect.set(l - fr, tp - fr, r + fr, b + fr)
            fill.color = 0xFF0B0D12.toInt()
            c.drawRoundRect(rect, lerp(5f, 11f, ex) * d, lerp(5f, 11f, ex) * d, fill)
            stroke.color = withAlpha(accent, 0.25f + 0.5f * ex)
            stroke.strokeWidth = 1.5f * d
            c.drawRoundRect(rect, lerp(5f, 11f, ex) * d, lerp(5f, 11f, ex) * d, stroke)
        }
        gameScene(c, l, tp, r, b, t, accent, second, lerp(4f, 8f, ex) * d)
        // Translucent touch controls pop in one by one.
        if (ex > 0.95f) {
            val fade = 1f - out
            val cy = (tp + b) / 2
            val pxw = r - l
            val pxh = b - tp
            fun glass(a: Float) { fill.color = withAlpha(0xFFFFFFFF.toInt(), 0.2f * a * fade); stroke.color = withAlpha(0xFFFFFFFF.toInt(), 0.5f * a * fade); stroke.strokeWidth = 0.9f * d }
            // Shoulder pills.
            for (i in 0..1) {
                val s = pop(p, 0.3f + i * 0.03f, 0.36f + i * 0.03f)
                glass(s)
                val x0 = if (i == 0) l + pxw * 0.05f else r - pxw * 0.05f - pxw * 0.16f * s
                rect.set(x0, tp + pxh * 0.07f, x0 + pxw * 0.16f * s, tp + pxh * 0.07f + pxh * 0.09f)
                c.drawRoundRect(rect, 2 * d, 2 * d, fill)
                c.drawRoundRect(rect, 2 * d, 2 * d, stroke)
            }
            // D-pad.
            run {
                val s = pop(p, 0.36f, 0.42f)
                glass(s)
                val x = l + pxw * 0.13f
                val y = tp + pxh * 0.45f
                val a = pxh * 0.085f * s
                rect.set(x - a * 2.4f, y - a, x + a * 2.4f, y + a)
                c.drawRoundRect(rect, a * 0.5f, a * 0.5f, fill)
                c.drawRoundRect(rect, a * 0.5f, a * 0.5f, stroke)
                rect.set(x - a, y - a * 2.4f, x + a, y + a * 2.4f)
                c.drawRoundRect(rect, a * 0.5f, a * 0.5f, fill)
                c.drawRoundRect(rect, a * 0.5f, a * 0.5f, stroke)
            }
            // Left stick.
            run {
                val s = pop(p, 0.4f, 0.46f)
                glass(s)
                c.drawCircle(l + pxw * 0.23f, tp + pxh * 0.8f, pxh * 0.1f * s, fill)
                c.drawCircle(l + pxw * 0.23f, tp + pxh * 0.8f, pxh * 0.1f * s, stroke)
            }
            // Face buttons.
            val cols = intArrayOf(0xFF4ADE80.toInt(), 0xFFF87171.toInt(), 0xFF60A5FA.toInt(), 0xFFFACC15.toInt())
            val offs = arrayOf(floatArrayOf(0f, -1f), floatArrayOf(1f, 0f), floatArrayOf(0f, 1f), floatArrayOf(-1f, 0f))
            val hot = floor(t * 1.6f).toInt() % 4
            for (i in 0 until 4) {
                val s = pop(p, 0.44f + i * 0.025f, 0.5f + i * 0.025f)
                glass(s)
                val x = r - pxw * 0.13f + offs[i][0] * pxh * 0.15f
                val y = tp + pxh * 0.45f + offs[i][1] * pxh * 0.15f
                c.drawCircle(x, y, pxh * 0.075f * s, fill)
                fill.color = withAlpha(cols[i], (if (i == hot && p > 0.56f) 0.75f else 0.3f) * s * fade)
                c.drawCircle(x, y, pxh * 0.06f * s, fill)
                c.drawCircle(x, y, pxh * 0.075f * s, stroke)
            }
            // Start and select.
            for (i in 0..1) {
                val s = pop(p, 0.54f + i * 0.02f, 0.6f + i * 0.02f)
                glass(s)
                val x = (l + r) / 2 + (i - 0.5f) * pxw * 0.2f
                rect.set(x - pxw * 0.05f * s, b - pxh * 0.14f, x + pxw * 0.05f * s, b - pxh * 0.14f + pxh * 0.06f)
                c.drawRoundRect(rect, 1.5f * d, 1.5f * d, fill)
                c.drawRoundRect(rect, 1.5f * d, 1.5f * d, stroke)
            }
        }
        // Settings panel with three moving sliders.
        val panelIn = ramp(p, 0.34f, 0.46f) * (1f - out)
        if (panelIn > 0f) {
            val px0 = w * 0.7f + (1f - panelIn) * 10f * d
            rect.set(px0, h * 0.1f, px0 + w * 0.27f, h * 0.52f)
            fill.color = withAlpha(0xFF0E1320.toInt(), (if (light) 1f else 0.85f) * panelIn)
            c.drawRoundRect(rect, 7 * d, 7 * d, fill)
            stroke.color = withAlpha(accent, 0.4f * panelIn)
            stroke.strokeWidth = 1f * d
            c.drawRoundRect(rect, 7 * d, 7 * d, stroke)
            val inner = w * 0.27f
            for (i in 0 until 3) {
                val ry = h * 0.17f + i * h * 0.115f
                fill.color = withAlpha(0xFFFFFFFF.toInt(), 0.32f * panelIn)
                rect.set(px0 + inner * 0.12f, ry - h * 0.035f, px0 + inner * (0.2f + 0.13f * ((i + 1) % 3)), ry - h * 0.035f + 1.6f * d)
                c.drawRoundRect(rect, d, d, fill)
                val v = 0.5f + 0.4f * sin(t * (0.9f + i * 0.45f) + i * 2.1f)
                val x0 = px0 + inner * 0.12f
                val x1 = px0 + inner * 0.88f
                fill.color = withAlpha(0xFFFFFFFF.toInt(), 0.14f * panelIn)
                rect.set(x0, ry, x1, ry + 2.6f * d)
                c.drawRoundRect(rect, d, d, fill)
                fill.color = withAlpha(if (i == 1) green else accent, 0.9f * panelIn)
                rect.set(x0, ry, x0 + (x1 - x0) * v, ry + 2.6f * d)
                c.drawRoundRect(rect, d, d, fill)
                fill.color = withAlpha(0xFFFFFFFF.toInt(), panelIn)
                c.drawCircle(x0 + (x1 - x0) * v, ry + 1.3f * d, 3f * d, fill)
            }
        }
        // Speed gauge.
        val gaugeIn = ramp(p, 0.48f, 0.56f) * (1f - out)
        if (gaugeIn > 0f) {
            val gx = w * 0.835f
            val gy = h * 0.8f
            val gr = h * 0.19f
            val base = (0.9f * pop(p, 0.52f, 0.72f)).coerceIn(0f, 1f)
            val v = (base + (if (p > 0.72f) sin(t * 6f) * 0.012f else 0f)).coerceIn(0f, 1f)
            rect.set(gx - gr, gy - gr, gx + gr, gy + gr)
            stroke.color = ink(0.14f * gaugeIn)
            stroke.strokeWidth = 3.2f * d
            c.drawArc(rect, 180f, 180f, false, stroke)
            stroke.color = withAlpha(mix(accent, green, v), 0.95f * gaugeIn)
            c.drawArc(rect, 180f, 180f * v, false, stroke)
            stroke.color = ink(0.35f * gaugeIn)
            stroke.strokeWidth = 1f * d
            for (k in 0..6) {
                val ang = PI.toFloat() + k * PI.toFloat() / 6f
                c.drawLine(gx + cos(ang) * gr * 1.2f, gy + sin(ang) * gr * 1.2f, gx + cos(ang) * gr * 1.33f, gy + sin(ang) * gr * 1.33f, stroke)
            }
            val na = PI.toFloat() + v * PI.toFloat()
            stroke.color = ink(gaugeIn)
            stroke.strokeWidth = 1.8f * d
            c.drawLine(gx, gy, gx + cos(na) * gr * 0.85f, gy + sin(na) * gr * 0.85f, stroke)
            fill.color = ink(gaugeIn)
            c.drawCircle(gx, gy, 2.4f * d, fill)
            text.color = ink(gaugeIn)
            text.textSize = h * 0.12f
            c.drawText(((base / 0.9f) * 60f + 0.5f).toInt().coerceIn(0, 60).toString(), gx, gy + h * 0.15f, text)
        }
    }

    // ---- Library: tall disc cases drop and flip onto a shelf in two rows, one lifts out and its disc spins out ----

    private val caseTints = intArrayOf(
        0xFFF97316.toInt(), 0xFF7C2D12.toInt(),
        0xFFEF4444.toInt(), 0xFF450A0A.toInt(),
        0xFF22D3EE.toInt(), 0xFF0E3A5B.toInt(),
        0xFFA3E635.toInt(), 0xFF1A3B1F.toInt(),
        0xFFFACC15.toInt(), 0xFF3D2A05.toInt(),
        0xFF38BDF8.toInt(), 0xFF101C3A.toInt(),
        0xFF2DD4BF.toInt(), 0xFF0B2E2B.toInt(),
        0xFF34D399.toInt(), 0xFF064E3B.toInt()
    )

    private fun discCase(c: Canvas, x: Float, y: Float, cw: Float, ch: Float, seed: Int, t: Float, accent: Int) {
        val i = ((seed % 8) + 8) % 8
        val light = caseTints[i * 2]
        val dark = caseTints[i * 2 + 1]
        c.save()
        rect.set(x, y, x + cw, y + ch)
        path.reset()
        path.addRoundRect(rect, 3 * d, 3 * d, Path.Direction.CW)
        c.clipPath(path)
        fill.color = 0xFF000000.toInt()
        fill.shader = LinearGradient(x, y, x, y + ch, dark, mix(dark, light, 0.5f), Shader.TileMode.CLAMP)
        c.drawRect(rect, fill)
        fill.shader = null
        // Spine strip and header.
        fill.color = 0x66000000
        c.drawRect(x, y, x + cw * 0.14f, y + ch, fill)
        fill.color = 0xE6101114.toInt()
        c.drawRect(x + cw * 0.14f, y, x + cw, y + ch * 0.12f, fill)
        fill.color = 0x55FFFFFF
        c.drawRect(x + cw * 0.22f, y + ch * 0.04f, x + cw * 0.62f, y + ch * 0.075f, fill)
        // Art in the upper half.
        val ax = x + cw * 0.57f
        when (i % 3) {
            0 -> {
                fill.color = light
                c.drawCircle(ax, y + ch * 0.3f, cw * 0.2f, fill)
                fill.color = withAlpha(dark, 0.95f)
                path2.reset()
                path2.moveTo(x + cw * 0.14f, y + ch * 0.5f)
                path2.lineTo(x + cw * 0.45f, y + ch * 0.32f)
                path2.lineTo(x + cw * 0.7f, y + ch * 0.46f)
                path2.lineTo(x + cw, y + ch * 0.36f)
                path2.lineTo(x + cw, y + ch * 0.55f)
                path2.lineTo(x + cw * 0.14f, y + ch * 0.55f)
                path2.close()
                c.drawPath(path2, fill)
            }
            1 -> {
                fill.color = light
                star(path2, ax, y + ch * 0.32f, cw * 0.27f, cw * 0.11f, 6, t * 0.4f)
                c.drawPath(path2, fill)
            }
            else -> {
                stroke.color = withAlpha(light, 0.9f)
                stroke.strokeWidth = ch * 0.03f
                for (k in 0 until 4) {
                    val yy = y + ch * (0.2f + k * 0.07f)
                    c.drawLine(x + cw * 0.18f, yy + cw * 0.18f, x + cw * 1.05f, yy - cw * 0.22f, stroke)
                }
            }
        }
        // The round disc window on the front.
        val wx = ax
        val wy = y + ch * 0.74f
        fill.color = 0xFF07090D.toInt()
        c.drawCircle(wx, wy, cw * 0.31f, fill)
        discFace(c, wx, wy, cw * 0.27f, t * 120f + seed * 40f, accent)
        c.restore()
    }

    private fun pspShelf(c: Canvas, w: Float, h: Float, t: Float, accent: Int) {
        backdrop(c, w, h, accent)
        val period = 8f
        val round = floor(t / period).toInt()
        val p = (t % period) / period
        val cols = 6
        val rows = 2
        val gap = w * 0.022f
        val ch = h * 0.36f
        val cw = ch * 0.56f
        val gridW = cols * cw + (cols - 1) * gap
        val left = (w - gridW) / 2
        val y0 = h * 0.07f
        val rowGap = h * 0.08f
        val fav = (round * 5 + 2) % (cols * rows)
        // Shelves.
        for (r in 0 until rows) {
            val sy = y0 + r * (ch + rowGap) + ch
            rect.set(left - 5 * d, sy, left + gridW + 5 * d, sy + h * 0.04f)
            fill.color = 0xFF000000.toInt()
            fill.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, mix(0xFF222B3A.toInt(), accent, 0.2f), 0xFF0C1018.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(rect, 2 * d, 2 * d, fill)
            fill.shader = null
            stroke.color = withAlpha(accent, 0.45f)
            stroke.strokeWidth = 1f * d
            c.drawLine(rect.left + 2 * d, rect.top + 0.5f * d, rect.right - 2 * d, rect.top + 0.5f * d, stroke)
        }
        for (pass in 0..1) for (r in 0 until rows) for (col in 0 until cols) {
            val i = r * cols + col
            if ((i == fav) != (pass == 1)) continue
            val x = left + col * (cw + gap)
            val y = y0 + r * (ch + rowGap)
            val inAt = 0.03f + i * 0.032f
            val outAt = 0.88f + i * 0.008f
            val flipIn = ease(((p - inAt) / 0.08f).coerceIn(0f, 1f))
            val flipOut = ease(((p - outAt) / 0.06f).coerceIn(0f, 1f))
            val angle = flipIn * (1f - flipOut)
            if (angle <= 0.001f) continue
            val sx = abs(cos(angle * PI.toFloat()))
            val lift = if (i == fav) ramp(p, 0.52f, 0.6f) * (1f - ramp(p, 0.84f, 0.88f)) else 0f
            val drop = (1f - flipIn) * ch * 0.35f
            if (i == fav && lift > 0f) {
                // The disc slides out of the top of its case and spins, half of it showing.
                val discOut = ramp(p, 0.6f, 0.72f) * (1f - ramp(p, 0.8f, 0.86f))
                val dr = cw * 0.66f
                val dcx = x + cw / 2
                val dcy = lerp(y + ch * 0.62f, y + ch * 0.02f, discOut) - ch * 0.1f * lift
                if (discOut > 0f) {
                    discFace(c, dcx, dcy, dr, t * 260f * discOut, accent)
                    stroke.color = withAlpha(accent, 0.35f * discOut)
                    stroke.strokeWidth = 1f * d
                    c.drawCircle(dcx, dcy, dr * 1.14f, stroke)
                }
            }
            c.save()
            c.translate(x + cw / 2, y + ch / 2 - drop - ch * 0.1f * lift)
            c.scale(sx * (1f + 0.08f * lift), 1f + 0.08f * lift)
            c.translate(-cw / 2, -ch / 2)
            if (angle < 0.5f) {
                rect.set(0f, 0f, cw, ch)
                fill.color = 0xFF000000.toInt()
                fill.shader = LinearGradient(0f, 0f, cw, ch, mix(0xFF1A1F2B.toInt(), accent, 0.3f), 0xFF11141B.toInt(), Shader.TileMode.CLAMP)
                c.drawRoundRect(rect, 3 * d, 3 * d, fill)
                fill.shader = null
                stroke.color = withAlpha(accent, 0.5f)
                stroke.strokeWidth = 1.1f * d
                c.drawRoundRect(rect, 3 * d, 3 * d, stroke)
            } else {
                discCase(c, 0f, 0f, cw, ch, round * 5 + i * 3, t, accent)
            }
            c.restore()
            if (lift > 0f) {
                stroke.color = withAlpha(accent, lift)
                stroke.strokeWidth = 1.8f * d
                val grow = 1f + 0.08f * lift
                val ccx = x + cw / 2
                val ccy = y + ch / 2 - ch * 0.1f * lift
                rect.set(ccx - cw * grow / 2 - 2.5f * d, ccy - ch * grow / 2 - 2.5f * d, ccx + cw * grow / 2 + 2.5f * d, ccy + ch * grow / 2 + 2.5f * d)
                c.drawRoundRect(rect, 5 * d, 5 * d, stroke)
                val pop = ramp(p, 0.7f, 0.77f) * (1f - ramp(p, 0.84f, 0.88f))
                if (pop > 0f) {
                    val hx = x + cw
                    val hy = y - ch * 0.04f
                    val hs = cw * 0.3f * pop * (1f + 0.25f * sin(pop * PI.toFloat()))
                    heart(c, hx, hy, hs, 0xFFF43F5E.toInt())
                    for (k in 0 until 5) {
                        val a = k * 1.256f - 1.2f
                        val rr = hs * (1.3f + pop * 0.8f)
                        sparkle(c, hx + cos(a) * rr, hy + sin(a) * rr, 2.6f * d * pop, withAlpha(0xFFFFFFFF.toInt(), 1f - pop * 0.4f))
                    }
                }
            }
        }
    }

    // ---- Pro: a golden star with turning rays, a shine sweeping over it and sparkles in orbit ----

    private fun pro(c: Canvas, w: Float, h: Float, t: Float, accent: Int) {
        backdrop(c, w, h, accent)
        val cx = w / 2
        val cy = h / 2
        val gold = 0xFFFFC94A.toInt()
        // Rays.
        c.save()
        c.rotate(t * 12f, cx, cy)
        fill.color = if (light) withAlpha(0xFFF59E0B.toInt(), 0.14f) else withAlpha(gold, 0.08f)
        val rayLen = max(w, h)
        for (k in 0 until 12) {
            val a = k * (PI.toFloat() / 6)
            path.reset()
            path.moveTo(cx, cy)
            path.lineTo(cx + cos(a - 0.11f) * rayLen, cy + sin(a - 0.11f) * rayLen)
            path.lineTo(cx + cos(a + 0.11f) * rayLen, cy + sin(a + 0.11f) * rayLen)
            path.close()
            c.drawPath(path, fill)
        }
        c.restore()
        fill.color = 0xFF000000.toInt()
        fill.shader = RadialGradient(cx, cy, h * 0.5f, withAlpha(gold, 0.35f), 0, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, h * 0.5f, fill)
        fill.shader = null
        // Star.
        val pulse = 1f + 0.04f * sin(t * 2.4f)
        val r = h * 0.3f * pulse
        star(path, cx, cy, r, r * 0.46f, 5, 0f)
        fill.color = 0xFF000000.toInt()
        fill.shader = LinearGradient(cx, cy - r, cx, cy + r, 0xFFFFE08A.toInt(), 0xFFF59E0B.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, fill)
        fill.shader = null
        stroke.color = 0xFFFFF3C4.toInt()
        stroke.strokeWidth = 2f * d
        c.drawPath(path, stroke)
        // Shine.
        c.save()
        c.clipPath(path)
        val sweep = ((t * 0.45f) % 1.6f) - 0.3f
        val bx = cx - r * 1.4f + sweep * r * 2.8f
        fill.color = 0xFF000000.toInt()
        fill.shader = LinearGradient(bx - r * 0.3f, 0f, bx + r * 0.3f, 0f, intArrayOf(0, 0xB3FFFFFF.toInt(), 0), null, Shader.TileMode.CLAMP)
        c.save()
        c.skew(-0.35f, 0f)
        c.drawRect(bx - r * 0.3f + cy * 0.35f, cy - r, bx + r * 0.3f + cy * 0.35f, cy + r, fill)
        c.restore()
        fill.shader = null
        c.restore()
        // Orbiting sparkles.
        for (k in 0 until 7) {
            val a = t * 0.7f + k * (2 * PI.toFloat() / 7)
            val ox = cx + cos(a) * w * 0.36f
            val oy = cy + sin(a) * h * 0.36f
            val tw = 0.5f + 0.5f * sin(t * 3f + k * 1.3f)
            sparkle(c, ox, oy, (2.5f + 3.5f * tw) * d, withAlpha(if (k % 2 == 0) gold else 0xFFFFFFFF.toInt(), 0.5f + 0.5f * tw))
        }
    }

    private fun ease(x: Float) = x * x * (3f - 2f * x)

    private fun withAlpha(color: Int, alpha: Float): Int =
        (((color ushr 24) * alpha.coerceIn(0f, 1f)).toInt() shl 24) or (color and 0xFFFFFF)

    private fun mix(a: Int, b: Int, f: Float): Int {
        fun ch(s: Int) = (((a shr s) and 0xFF) * (1f - f) + ((b shr s) and 0xFF) * f).toInt() shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }
}
