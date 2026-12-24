package com.cardash

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Station(val id: String, val name: String, val url: String, val favicon: String, val tags: String)

/** Free station directory: radio-browser.info (no account, no key). */
object RadioBrowser {
    private val SERVERS = listOf("de1", "nl1", "at1", "fi1", "all")

    private fun get(path: String): JSONArray? {
        for (s in SERVERS) {
            try {
                val c = URL("https://$s.api.radio-browser.info$path").openConnection() as HttpURLConnection
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                c.setRequestProperty("User-Agent", "CarDash/1.0")
                try {
                    if (c.responseCode in 200..299) {
                        return JSONArray(c.inputStream.bufferedReader().use { it.readText() })
                    }
                } finally {
                    c.disconnect()
                }
            } catch (e: Exception) {
                // try the next server
            }
        }
        return null
    }

    private fun parse(a: JSONArray?): List<Station> {
        if (a == null) return emptyList()
        val out = ArrayList<Station>()
        val seen = HashSet<String>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val name = o.optString("name").trim().replace(Regex("\\s+"), " ")
            val url = o.optString("url_resolved").ifBlank { o.optString("url") }
            if (name.isBlank() || url.isBlank() || !seen.add(name.lowercase())) continue
            out += Station(o.optString("stationuuid"), name.take(60), url, o.optString("favicon"), o.optString("tags").take(60))
        }
        return out
    }

    fun punjabi(): List<Station> =
        parse(get("/json/stations/search?language=punjabi&hidebroken=true&order=clickcount&reverse=true&limit=40"))

    fun search(q: String): List<Station> =
        parse(get("/json/stations/search?name=" + URLEncoder.encode(q, "UTF-8") + "&hidebroken=true&order=clickcount&reverse=true&limit=30"))
}

/** Built-in internet radio player (runs in RadioService). */
object Radio {
    @Volatile var player: ExoPlayer? = null
    private var pending: (() -> Unit)? = null

    fun attach(p: ExoPlayer) {
        player = p
        pending?.invoke()
        pending = null
    }

    fun detach() {
        player = null
    }

    private fun item(s: Station): MediaItem = MediaItem.Builder()
        .setMediaId(s.id.ifBlank { s.url })
        .setUri(s.url)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(s.name)
                .setArtist(s.name)
                .setStation(s.name)
                .setArtworkUri(s.favicon.takeIf { it.startsWith("http") }?.let { Uri.parse(it) })
                .build()
        )
        .build()

    /** Play station [index] of [list]; next/previous move through the list. Call on the main thread. */
    fun play(ctx: Context, list: List<Station>, index: Int) {
        if (list.isEmpty()) return
        val action = {
            player?.let { p ->
                p.setMediaItems(list.map { item(it) }, index.coerceIn(0, list.size - 1), C.TIME_UNSET)
                p.prepare()
                p.play()
            }
            Unit
        }
        if (player != null) action() else {
            pending = action
            ctx.startService(Intent(ctx, RadioService::class.java))
        }
    }

    /** Play one station, keeping your presets as next/previous. */
    fun playStation(ctx: Context, s: Station) {
        val presets = Prefs.radioPresets(ctx)
        val i = presets.indexOfFirst { it.url == s.url }
        if (i >= 0) play(ctx, presets, i) else play(ctx, listOf(s) + presets, 0)
    }

    fun stop() {
        player?.pause()
    }
}

fun stationsToJson(list: List<Station>): String {
    val a = JSONArray()
    list.forEach {
        a.put(JSONObject().put("id", it.id).put("n", it.name).put("u", it.url).put("f", it.favicon).put("t", it.tags))
    }
    return a.toString()
}

fun stationsFromJson(s: String?): List<Station> = try {
    val a = JSONArray(s ?: "[]")
    (0 until a.length()).mapNotNull { i ->
        a.optJSONObject(i)?.let { Station(it.optString("id"), it.optString("n"), it.optString("u"), it.optString("f"), it.optString("t")) }
    }.filter { it.url.isNotBlank() }
} catch (e: Exception) {
    emptyList()
}
