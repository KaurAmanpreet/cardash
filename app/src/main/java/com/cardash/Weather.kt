package com.cardash

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

enum class Sky { SUN, NIGHT, CLOUD, RAIN, SNOW, STORM }

/** Free weather from Open-Meteo (no account, no key). */
object Weather {

    fun sky(code: Int, isDay: Boolean): Sky = when (code) {
        0, 1 -> if (isDay) Sky.SUN else Sky.NIGHT
        2, 3, 45, 48 -> Sky.CLOUD
        71, 73, 75, 77, 85, 86 -> Sky.SNOW
        95, 96, 99 -> Sky.STORM
        in 51..67, in 80..82 -> Sky.RAIN
        else -> Sky.CLOUD
    }

    fun label(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing drizzle"
        61 -> "Light rain"
        63 -> "Rain"
        65 -> "Heavy rain"
        66, 67 -> "Freezing rain"
        71 -> "Light snow"
        73 -> "Snow"
        75 -> "Heavy snow"
        77 -> "Snow grains"
        80, 81 -> "Showers"
        82 -> "Heavy showers"
        85, 86 -> "Snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Storm with hail"
        else -> "Weather"
    }

    fun shortWord(code: Int): String = when (sky(code, true)) {
        Sky.SNOW -> "snow"
        Sky.RAIN -> "rain"
        Sky.STORM -> "storms"
        Sky.CLOUD -> "cloudy"
        else -> "clear"
    }

    private fun isWet(s: Sky) = s == Sky.RAIN || s == Sky.SNOW || s == Sky.STORM
    private val FREEZING = setOf(56, 57, 66, 67)
    private val HHMM = DateTimeFormatter.ofPattern("H:mm")

    private fun get(url: String): JSONObject? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        try {
            c.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally {
            c.disconnect()
        }
    } catch (e: Exception) {
        null
    }

    private fun f(v: Double) = String.format(Locale.US, "%.3f", v)

    fun current(lat: Double, lon: Double): WeatherInfo? {
        val j = get(
            "https://api.open-meteo.com/v1/forecast?latitude=${f(lat)}&longitude=${f(lon)}" +
                "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day" +
                "&hourly=temperature_2m,weather_code" +
                "&daily=temperature_2m_max,temperature_2m_min" +
                "&timezone=auto&forecast_days=2"
        ) ?: return null
        return try {
            val cur = j.getJSONObject("current")
            val temp = cur.getDouble("temperature_2m")
            val code = cur.getInt("weather_code")
            val daily = j.getJSONObject("daily")
            val hourly = j.getJSONObject("hourly")
            val times = hourly.getJSONArray("time")
            val codes = hourly.getJSONArray("weather_code")
            val now = LocalDateTime.parse(cur.getString("time"))
            val curSky = sky(code, true)

            var heads: String? = null
            for (i in 0 until times.length()) {
                val t = LocalDateTime.parse(times.getString(i))
                if (!t.isAfter(now)) continue
                if (t.isAfter(now.plusHours(4))) break
                val s = sky(codes.getInt(i), true)
                if (isWet(s) && s != curSky) {
                    val word = when (s) {
                        Sky.SNOW -> "Snow"
                        Sky.STORM -> "Storms"
                        else -> "Rain"
                    }
                    heads = "$word from ${t.format(HHMM)}"
                    break
                }
                if (!isWet(s) && isWet(curSky)) {
                    heads = "Clearing by ${t.format(HHMM)}"
                    break
                }
            }

            val road = when {
                code in FREEZING -> "Freezing rain. Roads may be icy."
                temp in -3.0..2.0 && isWet(curSky) -> "Near freezing. Watch for black ice."
                else -> null
            }

            WeatherInfo(
                tempC = temp,
                feelsC = cur.optDouble("apparent_temperature", temp),
                code = code,
                isDay = cur.optInt("is_day", 1) == 1,
                windKmh = cur.optDouble("wind_speed_10m", 0.0),
                high = daily.getJSONArray("temperature_2m_max").getDouble(0),
                low = daily.getJSONArray("temperature_2m_min").getDouble(0),
                headsUp = heads,
                roadAlert = road,
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Forecast for one place at one moment (nearest hour). */
    fun pointAt(lat: Double, lon: Double, atMillis: Long): WeatherPoint? {
        val j = get(
            "https://api.open-meteo.com/v1/forecast?latitude=${f(lat)}&longitude=${f(lon)}" +
                "&hourly=temperature_2m,weather_code&timezone=GMT&forecast_days=2"
        ) ?: return null
        return try {
            val h = j.getJSONObject("hourly")
            val times = h.getJSONArray("time")
            val target = LocalDateTime.ofEpochSecond(atMillis / 1000, 0, ZoneOffset.UTC)
            var best = -1
            var bestDiff = Long.MAX_VALUE
            for (i in 0 until times.length()) {
                val t = LocalDateTime.parse(times.getString(i))
                val diff = abs(t.toEpochSecond(ZoneOffset.UTC) - target.toEpochSecond(ZoneOffset.UTC))
                if (diff < bestDiff) {
                    bestDiff = diff
                    best = i
                }
            }
            if (best < 0) null
            else WeatherPoint(h.getJSONArray("temperature_2m").getDouble(best), h.getJSONArray("weather_code").getInt(best))
        } catch (e: Exception) {
            null
        }
    }

    /** Weather now, halfway, and at your destination when you get there. */
    fun route(dest: String, dLat: Double, dLon: Double, cLat: Double, cLon: Double, minutes: Int): RouteWeather {
        val now = System.currentTimeMillis()
        val p0 = pointAt(cLat, cLon, now)
        val p1 = pointAt((cLat + dLat) / 2, (cLon + dLon) / 2, now + minutes * 30_000L)
        val p2 = pointAt(dLat, dLon, now + minutes * 60_000L)
        val alert = p2?.let { a ->
            val s = sky(a.code, true)
            when {
                a.code in FREEZING -> "Freezing rain when you arrive"
                s == Sky.SNOW -> "Snow when you arrive"
                s == Sky.STORM -> "Storms when you arrive"
                s == Sky.RAIN && a.tempC <= 2 -> "Icy rain when you arrive"
                s == Sky.RAIN -> "Rain when you arrive"
                else -> null
            }
        }
        return RouteWeather(dest, p0, p1, p2, alert)
    }
}
