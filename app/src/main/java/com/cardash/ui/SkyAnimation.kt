package com.cardash.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.cardash.Sky
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Animated weather background for Park mode. Still image when [animate] is false. */
@Composable
fun SkyAnimation(kind: Sky, animate: Boolean, modifier: Modifier = Modifier) {
    val scene = remember(kind) { SkyScene(kind) }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(scene, animate) {
        if (animate) {
            while (true) withFrameNanos { frame = it }
        }
    }
    Canvas(modifier) {
        val f = frame
        with(scene) { render(f) }
    }
}

private class Flake(var x: Float, var y: Float, val z: Float, val r: Float, val v: Float, val ph: Float)
private class Streak(var x: Float, var y: Float, val z: Float, val l: Float, val v: Float)
private class Drop(var x: Float, var y: Float, val r: Float, val slide: Boolean, var v: Float, var life: Float)
private class Star(val x: Float, val y: Float, val r: Float, val ph: Float, val sp: Float)
private class Puff(val dx: Float, val dy: Float, val r: Float)
private class Cloud(var x: Float, val y: Float, val v: Float, val a: Float, val dark: Boolean, val parts: List<Puff>)

private class SkyScene(val kind: Sky) {
    private val rnd = java.util.Random()
    private fun r(a: Float, b: Float) = a + rnd.nextFloat() * (b - a)

    private var w = 0f
    private var h = 0f
    private var d = 1f
    private var t = 0f
    private var last = 0L

    private val flakes = ArrayList<Flake>()
    private val streaks = ArrayList<Streak>()
    private val drops = ArrayList<Drop>()
    private val stars = ArrayList<Star>()
    private val clouds = ArrayList<Cloud>()

    private var flash = 0f
    private var bolt: List<Offset>? = null
    private var branches: List<List<Offset>> = emptyList()
    private var boltLife = 0f
    private var shoot: Offset? = null
    private var shootK = 0f

    private val skyColors: List<Color> = when (kind) {
        Sky.SNOW -> listOf(Color(0xFF1B3550), Color(0xFF3D5F7F), Color(0xFF8AA6BD))
        Sky.RAIN -> listOf(Color(0xFF1A222C), Color(0xFF2B3846), Color(0xFF46566A))
        Sky.SUN -> listOf(Color(0xFF0A5FD0), Color(0xFF2F8CF0), Color(0xFF8FC8FF))
        Sky.CLOUD -> listOf(Color(0xFF4A5869), Color(0xFF6C7B8D), Color(0xFF9AA7B6))
        Sky.STORM -> listOf(Color(0xFF0D0B1C), Color(0xFF1E1A36), Color(0xFF3A3456))
        Sky.NIGHT -> listOf(Color(0xFF03061A), Color(0xFF0B1440), Color(0xFF1E2A63))
    }

    private fun setup(width: Float, height: Float, density: Float) {
        w = width; h = height; d = density
        flakes.clear(); streaks.clear(); drops.clear(); stars.clear(); clouds.clear()
        bolt = null; shoot = null; flash = 0f
        when (kind) {
            Sky.SNOW -> {
                repeat(140) {
                    val z = rnd.nextFloat()
                    flakes += Flake(r(0f, w), r(0f, h), z, (0.6f + z * z * 3.4f) * d, (0.25f + z * 1.1f) * d, r(0f, 6.28f))
                }
                flakes.sortBy { it.z }
                repeat(3) { clouds += cloud(dark = false, far = true) }
            }
            Sky.RAIN, Sky.STORM -> {
                repeat(160) {
                    val z = rnd.nextFloat()
                    streaks += Streak(r(0f, w * 1.2f), r(-h, h), z, (10f + z * 26f) * d, (9f + z * 14f) * d)
                }
                repeat(14) { drops += drop(anywhere = true) }
                repeat(5) { clouds += cloud(dark = true, far = it < 3) }
            }
            Sky.CLOUD -> {
                repeat(4) { clouds += cloud(dark = false, far = true) }
                repeat(3) { clouds += cloud(dark = false, far = false) }
            }
            Sky.SUN -> repeat(2) { clouds += cloud(dark = false, far = true) }
            Sky.NIGHT -> repeat(130) {
                stars += Star(r(0f, w), r(0f, h * 0.9f), r(0.3f, 1.4f) * d, r(0f, 6.28f), r(0.01f, 0.04f))
            }
        }
    }

    private fun cloud(dark: Boolean, far: Boolean): Cloud {
        val n = 7 + rnd.nextInt(5)
        val cw = r(120f, 220f) * d
        val parts = List(n) { Puff(r(-cw / 2, cw / 2), r(-18f, 12f) * d, r(30f, 58f) * d) }
        return Cloud(
            x = r(-100f * d, w),
            y = (if (far) r(10f, 50f) else r(40f, 110f)) * d,
            v = (if (far) 0.08f else 0.22f) * d,
            a = if (far) 0.35f else 0.6f,
            dark = dark,
            parts = parts,
        )
    }

