package com.cardash

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Everything a button can do. */
object Actions {
    const val MAPS = "com.google.android.apps.maps"
    const val BRAVE = "com.brave.browser"
    private const val YT_MUSIC = "https://music.youtube.com"

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Destination of a trip started from CarDash (needed for route weather). */
    @Volatile var destination: String? = null
    @Volatile var routeAt = 0L

    fun navigate(ctx: Context, dest: String, label: String = dest) {
        val d = dest.trim()
        if (d.isBlank()) return
        Prefs.recordTrip(ctx, d, label)
        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(d)))
            .setPackage(MAPS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(d)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        start(ctx, nav, fallback)
    }

    fun refreshRoute(ctx: Context, minutes: Int?) {
        val dest = destination ?: return
        routeAt = System.currentTimeMillis()
        val app = ctx.applicationContext
        scope.launch {
            val ui = CarState.ui.value
            val lat = ui.lat
            val lon = ui.lon
            val place = geocode(app, dest)
            if (lat == null || lon == null || place == null) {
                routeAt = 0L // try again shortly
                return@launch
            }
            val mins = minutes ?: estimateMinutes(lat, lon, place.first, place.second)
            val r = Weather.route(dest, place.first, place.second, lat, lon, mins)
            if (destination == dest) CarState.set { it.copy(route = r) }
        }
    }

    @Suppress("DEPRECATION")
    private fun geocode(ctx: Context, q: String): Pair<Double, Double>? = try {
        if (!Geocoder.isPresent()) null
        else Geocoder(ctx, Locale.getDefault()).getFromLocationName(q, 1)
            ?.firstOrNull()?.let { it.latitude to it.longitude }
    } catch (e: Exception) {
        null
    }

    private fun estimateMinutes(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Int {
        val r = 6371.0
        val dLat = Math.toRadians(bLat - aLat)
        val dLon = Math.toRadians(bLon - aLon)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) * sin(dLon / 2) * sin(dLon / 2)
        val km = 2 * r * atan2(sqrt(h), sqrt(1 - h)) * 1.3
        return (km / 45.0 * 60).roundToInt().coerceAtLeast(5)
    }

    fun searchNearby(ctx: Context, q: String) {
        val uri = Uri.parse("geo:0,0?q=" + Uri.encode(q))
        start(
            ctx,
            Intent(Intent.ACTION_VIEW, uri).setPackage(MAPS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun openMaps(ctx: Context) {
        val i = ctx.packageManager.getLaunchIntentForPackage(MAPS)
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"))
        start(ctx, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openMusic(ctx: Context) {
        val uri = Uri.parse(YT_MUSIC)
        start(
            ctx,
            Intent(Intent.ACTION_VIEW, uri).setPackage(BRAVE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun call(ctx: Context, number: String) {
        val canCall = Perms.has(ctx, Manifest.permission.CALL_PHONE)
        val i = Intent(if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        start(ctx, i)
    }

    fun openDialer(ctx: Context) = start(ctx, Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * Play/pause/skip on whatever is playing (Brave / YouTube Music).
     * Play is checked: if the player doesn't start, CarDash retries with a media key,
     * and if that also fails it opens Brave so the music can resume.
     */
    fun media(ctx: Context, cmd: String) {
        val app = ctx.applicationContext
        val c = CarState.controller
        if (c == null) {
            if (cmd == "play" || cmd == "toggle") openMusic(app)
            return
        }
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        try {
            when (cmd) {
                "pause" -> c.transportControls.pause()
                "next" -> c.transportControls.skipToNext()
                "prev" -> c.transportControls.skipToPrevious()
                "play" -> play(app, c)
                "toggle" -> if (playing) c.transportControls.pause() else play(app, c)
            }
        } catch (e: Exception) {
            if (cmd == "play" || cmd == "toggle") openMusic(app)
        }
    }

    private fun isPlaying(c: android.media.session.MediaController) =
        c.playbackState?.state == PlaybackState.STATE_PLAYING ||
            c.playbackState?.state == PlaybackState.STATE_BUFFERING

    private fun play(app: Context, c: android.media.session.MediaController) {
        c.transportControls.play()
        main.postDelayed({
            if (CarState.controller === c && !isPlaying(c)) {
                try {
                    val k = android.view.KeyEvent.KEYCODE_MEDIA_PLAY
                    c.dispatchMediaButtonEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, k))
                    c.dispatchMediaButtonEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, k))
                } catch (e: Exception) {
                }
                main.postDelayed({
                    if (CarState.controller === c && !isPlaying(c)) openMusic(app)
                }, 1_500)
            }
        }, 1_500)
    }

    fun startDrive(ctx: Context) {
        if (!Perms.location(ctx)) return
        try {
            ContextCompat.startForegroundService(ctx, Intent(ctx, DriveService::class.java))
        } catch (e: Exception) {
            // not allowed right now; it starts next time the app is opened
        }
    }

    /** Music command words, so they never end up as a destination. */
    fun mediaCommand(text: String): String? {
        val t = text.trim().lowercase(Locale.getDefault()).replace(Regex("[^a-z ]"), "").trim()
        return when {
            t.contains("next") || t.contains("skip") -> "next"
            t.contains("previous") || t.contains("last song") || t == "back" || t == "go back" -> "prev"
            t.contains("pause") || t.contains("stop music") || t.contains("stop the music") || t == "stop" -> "pause"
            t in setOf("play", "resume", "play music", "resume music", "start music") -> "play"
            else -> null
        }
    }

    /** Spoken command from the mic button. */
    fun voice(ctx: Context, text: String?) {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return
        val t = raw.lowercase(Locale.getDefault())
        val cmd = mediaCommand(raw)
        when {
            cmd != null -> media(ctx, cmd)
            t in setOf("home", "go home", "take me home", "navigate home") -> {
                val h = Prefs.home(ctx)
                if (h.isNotBlank()) navigate(ctx, h, "Home")
            }
            t in setOf("office", "work", "go to work", "go to the office", "take me to work") ->
                navigate(ctx, Prefs.office(ctx), "Office")
            t.contains("radio") -> {
                val presets = Prefs.radioPresets(ctx)
                val i = presets.indexOfFirst { p -> p.name.lowercase().split(" ").any { w -> w.length > 3 && t.contains(w) } }
                if (presets.isNotEmpty()) Radio.play(ctx, presets, if (i >= 0) i else 0)
            }
            t.contains("gas") -> searchNearby(ctx, "gas station")
            else -> {
                val dest = raw.replace(Regex("^(navigate to|go to|take me to|directions to)\\s+", RegexOption.IGNORE_CASE), "")
                navigate(ctx, dest, dest)
            }
        }
    }

    private fun start(ctx: Context, i: Intent, fallback: Intent? = null) {
        try {
            ctx.startActivity(i)
        } catch (e: ActivityNotFoundException) {
            if (fallback != null) try {
                ctx.startActivity(fallback)
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
        }
    }
}

data class Fav(val name: String, val number: String)

object Perms {
    fun has(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    fun location(ctx: Context) =
        has(ctx, Manifest.permission.ACCESS_FINE_LOCATION) || has(ctx, Manifest.permission.ACCESS_COARSE_LOCATION)

    fun notifAccess(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    fun postNotif(ctx: Context) =
        Build.VERSION.SDK_INT < 33 || has(ctx, Manifest.permission.POST_NOTIFICATIONS)

    fun bluetooth(ctx: Context) =
        Build.VERSION.SDK_INT < 31 || has(ctx, Manifest.permission.BLUETOOTH_CONNECT)

    fun contacts(ctx: Context) =
        has(ctx, Manifest.permission.READ_CONTACTS) && has(ctx, Manifest.permission.CALL_PHONE)

    fun overlay(ctx: Context) = Settings.canDrawOverlays(ctx)

    /** Location and notification access are needed for the main features. */
    fun missingEssentials(ctx: Context) = listOf(location(ctx), notifAccess(ctx)).count { !it }

    @SuppressLint("MissingPermission")
    fun pairedDevices(ctx: Context): List<Pair<String, String>> {
        if (!bluetooth(ctx)) return emptyList()
        return try {
            val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
            adapter.bondedDevices.orEmpty().map { (it.name ?: it.address) to it.address }.sortedBy { it.first.lowercase() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun favourites(ctx: Context): List<Fav> {
        if (!has(ctx, Manifest.permission.READ_CONTACTS)) return emptyList()
        val out = LinkedHashMap<Long, Fav>()
        try {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                ),
                "${ContactsContract.Contacts.STARRED}=1",
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    if (!out.containsKey(id)) out[id] = Fav(c.getString(1) ?: "", c.getString(2) ?: "")
                }
            }
        } catch (e: Exception) {
            // ignore
        }
        return out.values.filter { it.number.isNotBlank() }
    }

    fun notificationManager(ctx: Context): NotificationManager = ctx.getSystemService(NotificationManager::class.java)
}
