package com.cardash

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.abs

data class Trip(val dest: String, val label: String, val dow: Int, val hour: Int, val time: Long)

/** Everything CarDash remembers. Stays on the phone only. */
object Prefs {
    const val DEFAULT_OFFICE = "8750 Chemin de la Côte-de-Liesse, Montréal, QC"

    private fun sp(c: Context) = c.getSharedPreferences("cardash", Context.MODE_PRIVATE)

    fun home(c: Context): String = sp(c).getString("home", "") ?: ""
    fun office(c: Context): String = sp(c).getString("office", DEFAULT_OFFICE) ?: DEFAULT_OFFICE
    fun carAddress(c: Context): String? = sp(c).getString("car_addr", null)
    fun carName(c: Context): String? = sp(c).getString("car_name", null)

    fun radioPresets(c: Context): List<Station> = stationsFromJson(sp(c).getString("radio_presets", "[]"))
    fun saveRadioPresets(c: Context, list: List<Station>) =
        sp(c).edit().putString("radio_presets", stationsToJson(list.take(6))).apply()

    fun alertSound(c: Context): Boolean = sp(c).getBoolean("alert_sound", true)
    fun setAlertSound(c: Context, on: Boolean) = sp(c).edit().putBoolean("alert_sound", on).apply()

    fun saveAddresses(c: Context, home: String, office: String) {
        sp(c).edit().putString("home", home.trim()).putString("office", office.trim()).apply()
    }

    fun saveCar(c: Context, address: String?, name: String?) {
        sp(c).edit().putString("car_addr", address).putString("car_name", name).apply()
    }

    fun trips(c: Context): List<Trip> {
        val arr = try {
            JSONArray(sp(c).getString("trips", "[]"))
        } catch (e: Exception) {
            JSONArray()
        }
        val out = ArrayList<Trip>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val d = o.optString("d")
            if (d.isBlank() || Actions.mediaCommand(d) != null) continue
            out += Trip(d, o.optString("l", d), o.optInt("w"), o.optInt("h"), o.optLong("t"))
        }
        return out
    }

    fun recordTrip(c: Context, dest: String, label: String) {
        val cal = Calendar.getInstance()
        val list = (trips(c) + Trip(
            dest, label,
            cal.get(Calendar.DAY_OF_WEEK), cal.get(Calendar.HOUR_OF_DAY),
            System.currentTimeMillis(),
        )).takeLast(200)
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("d", it.dest).put("l", it.label)
                    .put("w", it.dow).put("h", it.hour).put("t", it.time)
            )
        }
        sp(c).edit().putString("trips", arr.toString()).apply()
    }

    fun recent(c: Context, n: Int = 3): List<Trip> =
        trips(c).asReversed().distinctBy { it.dest.lowercase() }.take(n)

    /** "Heading to Office?" — a place you went at least twice around this hour on this kind of day. */
    fun suggestion(c: Context): Trip? {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val weekend = isWeekend(cal.get(Calendar.DAY_OF_WEEK))
        val best = trips(c)
            .filter { isWeekend(it.dow) == weekend && abs(it.hour - hour) <= 1 }
            .groupBy { it.dest.lowercase() }
            .maxByOrNull { it.value.size } ?: return null
        return if (best.value.size >= 2) best.value.last() else null
    }

    private fun isWeekend(dow: Int) = dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
}
