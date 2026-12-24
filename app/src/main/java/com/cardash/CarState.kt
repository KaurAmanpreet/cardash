package com.cardash

import android.graphics.Bitmap
import android.media.session.MediaController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Google Maps turn-by-turn info, read from its navigation notification. */
data class NavInfo(
    val active: Boolean = false,
    val distance: String? = null,
    val instruction: String = "",
    val detail: String = "",
    val eta: String? = null,
    val minutesLeft: Int? = null,
    val arrow: Bitmap? = null,
)

/** Whatever is playing (Brave / YouTube Music or any media app). */
data class MusicInfo(
    val available: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val app: String = "",
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val positionUpdatedAt: Long = 0,
    val speed: Float = 1f,
    val durationMs: Long = 0,
    val art: Bitmap? = null,
)

data class WeatherPoint(val tempC: Double, val code: Int)

data class WeatherInfo(
    val tempC: Double,
    val feelsC: Double,
    val code: Int,
    val isDay: Boolean,
    val windKmh: Double,
    val high: Double,
    val low: Double,
    val headsUp: String?,
    val roadAlert: String?,
)

data class RouteWeather(
    val destination: String,
    val now: WeatherPoint?,
    val mid: WeatherPoint?,
    val arrival: WeatherPoint?,
    val alert: String?,
)

data class CarUi(
    val speedKmh: Int = 0,
    val hasGps: Boolean = false,
    val driving: Boolean = false,
    val carConnected: Boolean = false,
    val lat: Double? = null,
    val lon: Double? = null,
    val nav: NavInfo = NavInfo(),
    val music: MusicInfo = MusicInfo(),
    val weather: WeatherInfo? = null,
    val route: RouteWeather? = null,
    val alert: RoadAlert? = null,
    val speedLimit: Int? = null,
    /** True when speedLimit is only a guess from the road type (grey sign, no colours, no chime). */
    val limitEstimated: Boolean = false,
    val showSpeed: Boolean = false,
    /** Direction of travel in degrees (0 = north), from GPS. Kept when you stop. */
    val heading: Float? = null,
)

/** Single source of truth shared by the screen, the drive service and the listeners. */
object CarState {
    val ui = MutableStateFlow(CarUi())

    @Volatile
    var controller: MediaController? = null

    fun set(f: (CarUi) -> CarUi) = ui.update(f)
}

/** The limit to judge your speed against (never a guess). */
val CarUi.confirmedLimit: Int? get() = if (limitEstimated) null else speedLimit