    private fun drop(anywhere: Boolean) = Drop(
        x = r(0f, w),
        y = if (anywhere) r(0f, h) else r(-10f, h * 0.4f),
        r = r(2f, 5.5f) * d,
        slide = rnd.nextFloat() < 0.25f,
        v = 0f,
        life = r(200f, 600f),
    )

    fun DrawScope.render(frameNanos: Long) {
        if (size.width != w || size.height != h) setup(size.width, size.height, density)
        val f = if (last == 0L || frameNanos == 0L) 1f else ((frameNanos - last) / 16_666_667f).coerceIn(0f, 3f)
        last = frameNanos
        t += f

        drawRect(Brush.verticalGradient(0f to skyColors[0], 0.6f to skyColors[1], 1f to skyColors[2]))

        when (kind) {
            Sky.SUN -> { sun(); clouds(f) }
            Sky.CLOUD -> clouds(f)
            Sky.NIGHT -> night(f)
            Sky.SNOW -> { clouds(f); snow(f) }
            Sky.RAIN -> { clouds(f); rain(f) }
            Sky.STORM -> { clouds(f); storm(f); rain(f) }
        }
    }

    private fun DrawScope.puff(c: Offset, rad: Float, a: Float, tint: Color = Color.White) {
        if (rad <= 0f) return
        drawCircle(
            brush = Brush.radialGradient(
                0f to tint.copy(alpha = a),
                0.5f to tint.copy(alpha = a * 0.55f),
                1f to Color.Transparent,
                center = c,
                radius = rad,
            ),
            radius = rad,
            center = c,
        )
    }

    private fun DrawScope.clouds(f: Float) {
        for (c in clouds) {
            c.x += c.v * f
            if (c.x - 250f * d > w) c.x = -250f * d
            val tint = if (c.dark) Color(0xFF3A3850) else Color.White
            val a = if (c.dark) c.a * 0.8f else c.a
            for (p in c.parts) puff(Offset(c.x + p.dx, c.y + p.dy), p.r, a, tint)
        }
    }

