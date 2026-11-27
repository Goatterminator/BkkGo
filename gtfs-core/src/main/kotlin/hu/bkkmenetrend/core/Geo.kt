package hu.bkkmenetrend.core

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double)

object Geo {
    private const val R = 6_371_000.0

    fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).let { it * it } +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).let { it * it }
        return 2 * R * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /** Gyalogos idő másodpercben, kerülőfaktorral (utcahálózat ~1,3× légvonal). */
    fun walkSeconds(meters: Double, speedMps: Double = 1.25): Int = (meters * 1.3 / speedMps).toInt()

    /** Douglas–Peucker egyszerűsítés; a megtartott pontok indexeit adja vissza. */
    fun simplify(latE6: IntArray, lonE6: IntArray, toleranceMeters: Double): IntArray {
        val n = latE6.size
        if (n <= 2) return IntArray(n) { it }
        val keep = BooleanArray(n); keep[0] = true; keep[n - 1] = true
        val lat0 = latE6[0] / 1e6
        val mLat = 111_320.0
        val mLon = 111_320.0 * cos(Math.toRadians(lat0))
        val stack = ArrayDeque<IntArray>()
        stack.addLast(intArrayOf(0, n - 1))
        while (stack.isNotEmpty()) {
            val (a, b) = stack.removeLast()
            val ax = lonE6[a] / 1e6 * mLon; val ay = latE6[a] / 1e6 * mLat
            val bx = lonE6[b] / 1e6 * mLon; val by = latE6[b] / 1e6 * mLat
            val dx = bx - ax; val dy = by - ay
            val len2 = dx * dx + dy * dy
            var maxD = -1.0; var idx = -1
            for (i in a + 1 until b) {
                val px = lonE6[i] / 1e6 * mLon; val py = latE6[i] / 1e6 * mLat
                val d = if (len2 == 0.0) sqrt((px - ax) * (px - ax) + (py - ay) * (py - ay)) else {
                    val t = (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0.0, 1.0)
                    val qx = ax + t * dx; val qy = ay + t * dy
                    sqrt((px - qx) * (px - qx) + (py - qy) * (py - qy))
                }
                if (d > maxD) { maxD = d; idx = i }
            }
            if (maxD > toleranceMeters && idx > 0) {
                keep[idx] = true
                stack.addLast(intArrayOf(a, idx)); stack.addLast(intArrayOf(idx, b))
            }
        }
        return (0 until n).filter { keep[it] }.toIntArray()
    }
}

/** Egyszerű rács alapú térbeli index a megállókhoz (gyors közelségi keresés). */
class StopGrid(private val lat: DoubleArray, private val lon: DoubleArray, private val cellDeg: Double = 0.005) {
    private val cells = HashMap<Long, IntArray>()

    init {
        val tmp = HashMap<Long, ArrayList<Int>>()
        for (i in lat.indices) tmp.getOrPut(key(lat[i], lon[i])) { ArrayList() } += i
        tmp.forEach { (k, v) -> cells[k] = v.toIntArray() }
    }

    private fun cell(v: Double) = Math.floor(v / cellDeg).toLong()
    private fun key(la: Double, lo: Double) = (cell(la) shl 32) xor (cell(lo) and 0xFFFFFFFFL)

    /** Megállók `radius` méteren belül, távolság szerint növekvő sorrendben: (index, méter). */
    fun near(la: Double, lo: Double, radius: Double): List<Pair<Int, Double>> {
        val dLat = radius / 111_320.0
        val dLon = radius / (111_320.0 * cos(Math.toRadians(la)))
        val out = ArrayList<Pair<Int, Double>>()
        var cy = cell(la - dLat)
        while (cy <= cell(la + dLat)) {
            var cx = cell(lo - dLon)
            while (cx <= cell(lo + dLon)) {
                cells[(cy shl 32) xor (cx and 0xFFFFFFFFL)]?.forEach { i ->
                    if (abs(lat[i] - la) <= dLat && abs(lon[i] - lo) <= dLon) {
                        val d = Geo.distance(la, lo, lat[i], lon[i])
                        if (d <= radius) out += i to d
                    }
                }
                cx++
            }
            cy++
        }
        out.sortBy { it.second }
        return out
    }
}
