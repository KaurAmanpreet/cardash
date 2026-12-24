package com.cardash.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.min
import androidx.palette.graphics.Palette
import com.cardash.CarUi
import com.cardash.MusicInfo
import com.cardash.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

val Glass = Color(0x1FFFFFFF)
private val Soft = Color(0xCCFFFFFF)

/** Background + card colour taken from the album cover; time-of-day colour when nothing plays. */
@Composable
fun rememberGlow(art: Bitmap?, dim: Boolean = false): Pair<Color, Color> {
    val (b, c) = rememberGlowRaw(art)
    if (!dim) return b to c
    return lerp(Color.Black, b, 0.55f) to lerp(Color.Black, c, 0.75f)
}

/** Animated version used by every screen. */
@Composable
fun glowColors(art: Bitmap?, dim: Boolean): Pair<Color, Color> {
    val (bgT, cardT) = rememberGlow(art, dim)
    val bg by animateColorAsState(bgT, tween(900), label = "bg")
    val card by animateColorAsState(cardT, tween(900), label = "card")
    return bg to card
}

@Composable
private fun rememberGlowRaw(art: Bitmap?): Pair<Color, Color> {
    val fallback = remember(art == null) { timeOfDay() }
    val glow by produceState(initialValue = fallback, art) {
        value = if (art == null) timeOfDay() else withContext(Dispatchers.Default) {
            try {
                val p = Palette.from(art).maximumColorCount(16).generate()
                val base = Color(p.getDarkVibrantColor(p.getDominantColor(0xFF203050.toInt())))
                val pop = Color(p.getVibrantColor(p.getMutedColor(p.getDominantColor(0xFF2A4A80.toInt()))))
                fromSeed(base, pop)
            } catch (e: Exception) {
                timeOfDay()
            }
        }
    }
    return glow
}

private fun fromSeed(base: Color, pop: Color): Pair<Color, Color> {
    var bg = lerp(Color.Black, base, 0.55f)
    while (bg.luminance() > 0.08f) bg = lerp(Color.Black, bg, 0.8f)
    var card = lerp(Color.Black, pop, 0.7f)
    while (card.luminance() > 0.16f) card = lerp(Color.Black, card, 0.85f)
    return bg to card
}

/** Sunrise orange, day blue, sunset purple, night navy. */
private fun timeOfDay(): Pair<Color, Color> {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val seed = when (h) {
        in 5..7 -> Color(0xFFE8743B)
        in 8..15 -> Color(0xFF0B5CC8)
        in 16..18 -> Color(0xFF7A3C9E)
        else -> Color(0xFF1A2A7A)
    }
    return fromSeed(seed, seed)
}

/** The album cover, blurred and darkened, filling whatever it is placed in. */
@Composable
fun BlurredCover(art: Bitmap, modifier: Modifier, darken: Float = 0.5f, blurDp: Int = 30) {
    Box(modifier) {
        Image(
            art.asImageBitmap(), null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer(scaleX = 1.35f, scaleY = 1.35f)
                .blur(blurDp.dp, BlurredEdgeTreatment.Rectangle),
        )
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = darken)))
    }
}

