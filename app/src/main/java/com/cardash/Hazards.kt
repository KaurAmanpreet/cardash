package com.cardash

import android.content.Context
import android.location.Location
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import kotlin.math.abs

enum class HKind { CAMERA, REDLIGHT, MOBILE, CONSTRUCTION, CLOSED, ROADWORK }

data class RoadAlert(val id: String, val kind: HKind, val title: String, val sub: String, val meters: Int)

private class Hazard(
    val id: String,
    val kind: HKind,
    val title: String,
    val sub: String,
    val lat: DoubleArray,
    val lon: DoubleArray,
)

/**
 * Free open data:
 * - Speed / red-light cameras: Ministère des Transports du Québec (CC BY 4.0)
 * - Road work and closures: Ville de Montréal, real-time CIFS feed (CC BY 4.0)
 */
object Hazards {
    private const val RADAR_URL =
        "https://ws.mapserver.transports.gouv.qc.ca/swtq?service=wfs&version=2.0.0&request=getfeature" +
            "&typename=ms:radars_photos&outfile=RadarPhoto&srsname=EPSG:4326&outputformat=geojson"
    private const val EVENTS_URL =
        "https://api.montreal.ca/api/transportation/traffic-events-api/v1/export-cifs?type=json"

    @Volatile private var radars: List<Hazard> = emptyList()
    @Volatile private var events: List<Hazard> = emptyList()

    private val CAMERAS = setOf(HKind.CAMERA, HKind.REDLIGHT, HKind.MOBILE)

