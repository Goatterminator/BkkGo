package hu.bkkmenetrend.core

import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

val BUDAPEST: ZoneId = ZoneId.of("Europe/Budapest")

/** GTFS szolgáltatási nap kezdete: dél − 12 óra (nyári időszámítás váltásakor is helyes). */
fun serviceDayStartEpoch(epochDay: Int): Long =
    ZonedDateTime.of(LocalDate.ofEpochDay(epochDay.toLong()), LocalTime.NOON, BUDAPEST).minusHours(12).toEpochSecond()

fun nowServiceTime(nowEpochSec: Long = Instant.now().epochSecond): Pair<Int, Int> {
    val day = Instant.ofEpochSecond(nowEpochSec).atZone(BUDAPEST).toLocalDate().toEpochDay().toInt()
    return day to (nowEpochSec - serviceDayStartEpoch(day)).toInt()
}

/** Azonos nevű, egymáshoz közeli megállóhelyek csoportja (pl. „Deák Ferenc tér M” összes peronja). */
class StopGroup(
    val key: String,
    val name: String,
    val members: IntArray,
    val lat: Double,
    val lon: Double,
    val routes: IntArray,
    val modes: Set<Mode>,
    val wheelchair: Boolean,
)

class Departure(
    val stop: Int,
    val pattern: Int,
    val trip: Int,
    val pos: Int,
    val serviceDay: Int,
    val epochSec: Long,
    val tripId: String,
    val routeIndex: Int,
    val headsign: String,
    val isLastStop: Boolean,
    val wheelchair: Byte,
)

/** Betöltött menetrend + származtatott indexek (gyalogos átszállások, keresés, csoportok). */
class TransitIndex(val tt: Timetable) {
    val stops get() = tt.stops
    val grid = StopGrid(tt.stops.lat, tt.stops.lon)

    /** Gyalogos átszállási kapcsolatok: [cél, mp, cél, mp, ...] max. 400 m. */
    val transfers: Array<IntArray> = Array(tt.stops.size) { s ->
        val near = grid.near(tt.stops.lat[s], tt.stops.lon[s], 400.0)
        val out = IntArray((near.size - 1).coerceAtLeast(0) * 2)
        var k = 0
        for ((o, d) in near) if (o != s && k < out.size) { out[k++] = o; out[k++] = Geo.walkSeconds(d).coerceAtLeast(30) }
        if (k == out.size) out else out.copyOf(k)
    }

    /** Mintánként és pozíciónként a legkisebb/legnagyobb indulási eltolás (gyors járatkereséshez). */
    private val minOff: Array<IntArray>
    private val maxOff: Array<IntArray>

    init {
        minOff = Array(tt.patterns.size) { pi ->
            val p = tt.patterns[pi]; val n = p.stops.size
            IntArray(n) { pos -> var m = Int.MAX_VALUE; for (t in 0 until p.tripCount) m = minOf(m, tt.profiles[p.tripProfile[t]].dep[pos]); m }
        }
        maxOff = Array(tt.patterns.size) { pi ->
            val p = tt.patterns[pi]; val n = p.stops.size
            IntArray(n) { pos -> var m = 0; for (t in 0 until p.tripCount) m = maxOf(m, tt.profiles[p.tripProfile[t]].dep[pos]); m }
        }
    }

    val groups: List<StopGroup>
    val groupOfStop: IntArray

    init {
        // „Széll Kálmán tér” (metró) és „Széll Kálmán tér M” (felszíni) ugyanaz a hely az utas számára.
        val byName = HashMap<String, ArrayList<Int>>()
        for (s in 0 until tt.stops.size) byName.getOrPut(baseName(tt.stops.names[s])) { ArrayList() } += s
        val gs = ArrayList<StopGroup>()
        val gos = IntArray(tt.stops.size) { -1 }
        for ((_, list) in byName) {
            val remaining = list.sortedBy { tt.stops.ids[it] }.toMutableList()
            while (remaining.isNotEmpty()) {
                val first = remaining.removeAt(0)
                val cluster = arrayListOf(first)
                val it = remaining.iterator()
                while (it.hasNext()) {
                    val o = it.next()
                    if (cluster.any { c -> Geo.distance(tt.stops.lat[c], tt.stops.lon[c], tt.stops.lat[o], tt.stops.lon[o]) < 600 }) {
                        cluster += o; it.remove()
                    }
                }
                val members = cluster.toIntArray()
                val routes = members.flatMap { tt.stopRoutes[it].toList() }.distinct()
                    .sortedWith(compareBy({ tt.routes[it].sortOrder }, { tt.routes[it].shortName })).toIntArray()
                val display = members.map { tt.stops.names[it] }.groupingBy { it }.eachCount()
                    .entries.sortedWith(compareBy({ it.key.length }, { -it.value })).first().key
                val g = StopGroup(
                    key = "g:" + tt.stops.ids[first],
                    name = display,
                    members = members,
                    lat = members.map { tt.stops.lat[it] }.average(),
                    lon = members.map { tt.stops.lon[it] }.average(),
                    routes = routes,
                    modes = routes.map { tt.routes[it].mode }.toSortedSet(),
                    wheelchair = members.any { tt.stops.wheelchair[it].toInt() == 1 },
                )
                members.forEach { m -> gos[m] = gs.size }
                gs += g
            }
        }
        groups = gs
        groupOfStop = gos
    }