/** Parked screen: blurred cover fills the whole screen (glow colour when nothing plays). */
@Composable
fun ParkGlowScreen(ui: CarUi, missing: Int, resume: Int, act: Act) {
    val ctx = LocalContext.current
    val recent = remember(resume) { Prefs.recent(ctx, 2) }
    val suggestion = remember(resume) { Prefs.suggestion(ctx) }
    val (bg, card) = glowColors(ui.music.art, dim = false)

    val art = ui.music.art
    Box(Modifier.fillMaxSize().background(bg)) {
    if (art != null) BlurredCover(art, Modifier.matchParentSize(), darken = 0.5f, blurDp = 40)
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Header(ui, act.settings)
        if (missing > 0) SetupCard(missing, act.settings)
        if (ui.nav.active) TurnCard(ui.nav, big = false, onClick = act.maps)
        else if (suggestion != null) SuggestionCard(suggestion, act)

        HeroMusic(ui.music, if (art != null) Color.Transparent else card, act, Modifier.weight(1f).fillMaxWidth())

        // Where to + recent places
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Glass)
                .clickable(onClick = act.voice)
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = Color.White, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            T("Where to?", 19.sp, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.Mic, "Speak", tint = Color.White, modifier = Modifier.size(24.dp))
        }
        if (recent.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.forEach { trip ->
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Glass)
                            .clickable { act.go(trip.dest, trip.label) }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.History, null, tint = Soft, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        T(trip.label.take(28), 15.sp)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTile(Icons.Rounded.Map, "Maps", act.maps)
            GlassTile(Icons.Rounded.Phone, "Call", act.call)
            GlassTile(Icons.Rounded.LocalGasStation, "Gas", act.gas)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTile(Icons.Rounded.Home, "Home", act.home)
            GlassTile(Icons.Rounded.Business, "Office", act.office)
            GlassTile(Icons.Rounded.Radio, "Radio", act.radio)
        }
    }
    }
}

@Composable
private fun RowScope.GlassTile(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .height(66.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Glass)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(3.dp))
        T(label, 14.sp, weight = FontWeight.Medium)
    }
}

@Composable
private fun HeroMusic(m: MusicInfo, card: Color, act: Act, modifier: Modifier) {
    BoxWithConstraints(
        modifier
            .swipeToSkip({ act.media("next") }, { act.media("prev") })
            .clip(RoundedCornerShape(26.dp))
            .background(card)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Buttons and text keep their size; only the cover shrinks to fit.
        val room = maxHeight - (if (m.available) 300.dp else 250.dp)
        val art = min(room, 200.dp)
        val showArt = art >= 56.dp
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            SourcePills(m, act)
            Spacer(Modifier.height(12.dp))
            if (showArt) {
                BigArt(m.art, art, m.app == "Radio")
                Spacer(Modifier.height(12.dp))
            }
            T(m.title.ifBlank { if (m.available) "Playing" else "Nothing playing" }, 22.sp, weight = FontWeight.Medium)
            T(
                listOf(m.artist, m.app).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Tap play to open YouTube Music" },
                15.sp, color = Soft,
            )
            if (m.available) {
                val pos = rememberPositionMs(m)
                val live = isLive(m)
                val prog = if (live) (if (m.playing) 1f else 0f) else if (m.durationMs > 0) pos.toFloat() / m.durationMs else 0f
                Spacer(Modifier.height(10.dp))
                Waveform(
                    prog, m.playing, m.title.hashCode(),
                    Modifier.fillMaxWidth().height(30.dp),
                    active = Color.White, idle = Color(0x40FFFFFF),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (live) T("● LIVE", 12.sp, color = Color(0xFFFF6B6B), weight = FontWeight.Medium)
                    else T(mmss(pos), 12.sp, color = Soft)
                    T(if (!live && m.durationMs > 0) mmss(m.durationMs) else "", 12.sp, color = Soft)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                RoundIcon(Icons.Rounded.SkipPrevious, "Previous", 56.dp, Glass, Color.White) { act.media("prev") }
                RoundIcon(
                    if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause",
                    76.dp, Color.White, if (card == Color.Transparent) Color(0xFF1B1F27) else card,
                ) { if (m.available) act.media("toggle") else act.music() }
                RoundIcon(Icons.Rounded.SkipNext, "Next", 56.dp, Glass, Color.White) { act.media("next") }
            }
        }
    }
}

@Composable
private fun BigArt(art: Bitmap?, size: Dp, radio: Boolean = false) {
    if (art != null) {
        Image(
            art.asImageBitmap(), null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(RoundedCornerShape(size / 8)),
        )
    } else {
        Centered(Modifier.size(size).clip(RoundedCornerShape(size / 8)).background(Glass)) {
            Icon(if (radio) Icons.Rounded.Radio else Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(size / 2.4f))
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, desc: String, size: Dp, bg: Color, tint: Color, onClick: () -> Unit) {
    Centered(Modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick)) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}
