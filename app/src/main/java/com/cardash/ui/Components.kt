package com.cardash.ui

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Business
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
import com.cardash.MusicInfo
import com.cardash.NavInfo
import com.cardash.RouteWeather
import com.cardash.Sky
import com.cardash.Trip
import com.cardash.Weather
import com.cardash.WeatherPoint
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

// ---------------- weather ----------------

@Composable
fun WeatherHero(ui: CarUi, onSettings: () -> Unit) {
    val w = ui.weather
    val sky = if (w != null) Weather.sky(w.code, w.isDay) else Sky.CLOUD
    val (time, date) = rememberClock()
    Box(
        Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(26.dp))
    ) {
        SkyAnimation(sky, animate = !ui.driving, modifier = Modifier.matchParentSize())
        Column(Modifier.matchParentSize().padding(18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    T(time, 42.sp, weight = FontWeight.Medium, shadow = true)
                    T(date, 15.sp, color = Color(0xFFE6EEF7), shadow = true)
                }
                Centered(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0x33000000))
                        .clickable(onClick = onSettings)
                ) {
                    Icon(Icons.Rounded.Settings, "Settings", tint = C.White, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    T(if (w != null) deg(w.tempC) else "--°", 48.sp, shadow = true)
                    T(
                        if (w != null) "${Weather.label(w.code)} · feels ${deg(w.feelsC)}" else "Getting weather…",
                        15.sp, color = Color(0xFFE6EEF7), shadow = true,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    T("${ui.speedKmh}", 38.sp, color = C.Mint, weight = FontWeight.Medium, shadow = true)
                    T("km/h", 14.sp, color = Color(0xFFE6EEF7), shadow = true)
                }
            }
        }
    }
    val alert = w?.roadAlert
    val heads = w?.headsUp
    if (alert != null) AlertPill(alert) else if (heads != null) InfoPill(heads, sky)
}

@Composable
fun AlertPill(text: String, big: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(C.Warn)
            .padding(horizontal = 14.dp, vertical = if (big) 12.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Warning, null, tint = C.WarnInk, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        T(text, if (big) 17.sp else 15.sp, color = C.WarnInk, weight = FontWeight.Medium)
    }
}

@Composable
fun InfoPill(text: String, sky: Sky) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(C.Card)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(skyIcon(sky), null, tint = skyTint(sky), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        T(text, 15.sp)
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
fun RouteWeatherCard(route: RouteWeather) {
    Panel(Modifier.fillMaxWidth(), color = C.AccentDeep, radius = 20.dp) {
        Column {
            T("Weather on your route", 14.sp, color = Color(0xFFA9C4F5))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                RoutePoint(route.now, "Now", false)
                RoutePoint(route.mid, "Midway", false)
                RoutePoint(route.arrival, "Arrival", route.alert != null)
            }
            route.alert?.let {
                Spacer(Modifier.height(10.dp))
                AlertPill(it)
            }
        }
    }
}

@Composable
private fun RoutePoint(p: WeatherPoint?, label: String, warn: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val s = if (p != null) Weather.sky(p.code, true) else Sky.CLOUD
        Centered(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (warn) C.Warn else Color(0xFF0E3478))
        ) {
            Icon(skyIcon(s), null, tint = if (warn) C.WarnInk else skyTint(s), modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(4.dp))
        T(if (p != null) deg(p.tempC) else "--", 17.sp, weight = FontWeight.Medium)
        T(label, 13.sp, color = Color(0xFFA9C4F5))
    }
}