    val groupByKey: Map<String, StopGroup> by lazy { groups.associateBy { it.key } }
    private val normNames: Array<String> by lazy { Array(groups.size) { normalize(groups[it].name) } }

    fun groupOf(stop: Int): StopGroup = groups[groupOfStop[stop]]

    /** Megállócsoportok a közelben: (csoport, legközelebbi tagjuk távolsága méterben). */
    fun nearbyGroups(lat: Double, lon: Double, radius: Double, limit: Int = 40): List<Pair<StopGroup, Double>> {
        val seen = LinkedHashMap<Int, Double>()
        for ((s, d) in grid.near(lat, lon, radius)) {
            val g = groupOfStop[s]
            if (tt.stopPatterns[s].isEmpty()) continue
            if (g !in seen) seen[g] = d
        }
        return seen.entries.take(limit).map { groups[it.key] to it.value }
    }

    fun searchStops(query: String, limit: Int = 30): List<StopGroup> {
        val q = normalize(query).trim()
        if (q.isEmpty()) return emptyList()
        val scored = ArrayList<Pair<Int, Int>>()
        for (i in groups.indices) {
            if (groups[i].routes.isEmpty()) continue
            val n = normNames[i]
            val score = when {
                n == q -> 0
                n.startsWith(q) -> 1
                n.contains(" $q") || n.contains("($q") -> 2
                n.contains(q) -> 3
                else -> continue
            }
            scored += i to score
        }
        return scored.sortedWith(compareBy({ it.second }, { groups[it.first].name.length }, { -groups[it.first].routes.size }))
            .distinctBy { groups[it.first].name }
            .take(limit).map { groups[it.first] }
    }

    fun searchRoutes(query: String, limit: Int = 20): List<Int> {
        val q = normalize(query).trim()
        if (q.isEmpty()) return emptyList()
        return tt.routes.indices.filter { r ->
            val rt = tt.routes[r]
            normalize(rt.shortName).startsWith(q) || (q.length >= 3 && normalize(rt.longName).contains(q))
        }.sortedWith(compareBy({ if (normalize(tt.routes[it].shortName) == q) 0 else 1 }, { tt.routes[it].sortOrder }, { tt.routes[it].shortName }))
            .take(limit)
    }

    /** Aktív-e a szolgáltatás az adott (epoch) napon. */
    fun serviceActive(service: Int, epochDay: Int): Boolean = tt.services[service].activeOn(epochDay - tt.meta.startDay)

    fun coversDay(epochDay: Int) = epochDay in tt.meta.startDay..tt.meta.endDay

    /**
     * Menetrend szerinti indulások a megadott megállókból [fromEpoch, fromEpoch+window) időablakban.
     */
    fun departures(stopsIn: IntArray, fromEpoch: Long, windowSec: Int, limit: Int = 60, routeFilter: Int = -1): List<Departure> {
        val (today, _) = nowServiceTime(fromEpoch)
        val out = ArrayList<Departure>()
        for (day in today - 1..today + 1) {
            if (!coversDay(day)) continue
            val base = serviceDayStartEpoch(day)
            val lo = (fromEpoch - base).toInt()
            val hi = lo + windowSec
            if (hi < 0) continue
            for (s in stopsIn) {
                val sp = tt.stopPatterns[s]
                var k = 0
                while (k < sp.size) {
                    val pi = sp[k]; val pos = sp[k + 1]; k += 2
                    val p = tt.patterns[pi]
                    if (routeFilter >= 0 && p.routeIndex != routeFilter) continue
                    if (pos == p.stops.size - 1) continue // végállomáson nem indul
                    var t = lowerBound(p.tripStart, lo - maxOff[pi][pos])
                    while (t < p.tripCount && p.tripStart[t] + minOff[pi][pos] < hi) {
                        val dep = tt.tripDep(p, t, pos)
                        if (dep in lo until hi && serviceActive(p.tripService[t], day)) {
                            out += Departure(
                                s, pi, t, pos, day, base + dep, p.tripIds[t], p.routeIndex, p.headsign,
                                pos == p.stops.size - 1, p.tripWheelchair[t],
                            )
                        }
                        t++
                    }
                }
            }
        }
        out.sortBy { it.epochSec }
        return if (out.size > limit) out.subList(0, limit) else out
    }

