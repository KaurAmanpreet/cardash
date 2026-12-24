package com.cardash.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.cardash.Actions
import com.cardash.Perms
import com.cardash.Prefs

@Composable
fun SettingsScreen(resume: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refresh++
        Actions.startDrive(ctx)
    }
    // re-read permission states when coming back from Android settings
    val key = resume + refresh

    var home by remember { mutableStateOf(Prefs.home(ctx)) }
    var office by remember { mutableStateOf(Prefs.office(ctx)) }
    var saved by remember { mutableStateOf(false) }
    var carAddr by remember { mutableStateOf(Prefs.carAddress(ctx)) }

    fun openSettings(action: String, withPackage: Boolean) {
        val i = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (withPackage) i.data = Uri.parse("package:" + ctx.packageName)
        try {
            ctx.startActivity(i)
        } catch (e: Exception) {
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(C.Bg)
            .windowInsetsPadding(WindowInsets.displayCutout)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(C.Card2).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = C.White) }
            Spacer(Modifier.width(14.dp))
            T("Settings", 26.sp, weight = FontWeight.Medium)
        }

        Section("Places")
        Field("Home address", home) { home = it; saved = false }
        Field("Office address", office) { office = it; saved = false }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(C.Accent)
                .clickable {
                    Prefs.saveAddresses(ctx, home, office)
                    saved = true
                }
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) { T(if (saved) "Saved" else "Save places", 17.sp, weight = FontWeight.Medium) }

        Section("Your car")
        T("Pick your car's Bluetooth. CarDash opens by itself when your phone connects to it.", 14.sp, color = C.Muted, maxLines = 3)
        val btOk = remember(key) { Perms.bluetooth(ctx) }
        if (!btOk && Build.VERSION.SDK_INT >= 31) {
            PermRow("Allow Bluetooth", "To see your car in the list", false) {
                ask.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
            }
        } else {
            val devices = remember(key) { Perms.pairedDevices(ctx) }
            if (devices.isEmpty()) T("No paired Bluetooth devices. Pair your car in Android settings first.", 14.sp, color = C.Muted, maxLines = 3)
            devices.forEach { (name, addr) ->
                val sel = addr == carAddr
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (sel) Color(0xFF0B2A66) else C.Card)
                        .clickable {
                            carAddr = addr
                            Prefs.saveCar(ctx, addr, name)
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Bluetooth, null, tint = if (sel) C.AccentIcon else C.Muted)
                    Spacer(Modifier.width(12.dp))
                    T(name, 16.sp, modifier = Modifier.weight(1f))
                    if (sel) Icon(Icons.Rounded.CheckCircle, "Selected", tint = C.AccentIcon)
                }
            }
        }

        Section("Road alerts")
        var sound by remember { mutableStateOf(Prefs.alertSound(ctx)) }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(C.Card)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                T("Chime for alerts", 16.sp, weight = FontWeight.Medium)
                T("Speed cameras, Montréal road work, and going over the speed limit", 13.sp, color = C.Muted, maxLines = 2)
            }
            Switch(
                checked = sound,
                onCheckedChange = { sound = it; Prefs.setAlertSound(ctx, it) },
                colors = SwitchDefaults.colors(checkedTrackColor = C.Accent),
            )
        }

        T("Speed limits: " + remember(key) { com.cardash.SpeedLimits.status }, 13.sp, color = C.Muted, maxLines = 3)
        T(remember(key) { com.cardash.MtlLimits.status }, 13.sp, color = C.Muted, maxLines = 2)
        T("Grey \"ESTIMATE\" signs are a guess from the road type: no colours, no chime.", 13.sp, color = C.Muted, maxLines = 2)

        Section("Permissions")
        val loc = remember(key) { Perms.location(ctx) }
        PermRow("Location", "Speed and local weather", loc) {
            ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        val na = remember(key) { Perms.notifAccess(ctx) }
        PermRow("Notification access", "Read Google Maps turns and control music in Brave", na) {
            openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, false)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            val pn = remember(key) { Perms.postNotif(ctx) }
            PermRow("Notifications", "Live card on the lock screen", pn) {
                ask.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }
        val ct = remember(key) { Perms.contacts(ctx) }
        PermRow("Contacts and calls", "One-tap calls to your starred contacts", ct) {
            ask.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE))
        }
        val ov = remember(key) { Perms.overlay(ctx) }
        PermRow("Open automatically", "Lets Android open CarDash when the car connects", ov) {
            openSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true)
        }

        Section("Tips")
        T(
            "Music: in Brave, turn on background playback (Settings > Media) so YouTube Music keeps playing when you switch apps.",
            14.sp, color = C.Muted, maxLines = 4,
        )
        T(
            "Road work alerts cover City of Montréal streets. Mobile photo radar alerts show official possible sites, not where a unit is today.",
            14.sp, color = C.Muted, maxLines = 4,
        )
        T(
            "Road data: Ville de Montréal and Ministère des Transports et de la Mobilité durable du Québec (CC BY 4.0). Speed limits: Ville de Montréal (CC BY 4.0) and © OpenStreetMap contributors (ODbL). Always follow the posted signs.",
            13.sp, color = C.Muted, maxLines = 3,
        )
        val version = remember {
            try {
                ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
            } catch (e: Exception) {
                "?"
            }
        }
        T("CarDash version $version", 13.sp, color = C.Muted)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(6.dp))
    T(title, 15.sp, color = C.AccentIcon, weight = FontWeight.Medium)
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = C.White,
            unfocusedTextColor = C.White,
            focusedBorderColor = C.Accent,
            unfocusedBorderColor = C.Line,
            focusedLabelColor = C.AccentIcon,
            unfocusedLabelColor = C.Muted,
            cursorColor = C.Accent,
        ),
    )
}

@Composable
private fun PermRow(title: String, why: String, ok: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(C.Card)
            .clickable(enabled = !ok, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            null, tint = if (ok) C.Mint else C.Muted,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            T(title, 16.sp, weight = FontWeight.Medium)
            T(why, 13.sp, color = C.Muted, maxLines = 2)
        }
        if (!ok) {
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(C.Accent).padding(horizontal = 14.dp, vertical = 8.dp)
            ) { T("Allow", 14.sp, weight = FontWeight.Medium) }
        }
    }
}
