package com.cardash.ui

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardash.CarUi
import com.cardash.confirmedLimit
import com.cardash.HKind
import com.cardash.RoadAlert
import com.cardash.SpeedLevel
import com.cardash.speedLevel
import com.cardash.MusicInfo
import com.cardash.NavInfo
import com.cardash.Sky
import com.cardash.Trip
import com.cardash.Weather
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Button actions passed down to every screen. */
class Act(
    val voice: () -> Unit,
    val call: () -> Unit,
    val settings: () -> Unit,
    val home: () -> Unit,
    val office: () -> Unit,
    val gas: () -> Unit,
    val maps: () -> Unit,
    val music: () -> Unit,
    val go: (dest: String, label: String) -> Unit,
    val media: (String) -> Unit,
    val radio: () -> Unit = {},
)

fun skyIcon(s: Sky): ImageVector = when (s) {
    Sky.SUN -> Icons.Rounded.WbSunny
    Sky.NIGHT -> Icons.Rounded.NightsStay
    Sky.CLOUD -> Icons.Rounded.Cloud
    Sky.RAIN -> Icons.Rounded.Umbrella
    Sky.SNOW -> Icons.Rounded.AcUnit
    Sky.STORM -> Icons.Rounded.FlashOn
}

fun skyTint(s: Sky): Color = when (s) {
    Sky.SUN -> Color(0xFFFFD36B)
    Sky.SNOW -> C.Ice
    Sky.STORM -> C.Warn
    Sky.NIGHT -> Color(0xFFE6E9FF)
    else -> Color(0xFFCFD8E3)
}

fun deg(v: Double) = "${v.roundToInt()}°"

@Composable
fun rememberClock(): Pair<String, String> {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val time = SimpleDateFormat(if (DateFormat.is24HourFormat(ctx)) "H:mm" else "h:mm", Locale.getDefault())
    val date = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
    return time.format(Date(now)) to date.format(Date(now))
}

// ---------------- speed ----------------

fun speedColor(speed: Int, limit: Int?): Color = when (speedLevel(speed, limit)) {
    SpeedLevel.OK -> C.White
    SpeedLevel.OVER -> C.Warn
    SpeedLevel.WAY_OVER -> C.Danger
}

/** Québec-style white "MAXIMUM" sign. Grey with "?" when it's only an estimate. */
@Composable
fun LimitSign(limit: Int, height: Dp, estimated: Boolean = false) {
    val bg = if (estimated) Color(0xFF9AA3AD) else Color.White
    val ink = if (estimated) Color(0xFF2A2F36) else Color.Black
    Column(
        Modifier
            .height(height)
            .clip(RoundedCornerShape(height / 9))
            .background(bg)
            .border(2.dp, ink, RoundedCornerShape(height / 9))
            .padding(horizontal = height / 9, vertical = height / 14),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        T(if (estimated) "ESTIMATE" else "MAXIMUM", (height.value / 7.5f).sp, color = ink, weight = FontWeight.Medium)
        T(if (estimated) "$limit?" else "$limit", (height.value / 2.2f).sp, color = ink, weight = FontWeight.Medium, lineHeight = (height.value / 2.1f).sp)
    }
}

/** Speed tile for Drive mode: number changes colour, limit sign beside it. */
@Composable
fun SpeedStat(ui: CarUi, modifier: Modifier) {
    Panel(modifier, radius = 20.dp, pad = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("${ui.speedKmh}", 40.sp, color = speedColor(ui.speedKmh, ui.confirmedLimit), weight = FontWeight.Medium, lineHeight = 42.sp)
                T("km/h", 14.sp, color = C.Muted)
            }
            ui.speedLimit?.let { LimitSign(it, 58.dp, ui.limitEstimated) }
        }
    }
}

