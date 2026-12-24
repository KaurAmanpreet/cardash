package com.cardash

import android.content.Context
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor

/**
 * Montréal's official posted speed limits (Ville de Montréal, CC BY 4.0), packed into the app at build time.
 * Covers City of Montréal streets only. Works offline.
 */
object MtlLimits {
    private const val CELL = 0.004 // ≈ 450 m

    private class Seg(val limit: Int, val lat: DoubleArray, val lon: DoubleArray)

    @Volatile private var segs: Array<Seg> = emptyArray()
    @Volatile private var grid: HashMap<Long, IntArray> = HashMap()
    @Volatile private var loaded = false
    @Volatile var status: String = "Montréal list not loaded yet"

    private fun key(la: Int, lo: Int): Long = (la.toLong() shl 32) or (lo.toLong() and 0xffffffffL)

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        try {
            val bytes = ctx.assets.open("mtl_limits.bin").use { it.readBytes() }
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            if (b.get().toInt() != 'M'.code || b.get().toInt() != 'T'.code || b.get().toInt() != 'L'.code || b.get().toInt() != '1'.code) {
                status = "Montréal list unreadable"
                return
            }
            val count = b.int
            val list = ArrayList<Seg>(count)
            val cells = HashMap<Long, MutableList<Int>>()
            repeat(count) { idx ->
                val limit = b.get().toInt() and 0xff
                val n = b.short.toInt() and 0xffff
                val lat = DoubleArray(n)
                val lon = DoubleArray(n)
                for (k in 0 until n) {
                    lat[k] = b.int / 1e5
                    lon[k] = b.int / 1e5
                }
                list += Seg(limit, lat, lon)
                val seen = HashSet<Long>()
                for (k in 0 until n) {
                    val kk = key(floor(lat[k] / CELL).toInt(), floor(lon[k] / CELL).toInt())
                    if (seen.add(kk)) cells.getOrPut(kk) { ArrayList() }.add(idx)
                }
            }
            segs = list.toTypedArray()
            grid = HashMap(cells.mapValues { it.value.toIntArray() })
            status = "Montréal official list: ${"%,d".format(count)} street segments"
        } catch (e: Exception) {
            status = "Montréal list not included in this build"
        }
    }

    /** Posted limit of the City of Montréal street you're on, or null. */
    fun current(lat: Double, lon: Double, heading: Float?): Int? {
        val all = segs
        if (all.isEmpty()) return null
        val cla = floor(lat / CELL).toInt()
        val clo = floor(lon / CELL).toInt()
        var best: Seg? = null
        var bestD = Double.MAX_VALUE
        val checked = HashSet<Int>()
        for (dla in -1..1) for (dlo in -1..1) {
            val ids = grid[key(cla + dla, clo + dlo)] ?: continue
            for (id in ids) {
                if (!checked.add(id)) continue
                val s = all[id]
                for (i in 0 until s.lat.size - 1) {
                    val d = SpeedLimits.distToSegment(lat, lon, s.lat[i], s.lon[i], s.lat[i + 1], s.lon[i + 1])
                    if (d > 25.0) continue
                    if (heading != null) {
                        val b = SpeedLimits.bearing(s.lat[i], s.lon[i], s.lat[i + 1], s.lon[i + 1])
                        var diff = abs(((b - heading + 540.0) % 360.0) - 180.0)
                        if (diff > 90.0) diff = 180.0 - diff
                        if (diff > 40.0) continue
                    }
                    if (d < bestD) {
                        bestD = d
                        best = s
                    }
                }
            }
        }
        return best?.limit
    }
}
