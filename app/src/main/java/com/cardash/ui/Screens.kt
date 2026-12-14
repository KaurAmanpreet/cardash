package com.cardash.ui

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardash.Actions
import com.cardash.CarState
import com.cardash.CarUi
import com.cardash.Perms
import com.cardash.Prefs

private enum class Mode { PARK, NAV, DRIVE }

@Composable
fun CarDashApp(resume: Int) {
    val ctx = LocalContext.current
    val ui by CarState.ui.collectAsStateWithLifecycle()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showCall by remember { mutableStateOf(false) }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        Actions.voice(ctx, res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull())
    }

    val act = remember {
        Act(
            voice = {
                try {
                    voiceLauncher.launch(
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Where to? Or say \"next song\"")
                    )
                } catch (e: Exception) {
                    Actions.openMaps(ctx)
                }
            },
            call = { showCall = true },
            settings = { showSettings = true },
            home = {
                val h = Prefs.home(ctx)
                if (h.isBlank()) showSettings = true else Actions.navigate(ctx, h, "Home")
            },
            office = {
                val o = Prefs.office(ctx)
                if (o.isBlank()) showSettings = true else Actions.navigate(ctx, o, "Office")
            },
            gas = { Actions.searchNearby(ctx, "gas station") },
            maps = { Actions.openMaps(ctx) },
            music = { Actions.openMusic(ctx) },
            go = { dest, label -> Actions.navigate(ctx, dest, label) },
            media = { Actions.media(it) },
        )
    }

    val missing = remember(resume) { Perms.missingEssentials(ctx) }

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        if (showSettings) {
            SettingsScreen(resume, onClose = { showSettings = false })
        } else {
            val mode = when {
                ui.nav.active -> Mode.NAV
                ui.driving -> Mode.DRIVE
                else -> Mode.PARK
            }
            Crossfade(targetState = mode, label = "mode") { m ->
                when (m) {
                    Mode.PARK -> ParkScreen(ui, missing, resume, act)
                    Mode.NAV -> DriveNavScreen(ui, act)
                    Mode.DRIVE -> DriveMusicScreen(ui, resume, act)
                }
            }
        }
        if (showCall) CallSheet(onClose = { showCall = false })
    }
}

/** Parked: animated weather, where to, music, all shortcuts. */
@Composable
private fun ParkScreen(ui: CarUi, missing: Int, resume: Int, act: Act) {
    val ctx = LocalContext.current
    val recent = remember(resume) { Prefs.recent(ctx) }
    val suggestion = remember(resume) { Prefs.suggestion(ctx) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        WeatherHero(ui, act.settings)
        if (missing > 0) SetupCard(missing, act.settings)
        if (ui.nav.active) {
            TurnCard(ui.nav, big = false, onClick = act.maps)
            ui.route?.let { RouteWeatherCard(it) }
        } else {
            if (suggestion != null) SuggestionCard(suggestion, act)
            WhereToCard(recent, act)
        }
        MusicCard(ui.music, large = false, act = act)
        ShortcutGrid(act)
        Spacer(Modifier.height(8.dp))
    }
}

/** Driving with Google Maps: the turn is the star. */
@Composable
private fun DriveNavScreen(ui: CarUi, act: Act) {
    Column(
        Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TurnCard(ui.nav, big = true, onClick = act.maps)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigStat("${ui.speedKmh}", "km/h", Modifier.weight(1f))
            val eta = ui.nav.eta
            val mins = ui.nav.minutesLeft
            BigStat(
                eta ?: (if (mins != null) "$mins min" else "--"),
                if (eta != null && mins != null) "Arrive · $mins min" else "Arrival",
                Modifier.weight(1f),
                valueSize = 32,
            )
        }
        WeatherLine(ui)
        Spacer(Modifier.weight(1f))
        CompactMusic(ui.music, act)
        DriveButtons(act, Icons.Rounded.MusicNote to act.music)
    }
}

/** Driving without navigation: music first, plus a smart suggestion. */
@Composable
private fun DriveMusicScreen(ui: CarUi, resume: Int, act: Act) {
    val ctx = LocalContext.current
    val suggestion = remember(resume) { Prefs.suggestion(ctx) }
    Column(
        Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MusicCard(ui.music, large = true, act = act)
        if (suggestion != null) SuggestionCard(suggestion, act)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigStat("${ui.speedKmh}", "km/h", Modifier.weight(1f))
            val w = ui.weather
            BigStat(
                if (w != null) deg(w.tempC) else "--°",
                w?.roadAlert ?: w?.headsUp ?: (if (w != null) com.cardash.Weather.label(w.code) else "Weather"),
                Modifier.weight(1f),
                color = if (w?.roadAlert != null) C.Warn else C.White,
            )
        }
        Spacer(Modifier.weight(1f))
        DriveButtons(act, Icons.Rounded.Home to act.home)
    }
}