/** Drive mode centrepiece: huge speed, limit sign, then time and temperature. */
@Composable
fun BigSpeed(ui: CarUi, modifier: Modifier, footer: String? = null) {
    val (time, date) = rememberClock()
    val w = ui.weather
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CompassGauge(ui, Modifier.weight(1f, fill = false).fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        T(
            footer ?: listOfNotNull(time, date, w?.let { deg(it.tempC) }).joinToString("  ·  "),
            if (footer != null) 22.sp else 19.sp,
            color = if (footer != null) C.White else Color(0xCCFFFFFF),
            weight = if (footer != null) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

// ---------------- header ----------------

/** Clock, date and a small temperature. No weather card. */
@Composable
fun Header(ui: CarUi, onSettings: () -> Unit) {
    val w = ui.weather
    val (time, date) = rememberClock()
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(time, 44.sp, weight = FontWeight.Medium, lineHeight = 46.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(date, 15.sp, color = Color(0xCCFFFFFF))
                if (w != null) {
                    val s = Weather.sky(w.code, w.isDay)
                    Spacer(Modifier.width(10.dp))
                    Icon(skyIcon(s), null, tint = Color(0xCCFFFFFF), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    T(deg(w.tempC), 15.sp, color = Color(0xCCFFFFFF))
                }
            }
        }
        if (ui.showSpeed) {
            Column(horizontalAlignment = Alignment.End) {
                T("${ui.speedKmh}", 44.sp, color = speedColor(ui.speedKmh, ui.confirmedLimit), weight = FontWeight.Medium, lineHeight = 46.sp)
                T("km/h", 14.sp, color = Color(0xCCFFFFFF))
            }
            ui.speedLimit?.let {
                Spacer(Modifier.width(10.dp))
                LimitSign(it, 56.dp, ui.limitEstimated)
            }
            Spacer(Modifier.width(12.dp))
        }
        Centered(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color(0x26FFFFFF))
                .clickable(onClick = onSettings)
        ) {
            Icon(Icons.Rounded.Settings, "Settings", tint = C.White, modifier = Modifier.size(22.dp))
        }
    }
}

// ---------------- road alerts ----------------

@Composable
fun HazardBanner(a: RoadAlert) {
    val icon = when (a.kind) {
        HKind.CAMERA, HKind.REDLIGHT, HKind.MOBILE -> Icons.Rounded.PhotoCamera
        HKind.CLOSED -> Icons.Rounded.Block
        else -> Icons.Rounded.Construction
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(C.Warn)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = C.WarnInk, modifier = Modifier.size(34.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            T(a.title, 20.sp, color = C.WarnInk, weight = FontWeight.Medium)
            if (a.sub.isNotBlank()) T(a.sub, 14.sp, color = C.WarnInk)
        }
        Spacer(Modifier.width(10.dp))
        T(if (a.meters >= 1000) "%.1f km".format(a.meters / 1000f) else "${(a.meters / 10) * 10} m", 22.sp, color = C.WarnInk, weight = FontWeight.Medium)
    }
}

// ---------------- navigation ----------------

@Composable
fun TurnArrow(nav: NavInfo, size: Dp) {
    val bmp = nav.arrow
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "Next turn",
            colorFilter = ColorFilter.tint(C.White),
            modifier = Modifier.size(size),
        )
    } else {
        Icon(Icons.Rounded.Navigation, "Next turn", tint = C.White, modifier = Modifier.size(size))
    }
}

@Composable
fun TurnCard(nav: NavInfo, big: Boolean, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), color = C.Accent, radius = 24.dp, pad = if (big) 18.dp else 14.dp, onClick = onClick) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TurnArrow(nav, if (big) 72.dp else 48.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    val dist = nav.distance
                    if (dist != null) {
                        T(dist, if (big) 50.sp else 32.sp, weight = FontWeight.Medium, lineHeight = if (big) 52.sp else 34.sp)
                    } else {
                        T(nav.instruction.ifBlank { "Navigating" }, if (big) 26.sp else 20.sp, weight = FontWeight.Medium, maxLines = 2)
                    }
                }
            }
            if (nav.distance != null && nav.instruction.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                T(nav.instruction, if (big) 23.sp else 18.sp, weight = FontWeight.Medium, maxLines = 2)
            }
            if (nav.detail.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                T(nav.detail, if (big) 15.sp else 14.sp, color = C.AccentSoft, maxLines = 2)
            }
        }
    }
}

@Composable
fun BigStat(value: String, label: String, modifier: Modifier, color: Color = C.White, valueSize: Int = 40) {
    Panel(modifier, radius = 20.dp, pad = 14.dp) {
        Column {
            T(value, valueSize.sp, color = color, weight = FontWeight.Medium, lineHeight = (valueSize + 2).sp)
            T(label, 14.sp, color = C.Muted)
        }
    }
}