    private fun fetch(url: String): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "CarDash/1.0 (Android)")
        c.setRequestProperty("Accept", "application/json")
        try {
            if (c.responseCode in 200..299) c.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            c.disconnect()
        }
    } catch (e: Exception) {
        null
    }

    /** Camera list changes rarely: cached on the phone for a day. */
    fun loadRadars(ctx: Context) {
        val f = File(ctx.filesDir, "radars.json")
        val fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < 24 * 3600_000L
        var text = if (fresh) f.readText() else null
        if (text == null) {
            val got = fetch(RADAR_URL)
            if (got != null) {
                try {
                    f.writeText(got)
                } catch (e: Exception) {
                }
                text = got
            } else if (f.exists()) {
                text = f.readText()
            }
        }
        if (text != null) parseRadars(text)?.let { radars = it }
    }

    fun loadEvents() {
        val text = fetch(EVENTS_URL) ?: return
        parseEvents(text)?.let { events = it }
    }

    private fun parseRadars(text: String): List<Hazard>? = try {
        val feats = JSONObject(text).getJSONArray("features")
        val today = LocalDate.now()
        val out = ArrayList<Hazard>()
        for (i in 0 until feats.length()) {
            val ft = feats.optJSONObject(i) ?: continue
            val p = ft.optJSONObject("properties") ?: JSONObject()
            val end = p.optString("dateFinService", "").take(10)
            if (end.length == 10 && end != "null") {
                val ended = try { LocalDate.parse(end).isBefore(today) } catch (e: Exception) { false }
                if (ended) continue
            }
            val coords = ft.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            val lon = coords.optDouble(0, Double.NaN)
            val lat = coords.optDouble(1, Double.NaN)
            if (lat.isNaN() || lon.isNaN()) continue
            val type = p.optString("typeAppareil", "").lowercase()
            val kind = when {
                type.contains("mobile") -> HKind.MOBILE
                type.contains("radar") -> HKind.CAMERA
                else -> HKind.REDLIGHT
            }
            val title = when (kind) {
                HKind.MOBILE -> "Possible photo radar"
                HKind.REDLIGHT -> "Red-light camera ahead"
                else -> if (type.contains("feu")) "Speed and red-light camera" else "Speed camera ahead"
            }
            val sub = p.optString("description", "").ifBlank { p.optString("municipalite", "") }
            out += Hazard("cam$i", kind, title, clean(sub), doubleArrayOf(lat), doubleArrayOf(lon))
        }
        out
    } catch (e: Exception) {
        null
    }

    private fun parseEvents(text: String): List<Hazard>? = try {
        val root = JSONTokener(text).nextValue()
        val arr: JSONArray = when (root) {
            is JSONArray -> root
            is JSONObject -> root.optJSONArray("incidents") ?: root.optJSONArray("data") ?: JSONArray()
            else -> JSONArray()
        }
        val now = System.currentTimeMillis()
        val out = ArrayList<Hazard>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val start = time(o.optString("starttime"))
            val end = time(o.optString("endtime"))
            if (start != null && start > now + 3600_000L) continue
            if (end != null && end < now) continue

            val loc = o.optJSONObject("location")
            val pts = points(loc?.opt("polyline")) ?: continue
            if (pts.first.isEmpty()) continue

            val type = o.optString("type").uppercase()
            val sub = o.optString("subtype").uppercase()
            val (kind, title) = when {
                type.contains("CONSTRUCTION") -> HKind.CONSTRUCTION to "Construction ahead"
                type.contains("CLOSED") && sub.contains("LANE") -> HKind.CLOSED to "Lane closed ahead"
                type.contains("CLOSED") -> HKind.CLOSED to "Road closed ahead"
                else -> HKind.ROADWORK to "Roadwork ahead"
            }
            val street = loc?.optString("street").orEmpty()
            val desc = street.ifBlank { o.optString("description") }
            out += Hazard("ev" + o.optString("id", i.toString()), kind, title, clean(desc), pts.first, pts.second)
        }
        out
    } catch (e: Exception) {
        null
    }

    private fun clean(s: String) = s.replace(Regex("\\s+"), " ").trim().take(70)

    private fun time(s: String?): Long? {
        if (s.isNullOrBlank() || s == "null") return null
        return try {
            OffsetDateTime.parse(s).toInstant().toEpochMilli()
        } catch (e: Exception) {
            try {
                ZonedDateTime.parse(s).toInstant().toEpochMilli()
            } catch (e2: Exception) {
                null
            }
        }
    }

    /** CIFS polyline: "lat lon lat lon ..." (also accepts arrays, and lon/lat order). */
    private fun points(v: Any?): Pair<DoubleArray, DoubleArray>? {
        val nums = ArrayList<Double>()
        when (v) {
            is String -> v.split(Regex("[\\s,]+")).forEach { it.toDoubleOrNull()?.let(nums::add) }
            is JSONArray -> flatten(v, nums)
            else -> return null
        }
        if (nums.size < 2) return null
        val lonFirst = abs(nums[0]) > 60 // Montréal: lat ≈ 45, lon ≈ -73
        val n = nums.size / 2
        val lat = DoubleArray(n)
        val lon = DoubleArray(n)
        for (k in 0 until n) {
            val a = nums[2 * k]
            val b = nums[2 * k + 1]
            if (lonFirst) { lon[k] = a; lat[k] = b } else { lat[k] = a; lon[k] = b }
        }
        return lat to lon
    }

    private fun flatten(a: JSONArray, into: MutableList<Double>) {
        for (i in 0 until a.length()) {
            when (val x = a.opt(i)) {
                is JSONArray -> flatten(x, into)
                is Number -> into += x.toDouble()
                is String -> x.toDoubleOrNull()?.let(into::add)
            }
        }
    }

    /** Nearest hazard in front of you (within ~35° of your heading). */
    fun check(lat: Double, lon: Double, bearing: Float?, kmh: Int): RoadAlert? {
        if (bearing == null || kmh < 10) return null
        val res = FloatArray(2)
        var best: RoadAlert? = null
        for (list in listOf(radars, events)) {
            for (h in list) {
                val range = if (h.kind in CAMERAS) 600f else 800f
                for (i in h.lat.indices) {
                    if (abs(h.lat[i] - lat) > 0.012 || abs(h.lon[i] - lon) > 0.017) continue
                    Location.distanceBetween(lat, lon, h.lat[i], h.lon[i], res)
                    val d = res[0]
                    if (d > range) continue
                    val diff = abs(((res[1] - bearing + 540f) % 360f) - 180f)
                    if (diff > 35f && d > 60f) continue
                    val cur = best
                    if (cur == null || d < cur.meters) best = RoadAlert(h.id, h.kind, h.title, h.sub, d.toInt())
                }
            }
        }
        return best
    }
}