    private fun DrawScope.sun() {
        val center = Offset(w * 0.8f, h * 0.22f)
        val pulse = 1f + sin(t / 90f) * 0.04f
        val glow = w * 0.9f * pulse
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color(0xBFFFF0BE),
                0.12f to Color(0x59FFDC8C),
                0.4f to Color(0x14FFDC8C),
                1f to Color.Transparent,
                center = center,
                radius = glow,
            ),
            radius = glow,
            center = center,
        )
        val len = w * 0.9f
        rotate(degrees = t / 1600f * 57.3f, pivot = center) {
            for (i in 0 until 8) {
                rotate(degrees = i * 45f, pivot = center) {
                    val p = Path().apply {
                        moveTo(center.x, center.y)
                        lineTo(center.x + len, center.y - 14f * d)
                        lineTo(center.x + len, center.y + 14f * d)
                        close()
                    }
                    drawPath(
                        p,
                        Brush.horizontalGradient(0f to Color(0x1AFFF5D2), 1f to Color.Transparent, startX = center.x, endX = center.x + len),
                        blendMode = BlendMode.Plus,
                    )
                }
            }
        }
        drawCircle(Color(0xFFFFF8E0), 14f * d, center)
        val dx = w * 0.5f - center.x
        val dy = h * 0.75f - center.y
        listOf(
            Triple(0.35f, 10f, Color(0x1F96C8FF)),
            Triple(0.6f, 5f, Color(0x26FFC878)),
            Triple(0.85f, 16f, Color(0x14B48CFF)),
        ).forEach { (k, rr, col) ->
            drawCircle(col, rr * d, Offset(center.x + dx * k * 1.4f, center.y + dy * k * 1.4f), blendMode = BlendMode.Plus)
        }
    }

    private fun DrawScope.night(f: Float) {
        for (s in stars) {
            val a = 0.35f + 0.65f * (0.5f + 0.5f * sin(s.ph + t * s.sp))
            drawCircle(Color.White.copy(alpha = a), s.r, Offset(s.x, s.y))
        }
        val m = Offset(w * 0.8f, h * 0.24f)
        drawCircle(
            Brush.radialGradient(0f to Color(0x73C8D7FF), 1f to Color.Transparent, center = m, radius = 70f * d),
            radius = 70f * d, center = m,
        )
        drawCircle(Color(0xFFEEF1FF), 15f * d, m)
        listOf(Triple(-4f, -3f, 3f), Triple(5f, 4f, 2.2f), Triple(1f, 7f, 1.6f)).forEach { (x, y, rr) ->
            drawCircle(Color(0x80B4BEE1), rr * d, Offset(m.x + x * d, m.y + y * d))
        }
        if (shoot == null && rnd.nextFloat() < 0.004f * f) {
            shoot = Offset(r(0f, w * 0.5f), r(0f, h * 0.3f)); shootK = 0f
        }
        shoot?.let { s ->
            shootK += f
            val head = Offset(s.x + shootK * 6f * d, s.y + shootK * 2.4f * d)
            val tail = Offset(head.x - 60f * d, head.y - 24f * d)
            drawLine(
                Brush.linearGradient(0f to Color(0xE6FFFFFF), 1f to Color.Transparent, start = head, end = tail),
                head, tail, strokeWidth = 1.5f * d, cap = StrokeCap.Round,
            )
            if (shootK > 40f) shoot = null
        }
    }

    private fun DrawScope.snow(f: Float) {
        val wind = sin(t / 240f) * 0.6f * d
        for (fl in flakes) {
            fl.y += fl.v * f
            fl.x += (wind * fl.z + sin(t / 60f + fl.ph) * 0.35f * d * fl.z) * f
            if (fl.y > h + 6f) { fl.y = -6f; fl.x = r(0f, w) }
            if (fl.x > w + 6f) fl.x = -6f
            if (fl.x < -6f) fl.x = w + 6f
            val a = 0.35f + fl.z * 0.6f
            if (fl.z > 0.8f) puff(Offset(fl.x, fl.y), fl.r * 2f, a * 0.7f)
            else drawCircle(Color.White.copy(alpha = a), fl.r, Offset(fl.x, fl.y))
        }
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0x59EBF3FF), startY = h * 0.8f, endY = h),
            topLeft = Offset(0f, h * 0.8f), size = Size(w, h * 0.2f),
        )
    }

    private fun DrawScope.rain(f: Float) {
        for (s in streaks) {
            s.y += s.v * f
            s.x -= s.v * 0.18f * f
            if (s.y > h) { s.y = r(-40f, -5f) * d; s.x = r(0f, w * 1.2f) }
            val start = Offset(s.x, s.y)
            val end = Offset(s.x - s.l * 0.18f, s.y + s.l)
            drawLine(
                Brush.linearGradient(
                    0f to Color.Transparent,
                    1f to Color(0xFFC8DCFF).copy(alpha = 0.15f + s.z * 0.45f),
                    start = start, end = end,
                ),
                start, end, strokeWidth = (0.6f + s.z * 1.1f) * d,
            )
        }
        for (i in drops.indices) {
            val dr = drops[i]
            dr.life -= f
            if (dr.slide) {
                dr.v = min(dr.v + 0.03f * d * f, 2.2f * d)
                dr.y += dr.v * f
            }
            val rr = dr.r
            drawOval(Color(0x40141E28), Offset(dr.x - rr, dr.y - rr * 1.1f + rr * 0.25f), Size(rr * 2f, rr * 2.2f))
            drawOval(
                Brush.radialGradient(
                    0f to Color(0xBFFFFFFF),
                    0.35f to Color(0x40D2E1F0),
                    1f to Color(0x0DD2E1F0),
                    center = Offset(dr.x - rr * 0.35f, dr.y - rr * 0.4f),
                    radius = rr * 1.2f,
                ),
                Offset(dr.x - rr, dr.y - rr * 1.1f), Size(rr * 2f, rr * 2.2f),
            )
            if (dr.slide) {
                drawLine(
                    Color(0x1FDCEBFA), Offset(dr.x, dr.y - rr), Offset(dr.x, max(0f, dr.y - 40f * d)),
                    strokeWidth = rr * 0.8f, cap = StrokeCap.Round,
                )
            }
            if (dr.y > h + 10f || dr.life < 0f) drops[i] = drop(anywhere = false)
        }
    }

    private fun DrawScope.storm(f: Float) {
        if (bolt == null && rnd.nextFloat() < 0.008f * f) {
            val pts = ArrayList<Offset>()
            val br = ArrayList<List<Offset>>()
            var x = r(w * 0.2f, w * 0.8f)
            var y = 0f
            pts += Offset(x, y)
            while (y < h * 0.95f) {
                y += r(8f, 18f) * d
                x += r(-14f, 14f) * d
                pts += Offset(x, y)
                if (rnd.nextFloat() < 0.15f) {
                    val b = arrayListOf(Offset(x, y))
                    var bx = x
                    var by = y
                    repeat(5) {
                        by += r(6f, 14f) * d
                        bx += r(-16f, 16f) * d
                        b += Offset(bx, by)
                    }
                    br += b
                }
            }
            bolt = pts; branches = br; boltLife = 1f; flash = 1f
        }
        if (flash > 0f) {
            drawRect(Color(0xFFC8C3FF).copy(alpha = (flash * 0.45f).coerceIn(0f, 1f)))
            flash *= 0.86f.pow(f)
            if (flash < 0.02f) flash = 0f
        }
        bolt?.let { pts ->
            val life = boltLife.coerceIn(0f, 1f)
            line(pts, 6f * d, life * 0.25f)
            line(pts, 2f * d, life)
            branches.forEach { line(it, 1f * d, life * 0.7f) }
            boltLife -= 0.06f * f
            if (boltLife <= 0f) bolt = null
        }
    }

    private fun DrawScope.line(pts: List<Offset>, width: Float, a: Float) {
        if (pts.size < 2) return
        val p = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
        }
        drawPath(p, Color(0xFFE1DCFF).copy(alpha = a.coerceIn(0f, 1f)), style = Stroke(width = width, cap = StrokeCap.Round), blendMode = BlendMode.Plus)
    }
}