// ---------------- music ----------------

@Composable
fun rememberPositionMs(m: MusicInfo): Long {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(m.playing, m.title) {
        while (m.playing) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val pos = if (m.playing && m.positionUpdatedAt > 0) {
        m.positionMs + ((now - m.positionUpdatedAt) * m.speed).toLong()
    } else m.positionMs
    return if (m.durationMs > 0) pos.coerceIn(0, m.durationMs) else pos.coerceAtLeast(0)
}

fun mmss(ms: Long): String {
    val s = (ms / 1000).toInt()
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

@Composable
fun Waveform(
    progress: Float,
    playing: Boolean,
    seed: Int,
    modifier: Modifier,
    active: Color = C.Accent,
    idle: Color = Color(0xFF2A313B),
) {
    val bars = remember(seed) {
        val r = java.util.Random(seed.toLong())
        List(44) { (0.25f + abs(sin(it * 1.7f)) * 0.55f + r.nextFloat() * 0.2f).coerceAtMost(1f) }
    }
    val tr = rememberInfiniteTransition(label = "wave")
    val phase by tr.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
        label = "phase",
    )
    Canvas(modifier) {
        val n = bars.size
        val gap = 2.dp.toPx()
        val bw = (size.width - gap * (n - 1)) / n
        bars.forEachIndexed { i, b ->
            val wob = if (playing) 0.6f + 0.4f * ((sin(phase + i * 0.9f) + 1f) / 2f) else 0.6f
            val bh = size.height * b * wob
            drawRoundRect(
                color = if (i.toFloat() / n < progress) active else idle,
                topLeft = Offset(i * (bw + gap), size.height - bh),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(bw / 2, bw / 2),
            )
        }
    }
}

@Composable
fun AlbumArt(m: MusicInfo, size: Dp) {
    val art = m.art
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size / 4.5f))
            .background(C.Accent),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Image(art.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        } else {
            Icon(if (m.app == "Radio") Icons.Rounded.Radio else Icons.Rounded.MusicNote, null, tint = C.White, modifier = Modifier.size(size / 2))
        }
    }
}

@Composable
private fun RowScope.CtlButton(icon: ImageVector, desc: String, primary: Boolean, weight: Float, height: Dp, other: Color = C.Card2, onClick: () -> Unit) {
    Centered(
        Modifier
            .weight(weight)
            .height(height)
            .clip(RoundedCornerShape(16.dp))
            .background(if (primary) C.Accent else other)
            .clickable(onClick = onClick)
    ) {
        Icon(icon, desc, tint = C.White, modifier = Modifier.size(if (primary) 32.dp else 28.dp))
    }
}

/**
 * Swipe left = next, right = previous (song or radio station).
 * Only a clear sideways swipe counts; taps on the buttons still work.
 */
@Composable
fun Modifier.swipeToSkip(onNext: () -> Unit, onPrev: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val offset = remember { Animatable(0f) }
    val threshold = with(LocalDensity.current) { 90.dp.toPx() }
    val next by rememberUpdatedState(onNext)
    val prev by rememberUpdatedState(onPrev)
    return this
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    val v = offset.value
                    val w = size.width.toFloat()
                    scope.launch {
                        if (abs(v) > threshold) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (v < 0) next() else prev()
                            offset.animateTo(if (v < 0) -w else w, tween(140))
                            offset.snapTo(if (v < 0) w * 0.6f else -w * 0.6f)
                            offset.animateTo(0f, tween(240))
                        } else {
                            offset.animateTo(0f, spring())
                        }
                    }
                },
                onDragCancel = { scope.launch { offset.animateTo(0f, spring()) } },
                onHorizontalDrag = { change, drag ->
                    change.consume()
                    scope.launch { offset.snapTo(offset.value + drag) }
                },
            )
        }
        .graphicsLayer {
            translationX = offset.value
            alpha = 1f - (abs(offset.value) / (threshold * 5f)).coerceIn(0f, 0.6f)
        }
}