    /** Járatkeresés: a legkorábbi indulás a minta `pos` pozícióján `time` után (lekérdezési nap másodpercei). */
    internal fun earliestTrip(pi: Int, pos: Int, time: Int, queryDay: Int, wheelchair: Boolean): Long {
        val p = tt.patterns[pi]
        var bestDep = Int.MAX_VALUE; var bestTrip = -1; var bestOff = 0
        for (off in -1..1) {
            val day = queryDay + off
            if (!coversDay(day)) continue
            val local = time - off * 86_400
            var t = lowerBound(p.tripStart, local - maxOff[pi][pos])
            while (t < p.tripCount) {
                val startLimit = if (bestDep == Int.MAX_VALUE) local + MAX_WAIT_SEC - minOff[pi][pos]
                else (bestDep - off * 86_400) - minOff[pi][pos]
                if (p.tripStart[t] > startLimit) break
                val dep = tt.tripDep(p, t, pos)
                if (dep >= local && (!wheelchair || p.tripWheelchair[t].toInt() == 1) && serviceActive(p.tripService[t], day)) {
                    val abs = dep + off * 86_400
                    if (abs < bestDep) { bestDep = abs; bestTrip = t; bestOff = off }
                }
                t++
            }
        }
        if (bestTrip < 0) return -1
        return (bestTrip.toLong() shl 32) or ((bestOff + 1).toLong() and 0xFFFFFFFFL)
    }

    companion object {
        /** Ennél többet nem várunk egy járatra (éjszaka ritka járatok miatt bőven). */
        const val MAX_WAIT_SEC = 3 * 3600

        fun lowerBound(a: IntArray, v: Int): Int {
            var lo = 0; var hi = a.size
            while (lo < hi) { val m = (lo + hi) ushr 1; if (a[m] < v) lo = m + 1 else hi = m }
            return lo
        }

        /** Megállónév a metró/HÉV jelölés nélkül (csoportosításhoz). */
        fun baseName(n: String): String = n.trim().removeSuffix(" M+H").removeSuffix(" M").removeSuffix(" H").trim()

        fun normalize(s: String): String {
            val n = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            val sb = StringBuilder(n.length)
            for (c in n) if (Character.getType(c) != Character.NON_SPACING_MARK.toInt()) sb.append(c)
            return sb.toString()
        }
    }
}

/** Menetrend alapján becsült járműhelyzet (NEM valós idejű). */
class EstimatedVehicle(val tripId: String, val routeIndex: Int, val lat: Double, val lon: Double, val bearing: Float)

/** Egy minta geometriája: vonal pontjai, kumulált távolság (m) és a megállók helye a vonal mentén. */
class PatternGeometry(val lat: DoubleArray, val lon: DoubleArray, val cum: DoubleArray, val stopDist: DoubleArray) {
    /** Pozíció és irány a vonal mentén `d` méternél. */
    fun at(d: Double): Triple<Double, Double, Float> {
        val n = cum.size
        if (n < 2) return Triple(lat.firstOrNull() ?: 0.0, lon.firstOrNull() ?: 0.0, 0f)
        val x = d.coerceIn(0.0, cum[n - 1])
        var lo = 0; var hi = n - 1
        while (hi - lo > 1) { val m = (lo + hi) ushr 1; if (cum[m] <= x) lo = m else hi = m }
        val seg = (cum[hi] - cum[lo]).takeIf { it > 0 } ?: 1.0
        val f = (x - cum[lo]) / seg
        val la = lat[lo] + (lat[hi] - lat[lo]) * f
        val lo2 = lon[lo] + (lon[hi] - lon[lo]) * f
        val dy = lat[hi] - lat[lo]; val dx = (lon[hi] - lon[lo]) * kotlin.math.cos(Math.toRadians(la))
        return Triple(la, lo2, ((Math.toDegrees(kotlin.math.atan2(dx, dy)) + 360.0) % 360.0).toFloat())
    }
}

private val geometryCache = java.util.concurrent.ConcurrentHashMap<Long, PatternGeometry>()

