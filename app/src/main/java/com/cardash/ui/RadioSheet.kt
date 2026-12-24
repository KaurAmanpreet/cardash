package com.cardash.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardash.Prefs
import com.cardash.Radio
import com.cardash.RadioBrowser
import com.cardash.Station
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val PALETTE = listOf(
    Color(0xFF0B5CFF), Color(0xFFE8743B), Color(0xFF7A3CFF), Color(0xFF00A67E),
    Color(0xFFD7263D), Color(0xFFB8860B), Color(0xFF1F8FA8), Color(0xFFC2185B),
)

private fun stationColor(name: String) = PALETTE[abs(name.lowercase().hashCode()) % PALETTE.size]

private fun initials(name: String): String =
    name.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "R" }

/** Radio picker: 6 presets on top, popular Punjabi stations and search below. */
@Composable
fun RadioSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var presets by remember { mutableStateOf(Prefs.radioPresets(ctx)) }
    var popular by remember { mutableStateOf<List<Station>?>(null) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Station>?>(null) }
    var editing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val list = withContext(Dispatchers.IO) { RadioBrowser.punjabi() }
        popular = list
        if (presets.isEmpty() && list.isNotEmpty()) {
            presets = list.take(6)
            Prefs.saveRadioPresets(ctx, presets)
        }
    }
    LaunchedEffect(query) {
        if (query.trim().length >= 2) {
            delay(500)
            results = withContext(Dispatchers.IO) { RadioBrowser.search(query.trim()) }
        } else {
            results = null
        }
    }

    fun play(s: Station) {
        Radio.playStation(ctx, s)
        onClose()
    }

    fun add(s: Station) {
        if (presets.any { it.url == s.url }) return
        presets = (if (presets.size >= 6) presets.dropLast(1) else presets) + s
        Prefs.saveRadioPresets(ctx, presets)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF2000000))
            .windowInsetsPadding(WindowInsets.displayCutout)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Radio, null, tint = C.AccentIcon, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(10.dp))
                T("Radio", 26.sp, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(C.Card2).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, "Close", tint = C.White) }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Your stations", 16.sp, color = C.AccentIcon, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (presets.isNotEmpty()) {
                    T(
                        if (editing) "Done" else "Edit", 15.sp, color = C.AccentIcon,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { editing = !editing }.padding(8.dp),
                    )
                }
            }
            if (presets.isEmpty()) {
                T(if (popular == null) "Finding Punjabi stations…" else "No stations yet. Search below and tap + to add.", 15.sp, color = C.Muted, maxLines = 2)
            }
            presets.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { s ->
                        Row(
                            Modifier
                                .weight(1f)
                                .height(76.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (editing) Color(0xFF3A1A1A) else C.Card2)
                                .clickable {
                                    if (editing) {
                                        presets = presets.filter { it.url != s.url }
                                        Prefs.saveRadioPresets(ctx, presets)
                                    } else play(s)
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(stationColor(s.name)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (editing) Icon(Icons.Rounded.Close, "Remove", tint = C.White)
                                else T(initials(s.name), 17.sp, weight = FontWeight.Medium)
                            }
                            Spacer(Modifier.width(10.dp))
                            T(s.name, 15.sp, weight = FontWeight.Medium, maxLines = 2, modifier = Modifier.weight(1f))
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = C.Muted) },
                placeholder = { Text("Search any station") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = C.White, unfocusedTextColor = C.White,
                    focusedBorderColor = C.Accent, unfocusedBorderColor = C.Line,
                    focusedPlaceholderColor = C.Muted, unfocusedPlaceholderColor = C.Muted,
                    cursorColor = C.Accent,
                ),
            )

            val list = results ?: popular
            T(if (results != null) "Results" else "Popular Punjabi stations", 16.sp, color = C.AccentIcon, weight = FontWeight.Medium)
            when {
                list == null -> T("Loading…", 15.sp, color = C.Muted)
                list.isEmpty() -> T("Nothing found. Check your connection or try another name.", 15.sp, color = C.Muted, maxLines = 2)
                else -> list.take(25).forEach { s ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(C.Card)
                            .clickable { play(s) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(stationColor(s.name)),
                            contentAlignment = Alignment.Center,
                        ) { T(initials(s.name), 14.sp, weight = FontWeight.Medium) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            T(s.name, 16.sp, weight = FontWeight.Medium)
                            if (s.tags.isNotBlank()) T(s.tags.replace(",", " · "), 12.sp, color = C.Muted)
                        }
                        val saved = presets.any { it.url == s.url }
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(if (saved) C.Card2 else C.Accent)
                                .clickable(enabled = !saved) { add(s) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(if (saved) Icons.Rounded.Radio else Icons.Rounded.Add, if (saved) "Saved" else "Add to your stations", tint = C.White) }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(C.Card2).clickable { play(s) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.PlayArrow, "Play", tint = C.White) }
                    }
                }
            }
            T("Stations from radio-browser.info. Uses about 30–60 MB of data per hour.", 12.sp, color = C.Muted, maxLines = 2)
            Spacer(Modifier.height(20.dp))
        }
    }
}