/** YouTube Music ↔ Radio switch. */
@Composable
fun SourcePills(m: MusicInfo, act: Act) {
    val radio = m.app == "Radio"
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("YouTube Music" to !radio, "Radio" to radio).forEach { (label, on) ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) Color(0x40FFFFFF) else Color(0x14FFFFFF))
                    .clickable {
                        if (label == "Radio") act.radio() else {
                            com.cardash.Radio.stop()
                            act.music()
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) { T(label, 13.sp, weight = if (on) FontWeight.Medium else FontWeight.Normal, color = if (on) Color.White else Color(0xCCFFFFFF)) }
        }
    }
}

/** Live radio: no end time, show LIVE instead. */
fun isLive(m: MusicInfo) = m.available && (m.app == "Radio" || m.durationMs <= 0)

/** Design B: waveform + three big buttons. */
@Composable
fun MusicCard(m: MusicInfo, large: Boolean, act: Act, bg: Color = C.Card, other: Color = C.Card2) {
    val cover = m.art
    Panel(
        Modifier.fillMaxWidth().swipeToSkip({ act.media("next") }, { act.media("prev") }),
        color = bg, radius = 22.dp, pad = if (large) 16.dp else 14.dp,
        backdrop = if (cover != null) ({ BlurredCover(cover, Modifier.matchParentSize(), darken = 0.45f) }) else null,
    ) {
        Column {
            SourcePills(m, act)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArt(m, if (large) 64.dp else 52.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    T(m.title.ifBlank { if (m.available) "Playing" else "Nothing playing" }, if (large) 20.sp else 17.sp, weight = FontWeight.Medium)
                    val sub = listOf(m.artist, m.app).filter { it.isNotBlank() }.joinToString(" · ")
                    T(sub.ifBlank { "Tap Music to open YouTube Music" }, if (large) 15.sp else 14.sp, color = C.Muted)
                }
            }
            if (m.available) {
                val pos = rememberPositionMs(m)
                val live = isLive(m)
                val prog = if (live) (if (m.playing) 1f else 0f) else if (m.durationMs > 0) pos.toFloat() / m.durationMs else 0f
                Spacer(Modifier.height(12.dp))
                Waveform(prog, m.playing, m.title.hashCode(), Modifier.fillMaxWidth().height(if (large) 42.dp else 34.dp))
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (live) T("● LIVE", 12.sp, color = Color(0xFFFF6B6B), weight = FontWeight.Medium)
                    else T(mmss(pos), 12.sp, color = C.Muted)
                    T(if (!live && m.durationMs > 0) mmss(m.durationMs) else "", 12.sp, color = C.Muted)
                }
                Spacer(Modifier.height(10.dp))
                val h = if (large) 62.dp else 54.dp
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CtlButton(Icons.Rounded.SkipPrevious, "Previous", false, 1f, h, other) { act.media("prev") }
                    CtlButton(if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", true, 1.4f, h, other) { act.media("toggle") }
                    CtlButton(Icons.Rounded.SkipNext, "Next", false, 1f, h, other) { act.media("next") }
                }
            } else {
                Spacer(Modifier.height(12.dp))
                Row {
                    CtlButton(Icons.Rounded.PlayArrow, "Open YouTube Music", true, 1f, if (large) 62.dp else 54.dp, other, act.music)
                }
            }
        }
    }
}

