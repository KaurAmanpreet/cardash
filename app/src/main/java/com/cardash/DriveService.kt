package com.cardash

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Runs while CarDash is open or the phone is connected to the car:
 * GPS speed, weather updates, route weather, and the live lock-screen card.
 */
class DriveService : LifecycleService() {

    companion object {
        private const val CHANNEL = "drive"
        private const val ID = 7
        private const val MOVING_KMH = 5f
        private const val MOVING_FOR_MS = 3_000L
        private const val SHOW_SPEED_KMH = 3f
        private const val HIDE_SPEED_MS = 10_000L
        private const val HOLD_MS = 60_000L
    }

    private var lm: LocationManager? = null
    private var lastLoc: Location? = null
    private var lastMoving = 0L
    private var lastCheck = 0L
    private var aboveSince = 0L
    private var lastAbove3 = 0L
    private var wasOver = false
    private var lastAlertId: String? = null

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) = onLoc(location, true)
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Driving", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Live card with next turn, speed and music"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        try {
            ServiceCompat.startForeground(
                this, ID, build(CarState.ui.value),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0,
            )
        } catch (e: Exception) {
            stopSelf()
            return
        }

        startLocation()

        // Live card + "still driving?" check
        lifecycleScope.launch {
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                val driving = lastMoving > 0 && now - lastMoving < HOLD_MS
                val show = lastAbove3 > 0 && now - lastAbove3 < HIDE_SPEED_MS
                val cur = CarState.ui.value
                if (cur.driving != driving || cur.showSpeed != show) {
                    CarState.set { it.copy(driving = driving, showSpeed = show) }
                }
                try {
                    nm.notify(ID, build(CarState.ui.value))
                } catch (e: Exception) {
                }
                delay(3_000)
            }
        }

        lifecycleScope.launch(Dispatchers.IO) { MtlLimits.load(this@DriveService) }

        // Road hazards: cameras (daily cache) + Montréal road work (every 10 min)
        lifecycleScope.launch(Dispatchers.IO) {
            Hazards.loadRadars(this@DriveService)
            while (isActive) {
                Hazards.loadEvents()
                delay(10 * 60_000L)
            }
        }

        // Weather every 15 minutes (sooner until the first fix)
        lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                val ui = CarState.ui.value
                val lat = ui.lat
                val lon = ui.lon
                var ok = false
                if (lat != null && lon != null) {
                    val w = Weather.current(lat, lon)
                    if (w != null) {
                        CarState.set { it.copy(weather = w) }
                        ok = true
                    }
                }
                delay(if (ok) 15 * 60_000L else 20_000L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (val a = intent?.action) {
            "prev", "toggle", "next" -> Actions.media(this, a)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        try {
            lm?.removeUpdates(listener)
        } catch (e: Exception) {
        }
        CarState.set { it.copy(driving = false, speedKmh = 0, alert = null, speedLimit = null, limitEstimated = false, showSpeed = false) }
        super.onDestroy()
    }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        val fine = Perms.has(this, Manifest.permission.ACCESS_FINE_LOCATION)
        if (!fine && !Perms.has(this, Manifest.permission.ACCESS_COARSE_LOCATION)) return
        val m = getSystemService(LocationManager::class.java) ?: return
        lm = m
        try {
            if (fine && m.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                m.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, listener, Looper.getMainLooper())
            }
            if (m.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                m.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 15_000L, 0f, listener, Looper.getMainLooper())
            }
            val last = (if (fine) m.getLastKnownLocation(LocationManager.GPS_PROVIDER) else null)
                ?: m.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (last != null) onLoc(last, false)
        } catch (e: Exception) {
        }
    }

    private fun onLoc(loc: Location, fresh: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val gps = fresh && loc.provider == LocationManager.GPS_PROVIDER
        var kmh = 0f
        if (gps) {
            val prev = lastLoc
            kmh = when {
                loc.hasSpeed() -> loc.speed * 3.6f
                prev != null && loc.time > prev.time ->
                    prev.distanceTo(loc) / ((loc.time - prev.time) / 1000f) * 3.6f
                else -> 0f
            }
            if (kmh < 3f) kmh = 0f
            lastLoc = loc
            val wasDriving = lastMoving > 0 && now - lastMoving < HOLD_MS
            if (kmh > MOVING_KMH) {
                if (aboveSince == 0L) aboveSince = now
                if (wasDriving || now - aboveSince >= MOVING_FOR_MS) lastMoving = now
            } else {
                aboveSince = 0L
            }
            if (kmh > SHOW_SPEED_KMH) lastAbove3 = now
        }
        val driving = lastMoving > 0 && now - lastMoving < HOLD_MS
        val showSpeed = lastAbove3 > 0 && now - lastAbove3 < HIDE_SPEED_MS
        if (gps && now - lastCheck > 2_000) {
            lastCheck = now
            val bearing = if (loc.hasBearing() && kmh > 10f) loc.bearing else null
            val alert = Hazards.check(loc.latitude, loc.longitude, bearing, kmh.roundToInt())
            if (alert != null && alert.id != lastAlertId && Prefs.alertSound(this)) chime()
            lastAlertId = alert?.id
            CarState.set { it.copy(alert = alert) }

            // speed limit of this road (OpenStreetMap)
            if (SpeedLimits.needsFetch(loc.latitude, loc.longitude, now)) {
                val la = loc.latitude
                val lo = loc.longitude
                lifecycleScope.launch(Dispatchers.IO) { SpeedLimits.fetch(la, lo, now) }
            }
            val heading = if (loc.hasBearing() && kmh > 5f) loc.bearing else null
            // 1) Montréal official list, 2) OpenStreetMap, 3) grey estimate from the road type
            val mtl = MtlLimits.current(loc.latitude, loc.longitude, heading)
            val osm = SpeedLimits.current(loc.latitude, loc.longitude, heading)
            val (limit, estimated) = when {
                mtl != null -> mtl to false
                osm?.limit != null -> osm.limit to false
                else -> SpeedLimits.estimate(osm?.highway) to true
            }
            val over = !estimated && speedLevel(kmh.roundToInt(), limit) != SpeedLevel.OK
            if (over && !wasOver && Prefs.alertSound(this)) chime()
            wasOver = over
            CarState.set { it.copy(speedLimit = limit, limitEstimated = estimated && limit != null) }
        }
        CarState.set {
            it.copy(
                speedKmh = if (gps) kmh.roundToInt() else it.speedKmh,
                hasGps = it.hasGps || gps,
                lat = loc.latitude,
                lon = loc.longitude,
                driving = driving,
                showSpeed = showSpeed,
                heading = if (gps && loc.hasBearing() && kmh > 5f) loc.bearing else it.heading,
            )
        }
    }

    private fun chime() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
            android.os.Handler(Looper.getMainLooper()).postDelayed({ tg.release() }, 600)
        } catch (e: Exception) {
        }
    }

    private fun build(ui: CarUi): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val alert = ui.alert
        val title = if (alert != null) {
            "⚠ ${alert.title} · ${alert.meters} m"
        } else if (ui.nav.active) {
            listOfNotNull(ui.nav.distance, ui.nav.instruction.ifBlank { null })
                .joinToString(" · ").ifBlank { "Navigating" }
        } else "CarDash"
        val parts = mutableListOf("${ui.speedKmh} km/h" + (ui.confirmedLimit?.let { " (limit $it)" } ?: ""))
        ui.weather?.let { parts += "${it.tempC.roundToInt()}° ${Weather.label(it.code).lowercase()}" }
        if (ui.music.title.isNotBlank()) parts += "♪ ${ui.music.title}"

        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(parts.joinToString("  ·  "))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setColor(0xFF0B5CFF.toInt())
        ui.nav.arrow?.let { b.setLargeIcon(it) }
        if (ui.music.available) {
            b.addAction(0, "Prev", action("prev"))
            b.addAction(0, if (ui.music.playing) "Pause" else "Play", action("toggle"))
            b.addAction(0, "Next", action("next"))
        }
        return b.build()
    }

    private fun action(cmd: String): PendingIntent = PendingIntent.getService(
        this, cmd.hashCode(),
        Intent(this, DriveService::class.java).setAction(cmd),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
