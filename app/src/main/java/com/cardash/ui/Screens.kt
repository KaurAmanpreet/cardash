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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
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
    var showRadio by remember { mutableStateOf(false) }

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
            media = { Actions.media(ctx, it) },
            radio = { showRadio = true },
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
                    Mode.PARK -> ParkGlowScreen(ui, missing, resume, act)
                    Mode.NAV -> DriveNavScreen(ui, act)
                    Mode.DRIVE -> DriveMusicScreen(ui, resume, act)
                }
            }
        }
        if (showCall) CallSheet(onClose = { showCall = false })
        if (showRadio) RadioSheet(onClose = { showRadio = false })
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
        Header(ui, act.settings)
        if (missing > 0) SetupCard(missing, act.settings)
        if (ui.nav.active) {
            TurnCard(ui.nav, big = false, onClick = act.maps)
        } else {
            if (suggestion != null) SuggestionCard(suggestion, act)
            WhereToCard(recent, act)
        }
        MusicCard(ui.music, large = false, act = act)
        ShortcutGrid(act)
        Spacer(Modifier.height(8.dp))
    }
}

/** Driving with Google Maps: the turn is the star, on a dimmed album glow. */
@Composable
private fun DriveNavScreen(ui: CarUi, act: Act) {
    val (bg, card) = glowColors(ui.music.art, dim = true)
    val eta = ui.nav.eta
    val mins = ui.nav.minutesLeft
    val arrive = listOfNotNull(
        eta?.let { "Arrive $it" },
        mins?.let { "$it min" },
    ).joinToString("  ·  ").ifBlank { null }
    Column(
        Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.displayCutout).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TurnCard(ui.nav.copy(detail = ""), big = true, onClick = act.maps)
        ui.alert?.let { HazardBanner(it) }
        BigSpeed(ui, Modifier.weight(1f).fillMaxWidth(), footer = arrive)
        CompactMusic(ui.music, act, bg = card)
        DriveButtons(act, Icons.Rounded.MusicNote to act.music, bg = Glass)
    }
}

/** Driving without navigation: music first, big speed, same dimmed glow. */
@Composable
private fun DriveMusicScreen(ui: CarUi, resume: Int, act: Act) {
    val ctx = LocalContext.current
    val suggestion = remember(resume) { Prefs.suggestion(ctx) }
    val (bg, card) = glowColors(ui.music.art, dim = true)
    Column(
        Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.displayCutout).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ui.alert?.let { HazardBanner(it) }
        MusicCard(ui.music, large = true, act = act, bg = card, other = Glass)
        if (suggestion != null) SuggestionCard(suggestion, act)
        BigSpeed(ui, Modifier.weight(1f).fillMaxWidth())
        DriveButtons(act, Icons.Rounded.Home to act.home, bg = Glass)
    }
}