/** One-row player for Drive mode while navigating. */
@Composable
fun CompactMusic(m: MusicInfo, act: Act, bg: Color = C.Card) {
    val cover = m.art
    Panel(
        Modifier.fillMaxWidth().swipeToSkip({ act.media("next") }, { act.media("prev") }),
        color = bg, radius = 20.dp, pad = 10.dp,
        backdrop = if (cover != null) ({ BlurredCover(cover, Modifier.matchParentSize(), darken = 0.5f) }) else null,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(m, 48.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                T(m.title.ifBlank { if (m.available) "Playing" else "Nothing playing" }, 16.sp, weight = FontWeight.Medium)
                T(m.artist.ifBlank { m.app }, 13.sp, color = Color(0xCCFFFFFF))
                if (m.available && m.durationMs > 0) {
                    val pos = rememberPositionMs(m)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
                        Box(Modifier.fillMaxWidth(pos.toFloat() / m.durationMs).fillMaxHeight().background(C.White))
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Centered(
                Modifier.size(56.dp).clip(CircleShape).background(C.White)
                    .clickable { if (m.available) act.media("toggle") else act.music() }
            ) {
                Icon(if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", tint = Color.Black, modifier = Modifier.size(30.dp))
            }
            Centered(Modifier.size(52.dp).clip(CircleShape).clickable { act.media("next") }) {
                Icon(Icons.Rounded.SkipNext, "Next", tint = C.White, modifier = Modifier.size(32.dp))
            }
        }
    }
}

// ---------------- places & buttons ----------------

@Composable
fun WhereToCard(recent: List<Trip>, act: Act) {
    Panel(Modifier.fillMaxWidth(), radius = 22.dp, pad = 12.dp) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(C.Accent)
                    .clickable(onClick = act.voice)
                    .padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = C.White, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                T("Where to?", 19.sp, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.Mic, "Speak", tint = C.White, modifier = Modifier.size(24.dp))
            }
            recent.forEach { trip ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { act.go(trip.dest, trip.label) }
                        .padding(horizontal = 6.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.History, null, tint = C.Muted, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        T(trip.label, 16.sp)
                        if (trip.label != trip.dest) T(trip.dest, 13.sp, color = C.Muted)
                    }
                }
            }
        }
    }
}

@Composable
fun SuggestionCard(trip: Trip, act: Act) {
    Panel(Modifier.fillMaxWidth(), color = Color(0xFF0B2A66), radius = 20.dp, pad = 12.dp, onClick = { act.go(trip.dest, trip.label) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (trip.label.equals("Home", true)) Icons.Rounded.Home else Icons.Rounded.Business,
                null, tint = Color(0xFF9CC0FF), modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T("Heading to ${trip.label}?", 18.sp, weight = FontWeight.Medium)
                T("Tap to start navigation", 14.sp, color = Color(0xFF9CC0FF))
            }
            Box(
                Modifier.clip(RoundedCornerShape(14.dp)).background(C.Accent).padding(horizontal = 18.dp, vertical = 12.dp)
            ) { T("Go", 17.sp, weight = FontWeight.Medium) }
        }
    }
}

@Composable
fun SetupCard(missing: Int, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), color = C.Warn, radius = 18.dp, pad = 14.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, null, tint = C.WarnInk, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T("Finish setup", 17.sp, color = C.WarnInk, weight = FontWeight.Medium)
                T("$missing permission${if (missing > 1) "s" else ""} needed for turns, music and speed", 14.sp, color = C.WarnInk, maxLines = 2)
            }
        }
    }
}

@Composable
private fun RowScope.Tile(icon: ImageVector, label: String?, tint: Color, bg: Color, height: Dp, onClick: () -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .height(height)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(28.dp))
        if (label != null) {
            Spacer(Modifier.height(4.dp))
            T(label, 14.sp, weight = FontWeight.Medium)
        }
    }
}

@Composable
fun ShortcutGrid(act: Act) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(Icons.Rounded.Map, "Maps", C.White, C.Accent, 76.dp, act.maps)
            Tile(Icons.Rounded.MusicNote, "Music", C.AccentIcon, C.Card2, 76.dp, act.music)
            Tile(Icons.Rounded.Phone, "Call", C.AccentIcon, C.Card2, 76.dp, act.call)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(Icons.Rounded.Home, "Home", C.AccentIcon, C.Card2, 76.dp, act.home)
            Tile(Icons.Rounded.Business, "Office", C.AccentIcon, C.Card2, 76.dp, act.office)
            Tile(Icons.Rounded.LocalGasStation, "Gas", C.AccentIcon, C.Card2, 76.dp, act.gas)
        }
    }
}

/** Four big icon buttons for Drive mode. */
@Composable
fun DriveButtons(act: Act, last: Pair<ImageVector, () -> Unit>, bg: Color = C.Card2) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile(Icons.Rounded.Map, null, C.White, bg, 66.dp, act.maps)
        Tile(Icons.Rounded.Phone, null, C.White, bg, 66.dp, act.call)
        Tile(Icons.Rounded.Mic, null, C.White, bg, 66.dp, act.voice)
        Tile(last.first, null, C.White, bg, 66.dp, last.second)
    }
}
