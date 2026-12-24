package com.cardash

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Speed limits from OpenStreetMap (© OpenStreetMap contributors, ODbL), via the free Overpass API.
 * Roads within ~400 m are downloaded once, then matched on the phone every couple of seconds.
 * Roads with no limit in the map give null: the app shows no sign rather than guessing.
 */
object SpeedLimits {
    private val ENDPOINTS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
    )

    private class Way(val limit: Int?, val highway: String?, val lat: DoubleArray, val lon: DoubleArray)

    /** Nearest road: its mapped limit (may be null) and road type. */
    class Match(val limit: Int?, val highway: String?)

    @Volatile private var ways: List<Way> = emptyList()
    @Volatile private var centerLat = Double.NaN
    @Volatile private var centerLon = Double.NaN
    @Volatile private var lastTry = 0L
    @Volatile private var busy = false

    /** Shown in Settings so we can see whether limit data is loading. */
    @Volatile var status: String = "Waiting for GPS"

    /** True when we've moved far enough from the last download area. */
    fun needsFetch(lat: Double, lon: Double, now: Long): Boolean {
        if (busy || now - lastTry < 20_000L) return false
        if (centerLat.isNaN()) return true
        return meters(lat, lon, centerLat, centerLon) > 250.0
    }

    fun fetch(lat: Double, lon: Double, now: Long) {
        busy = true
        lastTry = now
        status = "Loading roads near you…"
        try {
            val q = "[out:json][timeout:20];way(around:400," +
                String.format(Locale.US, "%.5f,%.5f", lat, lon) +
                ")[highway~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|service|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link)$\"];out tags geom;"
            for (ep in ENDPOINTS) {
                val text = post(ep, q) ?: continue
                val parsed = parse(text) ?: continue
                ways = parsed
                centerLat = lat
                centerLon = lon
                val withLimit = parsed.count { it.limit != null }
                status = "${parsed.size} roads loaded nearby, $withLimit with a speed limit in the map"
                return
            }
            status = "Couldn't reach the map server (will retry)"
        } finally {
            busy = false
        }
    }

    private fun post(endpoint: String, query: String): String? = try {
        val c = URL(endpoint).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 25_000
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("User-Agent", "CarDash/1.0 (personal Android dashboard)")
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray()) }
        try {
            if (c.responseCode in 200..299) c.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            c.disconnect()
        }
    } catch (e: Exception) {
        null
    }

    private fun parse(text: String): List<Way>? = try {
        val els = JSONObject(text).getJSONArray("elements")
        val out = ArrayList<Way>()
        for (i in 0 until els.length()) {
            val e = els.optJSONObject(i) ?: continue
            val geom = e.optJSONArray("geometry") ?: continue
            if (geom.length() < 2) continue
            val lat = DoubleArray(geom.length())
            val lon = DoubleArray(geom.length())
            for (k in 0 until geom.length()) {
                val p = geom.getJSONObject(k)
                lat[k] = p.getDouble("lat")
                lon[k] = p.getDouble("lon")
            }
            val tags = e.optJSONObject("tags")
            out += Way(limitOf(tags?.optString("maxspeed")), tags?.optString("highway"), lat, lon)
        }
        out
    } catch (e: Exception) {
        null
    }

    /** "50", "50 km/h", "30 mph" → km/h. Anything else → null. */
    private fun limitOf(s: String?): Int? {
        if (s.isNullOrBlank()) return null
        val n = Regex("""\d+""").find(s)?.value?.toIntOrNull() ?: return null
        val kmh = if (s.contains("mph", ignoreCase = true)) (n * 1.609).roundToInt() else n
        return kmh.takeIf { it in 5..150 }
    }

    /** The road you're on, or null if no road is close. */
    fun current(lat: Double, lon: Double, heading: Float?): Match? {
        val list = ways
        if (list.isEmpty()) return null
        var best: Way? = null
        var bestD = Double.MAX_VALUE
        for (w in list) {
            for (i in 0 until w.lat.size - 1) {
                val d = distToSegment(lat, lon, w.lat[i], w.lon[i], w.lat[i + 1], w.lon[i + 1])
                if (d > 30.0) continue
                if (heading != null) {
                    val segB = bearing(w.lat[i], w.lon[i], w.lat[i + 1], w.lon[i + 1])
                    var diff = abs(((segB - heading + 540.0) % 360.0) - 180.0)
                    if (diff > 90.0) diff = 180.0 - diff // either direction of travel
                    if (diff > 40.0) continue
                }
                if (d < bestD) {
                    bestD = d
                    best = w
                }
            }
        }
        return best?.let { Match(it.limit, it.highway) }
    }

    /** Rough guess from the road type when no limit is known (Québec defaults). Shown greyed, never chimes. */
    fun estimate(highway: String?): Int? = when (highway) {
        "motorway" -> 100
        "trunk" -> 90
        "motorway_link", "trunk_link" -> 70
        "primary", "secondary", "tertiary", "unclassified", "residential",
        "primary_link", "secondary_link", "tertiary_link" -> 50
        "living_street" -> 20
        else -> null
    }

    // ---- small geometry helpers (local flat-earth, fine for a few hundred metres) ----

    private const val R = 6_371_000.0

    private fun meters(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val x = Math.toRadians(bLon - aLon) * cos(Math.toRadians((aLat + bLat) / 2))
        val y = Math.toRadians(bLat - aLat)
        return sqrt(x * x + y * y) * R
    }

    internal fun bearing(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val x = Math.toRadians(bLon - aLon) * cos(Math.toRadians((aLat + bLat) / 2))
        val y = Math.toRadians(bLat - aLat)
        return (Math.toDegrees(atan2(x, y)) + 360.0) % 360.0
    }

    internal fun distToSegment(pLat: Double, pLon: Double, aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val k = cos(Math.toRadians(pLat))
        val ax = Math.toRadians(aLon - pLon) * k * R
        val ay = Math.toRadians(aLat - pLat) * R
        val bx = Math.toRadians(bLon - pLon) * k * R
        val by = Math.toRadians(bLat - pLat) * R
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
        val cx = ax + t * dx
        val cy = ay + t * dy
        return sqrt(cx * cx + cy * cy)
    }
}

/** White = fine, orange = more than 5% over, red = more than 10 km/h over. */
enum class SpeedLevel { OK, OVER, WAY_OVER }

fun speedLevel(speed: Int, limit: Int?): SpeedLevel = when {
    limit == null -> SpeedLevel.OK
    speed > limit + 10 -> SpeedLevel.WAY_OVER
    speed > limit * 1.05 -> SpeedLevel.OVER
    else -> SpeedLevel.OK
}