/** One line for Drive mode: "-2° snow at arrival". */
@Composable
fun WeatherLine(ui: CarUi) {
    val route = ui.route
    val arrival = route?.arrival
    val w = ui.weather
    val (icon, tint, main, rest) = when {
        arrival != null -> {
            val s = Weather.sky(arrival.code, true)
            val warn = route?.alert != null
            Quad(skyIcon(s), if (warn) C.Warn else skyTint(s), "${deg(arrival.tempC)} ${Weather.shortWord(arrival.code)}", "at arrival")
        }
        w != null -> {
            val s = Weather.sky(w.code, w.isDay)
            val note = w.roadAlert ?: w.headsUp ?: Weather.label(w.code).lowercase()
            Quad(skyIcon(s), if (w.roadAlert != null) C.Warn else skyTint(s), deg(w.tempC), note)
        }
        else -> return
    }
    Panel(Modifier.fillMaxWidth(), radius = 16.dp, pad = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            T(main, 18.sp, weight = FontWeight.Medium)
            Spacer(Modifier.width(8.dp))
            T(rest, 16.sp, color = C.Muted)
        }
    }
}

private data class Quad(val a: ImageVector, val b: Color, val c: String, val d: String)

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
fun Waveform(progress: Float, playing: Boolean, seed: Int, modifier: Modifier) {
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
                color = if (i.toFloat() / n < progress) C.Accent else Color(0xFF2A313B),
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
            Icon(Icons.Rounded.MusicNote, null, tint = C.White, modifier = Modifier.size(size / 2))
        }
    }
}

@Composable
private fun RowScope.CtlButton(icon: ImageVector, desc: String, primary: Boolean, weight: Float, height: Dp, onClick: () -> Unit) {
    Centered(
        Modifier
            .weight(weight)
            .height(height)
            .clip(RoundedCornerShape(16.dp))
            .background(if (primary) C.Accent else C.Card2)
            .clickable(onClick = onClick)
    ) {
        Icon(icon, desc, tint = C.White, modifier = Modifier.size(if (primary) 32.dp else 28.dp))
    }
}

/** Design B: waveform + three big buttons. */
@Composable
fun MusicCard(m: MusicInfo, large: Boolean, act: Act) {
    Panel(Modifier.fillMaxWidth(), radius = 22.dp, pad = if (large) 16.dp else 14.dp) {
        Column {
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
                val prog = if (m.durationMs > 0) pos.toFloat() / m.durationMs else 0f
                Spacer(Modifier.height(12.dp))
                Waveform(prog, m.playing, m.title.hashCode(), Modifier.fillMaxWidth().height(if (large) 42.dp else 34.dp))
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    T(mmss(pos), 12.sp, color = C.Muted)
                    T(if (m.durationMs > 0) mmss(m.durationMs) else "", 12.sp, color = C.Muted)
                }
                Spacer(Modifier.height(10.dp))
                val h = if (large) 62.dp else 54.dp
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CtlButton(Icons.Rounded.SkipPrevious, "Previous", false, 1f, h) { act.media("prev") }
                    CtlButton(if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", true, 1.4f, h) { act.media("toggle") }
                    CtlButton(Icons.Rounded.SkipNext, "Next", false, 1f, h) { act.media("next") }
                }
            } else {
                Spacer(Modifier.height(12.dp))
                Row {
                    CtlButton(Icons.Rounded.PlayArrow, "Open YouTube Music", true, 1f, if (large) 62.dp else 54.dp, act.music)
                }
            }
        }
    }
}

/** One-row player for Drive mode while navigating. */
@Composable
fun CompactMusic(m: MusicInfo, act: Act) {
    Panel(Modifier.fillMaxWidth(), radius = 20.dp, pad = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(m, 48.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                T(m.title.ifBlank { if (m.available) "Playing" else "Nothing playing" }, 16.sp, weight = FontWeight.Medium)
                T(m.artist.ifBlank { m.app }, 13.sp, color = C.Muted)
                if (m.available && m.durationMs > 0) {
                    val pos = rememberPositionMs(m)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(C.Line)) {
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
fun DriveButtons(act: Act, last: Pair<ImageVector, () -> Unit>) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile(Icons.Rounded.Map, null, C.AccentIcon, C.Card2, 66.dp, act.maps)
        Tile(Icons.Rounded.Phone, null, C.White, C.Card2, 66.dp, act.call)
        Tile(Icons.Rounded.Mic, null, C.White, C.Card2, 66.dp, act.voice)
        Tile(last.first, null, C.AccentIcon, C.Card2, 66.dp, last.second)
    }
}