/** A minta geometriája (útvonal-geometria, ha van; különben a megállókat köti össze), gyorsítótárazva. */
fun TransitIndex.geometry(pi: Int): PatternGeometry = geometryCache.getOrPut((System.identityHashCode(tt).toLong() shl 32) or pi.toLong()) {
    val p = tt.patterns[pi]
    val shape = if (p.shapeIndex >= 0) tt.shapes.getOrNull(p.shapeIndex) else null
    val la: DoubleArray; val lo: DoubleArray
    if (shape != null && shape.latE6.size >= 2) {
        la = DoubleArray(shape.latE6.size) { shape.latE6[it] / 1e6 }; lo = DoubleArray(shape.lonE6.size) { shape.lonE6[it] / 1e6 }
    } else {
        la = DoubleArray(p.stops.size) { tt.stops.lat[p.stops[it]] }; lo = DoubleArray(p.stops.size) { tt.stops.lon[p.stops[it]] }
    }
    val cum = DoubleArray(la.size)
    for (i in 1 until la.size) cum[i] = cum[i - 1] + Geo.distance(la[i - 1], lo[i - 1], la[i], lo[i])
    // megállók vetítése a vonalra (sorrendben haladva)
    val sd = DoubleArray(p.stops.size)
    var from = 0
    for (k in p.stops.indices) {
        val s = p.stops[k]; var best = from; var bd = Double.MAX_VALUE
        val limit = if (k == p.stops.size - 1) la.size else minOf(la.size, from + 400)
        for (i in from until limit) {
            val d = (la[i] - tt.stops.lat[s]).let { it * it } + ((lo[i] - tt.stops.lon[s]) * 0.68).let { it * it }
            if (d < bd) { bd = d; best = i }
        }
        sd[k] = cum[best]; from = best
    }
    for (k in 1 until sd.size) if (sd[k] < sd[k - 1]) sd[k] = sd[k - 1]
    PatternGeometry(la, lo, cum, sd)
}

private val maxDurationCache = java.util.concurrent.ConcurrentHashMap<Long, Int>()
private fun TransitIndex.maxDuration(pi: Int): Int = maxDurationCache.getOrPut((System.identityHashCode(tt).toLong() shl 32) or pi.toLong()) {
    val p = tt.patterns[pi]; var m = 0
    for (t in 0 until p.tripCount) m = maxOf(m, tt.profiles[p.tripProfile[t]].arr.last())
    m
}

/**
 * Az adott pillanatban menetrend szerint úton lévő járatok becsült helyzete, az útvonal
 * geometriája mentén interpolálva (megállóban a menetrend szerinti ideig áll). NEM valós idejű.
 * `bbox`: (minLat, minLon, maxLat, maxLon) — csak az ebbe eső minták számítódnak.
 */
fun TransitIndex.estimatedPositions(
    nowEpoch: Long,
    bbox: DoubleArray? = null,
    routeFilter: (Route) -> Boolean,
): List<EstimatedVehicle> {
    val nowSec = nowEpoch
    val (today, _) = nowServiceTime(nowSec)
    val out = ArrayList<EstimatedVehicle>()
    val frac = (System.currentTimeMillis() % 1000) / 1000.0
    for (pi in tt.patterns.indices) {
        val p = tt.patterns[pi]
        if (!routeFilter(tt.routes[p.routeIndex])) continue
        val n = p.stops.size
        if (n < 2) continue
        if (bbox != null) {
            var inside = false
            for (s in p.stops) if (tt.stops.lat[s] in bbox[0]..bbox[2] && tt.stops.lon[s] in bbox[1]..bbox[3]) { inside = true; break }
            if (!inside) continue
        }
        var geo: PatternGeometry? = null
        for (day in today - 1..today) {
            if (!coversDay(day)) continue
            val t = (nowSec - serviceDayStartEpoch(day)) + frac
            var trip = TransitIndex.lowerBound(p.tripStart, (t - maxDuration(pi) - 1).toInt())
            while (trip < p.tripCount) {
                val start = p.tripStart[trip]
                if (start > t) break
                val prof = tt.profiles[p.tripProfile[trip]]
                val end = start + prof.arr[n - 1]
                if (t <= end && serviceActive(p.tripService[trip], day)) {
                    var i = 0
                    while (i < n - 1 && start + prof.arr[i + 1] <= t) i++
                    val g = geo ?: geometry(pi).also { geo = it }
                    val dep = start + prof.dep[i]
                    val d = if (i >= n - 1 || t <= dep) g.stopDist[i] else {
                        val arr = start + prof.arr[i + 1]
                        val f = ((t - dep) / (arr - dep).coerceAtLeast(1)).coerceIn(0.0, 1.0)
                        // finom gyorsulás/lassulás a megállók között
                        val eased = f * f * (3 - 2 * f)
                        g.stopDist[i] + (g.stopDist[i + 1] - g.stopDist[i]) * eased
                    }
                    val (la, lo, b) = g.at(d)
                    if (bbox == null || (la in bbox[0]..bbox[2] && lo in bbox[1]..bbox[3]))
                        out += EstimatedVehicle(p.tripIds[trip], p.routeIndex, la, lo, b)
                }
                trip++
            }
        }
    }
    return out
}
