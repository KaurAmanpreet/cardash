package com.cardash.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.cardash.CarUi
import com.cardash.SpeedLevel
import com.cardash.confirmedLimit
import com.cardash.speedLevel
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val DIRS = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

fun headingLabel(h: Float?): String {
    if (h == null) return "—"
    val d = ((h % 360f) + 360f) % 360f
    return "${DIRS[((d / 45f).roundToInt()) % 8]} · ${d.roundToInt()}°"
}

/**
 * Design A + D: outer compass ring that turns with your direction (pointer fixed on top),
 * inner arc that fills with speed — green, orange (>5% over) or red (>10 km/h over).
 */
@Composable
fun CompassGauge(ui: CarUi, modifier: Modifier = Modifier) {
    // Turn the shortest way round (359° → 1° is +2°, not -358°).
    var unwrapped by remember { mutableFloatStateOf(ui.heading ?: 0f) }
    var last by remember { mutableFloatStateOf(ui.heading ?: 0f) }
    ui.heading?.let { h ->
        if (h != last) {
            var delta = (h - last) % 360f
            if (delta > 180f) delta -= 360f
            if (delta < -180f) delta += 360f
            unwrapped += delta
            last = h
        }
    }
    val ringAngle by animateFloatAsState(-unwrapped, tween(900), label = "ring")

    val level = speedLevel(ui.speedKmh, ui.confirmedLimit)
    val arcColor by animateColorAsState(
        when (level) {
            SpeedLevel.OK -> C.Mint
            SpeedLevel.OVER -> C.Warn
            SpeedLevel.WAY_OVER -> C.Danger
        },
        tween(400), label = "arcColor",
    )
    val sweep by animateFloatAsState(270f * (ui.speedKmh / 140f).coerceIn(0f, 1f), tween(600), label = "sweep")
    val measurer = rememberTextMeasurer()

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val dim = min(maxWidth, maxHeight)
        val density = LocalDensity.current
        Box(Modifier.size(dim), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height / 2)
                val r = size.minDimension / 2
                val outer = r * 0.95f

                // faint outer circle
                drawCircle(Color(0x1AFFFFFF), outer, c, style = Stroke(r * 0.012f))

                // rotating compass ring
                rotate(ringAngle, c) {
                    for (d in 0 until 360 step 10) {
                        val big = d % 90 == 0
                        val mid = d % 30 == 0
                        val inner = outer - r * (if (big) 0.1f else if (mid) 0.065f else 0.04f)
                        val a = Math.toRadians((d - 90).toDouble())
                        drawLine(
                            if (big) Color.White else Color(0x66FFFFFF),
                            Offset(c.x + outer * cos(a).toFloat(), c.y + outer * sin(a).toFloat()),
                            Offset(c.x + inner * cos(a).toFloat(), c.y + inner * sin(a).toFloat()),
                            strokeWidth = r * (if (big) 0.024f else 0.011f),
                            cap = StrokeCap.Round,
                        )
                    }
                    val letterR = outer - r * 0.2f
                    val fs = with(density) { (r * 0.13f).toSp() }
                    listOf("N" to 0, "E" to 90, "S" to 180, "W" to 270).forEach { (l, d) ->
                        val a = Math.toRadians((d - 90).toDouble())
                        val p = Offset(c.x + letterR * cos(a).toFloat(), c.y + letterR * sin(a).toFloat())
                        val layout = measurer.measure(
                            l,
                            TextStyle(color = if (l == "N") Color(0xFFFF5A5A) else Color.White, fontSize = fs, fontWeight = FontWeight.Medium),
                        )
                        rotate(d.toFloat(), p) {
                            drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
                        }
                    }
                }

                // fixed pointer at the top
                val tip = Path().apply {
                    moveTo(c.x, c.y - r)
                    lineTo(c.x - r * 0.065f, c.y - r + r * 0.13f)
                    lineTo(c.x + r * 0.065f, c.y - r + r * 0.13f)
                    close()
                }
                drawPath(tip, C.Accent)

                // speed arc (bottom-left → bottom-right, 270°)
                val ar = r * 0.6f
                val sw = r * 0.08f
                val tl = Offset(c.x - ar, c.y - ar)
                val sz = Size(ar * 2, ar * 2)
                drawArc(Color(0x1AFFFFFF), 135f, 270f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
                if (sweep > 0.5f) {
                    drawArc(arcColor, 135f, sweep, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
                }
            }

            // centre: direction, speed, limit sign
            val big = with(density) { (dim.toPx() * 0.2f).toSp() }
            val small = with(density) { (dim.toPx() * 0.05f).toSp() }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                T(headingLabel(ui.heading), small, color = Color(0xCCFFFFFF), weight = FontWeight.Medium)
                T(
                    "${ui.speedKmh}", big,
                    color = if (level == SpeedLevel.OK) Color.White else arcColor,
                    weight = FontWeight.Medium, lineHeight = big,
                )
                T("km/h", small, color = Color(0xCCFFFFFF))
                ui.speedLimit?.let {
                    Spacer(Modifier.height(dim * 0.02f))
                    LimitSign(it, dim * 0.17f, ui.limitEstimated)
                }
            }
        }
    }
}
