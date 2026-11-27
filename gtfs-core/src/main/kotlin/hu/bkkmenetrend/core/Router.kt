package hu.bkkmenetrend.core

/** Útvonaltervezési végpont: koordináta, opcionálisan megállócsoporttal. */
data class Place(
    val name: String,
    val lat: Double,
    val lon: Double,
    val stopGroupKey: String? = null,
)

data class RoutingRequest(
    val from: Place,
    val to: Place,
    /** Lekérdezési nap (epoch day, Budapest). */
    val day: Int,
    /** Másodperc a nap kezdetétől (szolgáltatási nap). */
    val timeSec: Int,
    val arriveBy: Boolean = false,
    /** Csak akadálymentes megállók és járművek. */
    val wheelchair: Boolean = false,
    val maxWalkMeters: Double = 900.0,
    val maxTransfers: Int = 4,
    val maxResults: Int = 5,
    /** Gyaloglási sebesség m/s (akadálymentes módban lassabb). */
    val walkSpeed: Double = if (wheelchair) 1.0 else 1.25,
)

sealed class Leg {
    abstract val depSec: Int
    abstract val arrSec: Int
    val durationSec get() = arrSec - depSec
}

data class WalkLeg(
    val fromName: String, val fromLat: Double, val fromLon: Double,
    val toName: String, val toLat: Double, val toLon: Double,
    val meters: Int,
    override val depSec: Int, override val arrSec: Int,
    val fromStop: Int = -1, val toStop: Int = -1,
) : Leg()

data class TransitLeg(
    val pattern: Int,
    val trip: Int,
    val boardPos: Int,
    val alightPos: Int,
    /** A járat szolgáltatási napja (epoch day). */
    val serviceDay: Int,
    val tripId: String,
    val routeIndex: Int,
    val headsign: String,
    val boardStop: Int,
    val alightStop: Int,
    override val depSec: Int, override val arrSec: Int,
) : Leg() {
    val stopCount get() = alightPos - boardPos
}

/** Egy útvonalterv. Az idők a lekérdezési nap kezdetétől mért másodpercek. */
data class Journey(val day: Int, val legs: List<Leg>) {
    val depSec get() = legs.first().depSec
    val arrSec get() = legs.last().arrSec
    val durationSec get() = arrSec - depSec
    val transitLegs get() = legs.filterIsInstance<TransitLeg>()
    val transfers get() = (transitLegs.size - 1).coerceAtLeast(0)
    val walkSec get() = legs.filterIsInstance<WalkLeg>().sumOf { it.durationSec }
    val walkMeters get() = legs.filterIsInstance<WalkLeg>().sumOf { it.meters }
    /** Várakozás megállókban (átszálláskor). */
    val waitSec: Int get() {
        var w = 0
        for (i in 1 until legs.size) w += (legs[i].depSec - legs[i - 1].arrSec).coerceAtLeast(0)
        return w
    }
    val signature get() = transitLegs.joinToString("|") { "${it.tripId}:${it.boardStop}:${it.alightStop}" }
}

/**
 * RAPTOR (Round-bAsed Public Transit Optimized Router) megvalósítás teljesen offline
 * futtatáshoz. Körönként egy újabb átszállást enged; az eredmény Pareto-optimális
 * (érkezési idő × átszállások száma).
 */
class Router(private val idx: TransitIndex) {
    private val tt = idx.tt
    private val n = tt.stops.size

    companion object {
        /** Átszálláskor minimum ennyi idő kell a következő járművig. */
        const val MIN_TRANSFER_SLACK = 60
        private const val INF = Int.MAX_VALUE / 2
        private const val L_NONE = 0
        private const val L_ACCESS = 1
        private const val L_TRANSIT = 2
        private const val L_WALK = 3
    }

    private class Access(val stop: Int, val sec: Int, val meters: Int)

    private fun accessStops(place: Place, req: RoutingRequest): List<Access> {
        val out = LinkedHashMap<Int, Access>()
        place.stopGroupKey?.let { key ->
            idx.groupByKey[key]?.members?.forEach { out[it] = Access(it, 0, 0) }
        }
        val near = idx.grid.near(place.lat, place.lon, req.maxWalkMeters)
        var added = 0
        for ((s, d) in near) {
            if (tt.stopPatterns[s].isEmpty()) continue
            if (req.wheelchair && tt.stops.wheelchair[s].toInt() != 1) continue
            if (s !in out) { out[s] = Access(s, Geo.walkSeconds(d, req.walkSpeed), d.toInt()); added++ }
            if (added >= 60) break
        }
        if (req.wheelchair) out.keys.removeAll { tt.stops.wheelchair[it].toInt() != 1 }
        return out.values.toList()
    }

    fun plan(req: RoutingRequest): List<Journey> {
        val access = accessStops(req.from, req)
        val egress = accessStops(req.to, req)
        val results = ArrayList<Journey>()

        val directMeters = Geo.distance(req.from.lat, req.from.lon, req.to.lat, req.to.lon)
        val directWalk = Geo.walkSeconds(directMeters, req.walkSpeed)

        if (access.isNotEmpty() && egress.isNotEmpty()) {
            // Egymás utáni keresések: mindig az előző legkorábbi indulás utánról.
            fun scan(start: Int, maxIter: Int, done: (List<Journey>) -> Boolean) {
                var t = start
                repeat(maxIter) {
                    val found = raptor(req, access, egress, t)
                    if (found.isEmpty()) return
                    found.forEach { j -> if (results.none { it.signature == j.signature }) results += j }
                    if (done(found)) return
                    val firstLeave = found.minOf { j ->
                        val walk = (j.legs.first() as? WalkLeg)?.durationSec ?: 0
                        j.transitLegs.first().depSec - walk - MIN_TRANSFER_SLACK
                    }
                    t = maxOf(t + 60, firstLeave + 60)
                }
            }
            if (!req.arriveBy) {
                scan(req.timeSec, req.maxResults + 2) { results.size >= req.maxResults + 2 }
            } else {
                // Érkezési időre: korábbról indulva előre haladunk, amíg túl nem lépjük a határidőt.
                // A legkésőbbi még megfelelő indulást bináris kereséssel keressük (az érkezés monoton).
                var lo = req.timeSec - 180 * 60; var hi = req.timeSec
                while (hi - lo > 60) {
                    val mid = (lo + hi) / 2
                    val ok = raptor(req, access, egress, mid).any { it.arrSec <= req.timeSec }
                    if (ok) lo = mid else hi = mid
                }
                scan(lo - 30 * 60, 20) { found -> found.all { it.arrSec > req.timeSec } }
                results.removeAll { it.arrSec > req.timeSec }
            }
        }

        // Gyalogos alternatíva, ha belátható távolságban van a cél.
        if (directMeters <= 1_500) {
            val dep = if (req.arriveBy) req.timeSec - directWalk else req.timeSec
            results += Journey(req.day, listOf(WalkLeg(
                req.from.name, req.from.lat, req.from.lon, req.to.name, req.to.lat, req.to.lon,
                (directMeters * 1.3).toInt(), dep, dep + directWalk,
            )))
        }

        // Dominált tervek elhagyása: aki később indul, korábban ér és nem száll át többet, az nyer.
        val pruned = results.filter { a ->
            results.none { b ->
                b !== a && b.depSec >= a.depSec && b.arrSec <= a.arrSec && b.transfers <= a.transfers &&
                    b.walkSec <= a.walkSec + 120 &&
                    (b.depSec > a.depSec || b.arrSec < a.arrSec || b.transfers < a.transfers)
            }
        }
        return if (req.arriveBy) {
            pruned.sortedWith(compareByDescending<Journey> { it.depSec }.thenBy { it.transfers }).take(req.maxResults)
                .sortedBy { it.depSec }
        } else {
            pruned.sortedWith(compareBy<Journey> { it.arrSec }.thenBy { it.transfers })
                .take(req.maxResults).sortedBy { it.depSec }
        }
    }

    private fun raptor(req: RoutingRequest, access: List<Access>, egress: List<Access>, t0: Int): List<Journey> {
        val k = req.maxTransfers + 1
        val tau = Array(k + 1) { IntArray(n) { INF } }
        val best = IntArray(n) { INF }
        val lType = Array(k + 1) { ByteArray(n) }
        val lA = Array(k + 1) { IntArray(n) }   // tranzit: minta | séta: honnan
        val lB = Array(k + 1) { IntArray(n) }   // tranzit: járat | séta: idő
        val lC = Array(k + 1) { IntArray(n) }   // tranzit: felszállási pozíció
        val lD = Array(k + 1) { IntArray(n) }   // tranzit: leszállási pozíció
        val lE = Array(k + 1) { IntArray(n) }   // tranzit: napeltolás
        val egressSec = IntArray(n) { -1 }
        egress.forEach { egressSec[it.stop] = it.sec }

        var marked = BooleanArray(n)
        for (a in access) {
            val t = t0 + a.sec
            if (t < tau[0][a.stop]) {
                tau[0][a.stop] = t; best[a.stop] = t; lType[0][a.stop] = L_ACCESS.toByte(); lB[0][a.stop] = a.sec
                lA[0][a.stop] = a.meters
                marked[a.stop] = true
            }
        }
        var bestTarget = INF
        val roundBest = IntArray(k + 1) { INF }
        val roundStop = IntArray(k + 1) { -1 }

        val queue = IntArray(tt.patterns.size) { -1 }
        for (round in 1..k) {
            // 1) érintett minták gyűjtése
            java.util.Arrays.fill(queue, -1)
            var any = false
            for (s in 0 until n) if (marked[s]) {
                val sp = tt.stopPatterns[s]
                var j = 0
                while (j < sp.size) {
                    val pi = sp[j]; val pos = sp[j + 1]
                    if (queue[pi] < 0 || pos < queue[pi]) queue[pi] = pos
                    j += 2; any = true
                }
            }
            if (!any) break
            val newMarked = BooleanArray(n)
            val prev = tau[round - 1]
            val cur = tau[round]
            // 2) minták bejárása
            for (pi in queue.indices) {
                val startPos = queue[pi]
                if (startPos < 0) continue
                val p = tt.patterns[pi]
                var trip = -1; var off = 0; var boardPos = -1
                for (pos in startPos until p.stops.size) {
                    val s = p.stops[pos]
                    if (trip >= 0) {
                        val arr = tt.tripArr(p, trip, pos) + off * 86_400
                        val canAlight = !req.wheelchair || tt.stops.wheelchair[s].toInt() == 1
                        if (canAlight && arr < minOf(best[s], bestTarget) && arr < cur[s]) {
                            cur[s] = arr; best[s] = arr
                            lType[round][s] = L_TRANSIT.toByte(); lA[round][s] = pi; lB[round][s] = trip
                            lC[round][s] = boardPos; lD[round][s] = pos; lE[round][s] = off
                            newMarked[s] = true
                        }
                    }
                    val ready = prev[s]
                    if (ready < INF && pos < p.stops.size - 1) {
                        val canBoard = !req.wheelchair || tt.stops.wheelchair[s].toInt() == 1
                        val slack = if (round > 1) MIN_TRANSFER_SLACK else 0
                        val curDep = if (trip >= 0) tt.tripDep(p, trip, pos) + off * 86_400 else INF
                        if (canBoard && ready + slack <= curDep) {
                            val r = idx.earliestTrip(pi, pos, ready + slack, req.day, req.wheelchair)
                            if (r >= 0) {
                                val nt = (r ushr 32).toInt(); val no = (r and 0xFFFFFFFFL).toInt() - 1
                                val dep = tt.tripDep(p, nt, pos) + no * 86_400
                                if (dep < curDep || trip < 0) { trip = nt; off = no; boardPos = pos }
                            }
                        }
                    }
                }
            }
            // 3) gyalogos átszállások
            val transit = newMarked.copyOf()
            for (s in 0 until n) if (transit[s]) {
                val tr = idx.transfers[s]
                var j = 0
                while (j < tr.size) {
                    val o = tr[j]; val sec = (tr[j + 1] * 1.25 / req.walkSpeed).toInt(); j += 2
                    if (req.wheelchair && tt.stops.wheelchair[o].toInt() != 1) continue
                    val t = cur[s] + sec
                    if (t < minOf(best[o], bestTarget) && t < cur[o]) {
                        cur[o] = t; best[o] = t
                        lType[round][o] = L_WALK.toByte(); lA[round][o] = s; lB[round][o] = sec
                        newMarked[o] = true
                    }
                }
            }
            // 4) cél ellenőrzése
            for (s in 0 until n) if (newMarked[s] && egressSec[s] >= 0) {
                val t = cur[s] + egressSec[s]
                if (t < roundBest[round]) { roundBest[round] = t; roundStop[round] = s }
            }
            if (roundBest[round] < bestTarget) bestTarget = roundBest[round]
            marked = newMarked
        }

        val journeys = ArrayList<Journey>()
        var prevBest = INF
        for (round in 1..k) {
            if (roundStop[round] < 0 || roundBest[round] >= prevBest) continue
            prevBest = roundBest[round]
            reconstruct(req, round, roundStop[round], egressSec[roundStop[round]], tau, lType, lA, lB, lC, lD, lE, t0)
                ?.let { journeys += it }
        }
        return journeys
    }

    private fun reconstruct(
        req: RoutingRequest, roundIn: Int, target: Int, egressWalk: Int,
        tau: Array<IntArray>, lType: Array<ByteArray>, lA: Array<IntArray>, lB: Array<IntArray>,
        lC: Array<IntArray>, lD: Array<IntArray>, lE: Array<IntArray>, t0: Int,
    ): Journey? {
        val legs = ArrayList<Leg>()
        var round = roundIn
        var s = target
        var guard = 0
        while (guard++ < 40) {
            when (lType[round][s].toInt()) {
                L_TRANSIT -> {
                    val pi = lA[round][s]; val trip = lB[round][s]; val bp = lC[round][s]; val ap = lD[round][s]; val off = lE[round][s]
                    val p = tt.patterns[pi]
                    legs += TransitLeg(
                        pi, trip, bp, ap, req.day + off, p.tripIds[trip], p.routeIndex, p.headsign,
                        p.stops[bp], p.stops[ap],
                        tt.tripDep(p, trip, bp) + off * 86_400, tt.tripArr(p, trip, ap) + off * 86_400,
                    )
                    s = p.stops[bp]; round -= 1
                }
                L_WALK -> {
                    val from = lA[round][s]; val sec = lB[round][s]
                    val st = tt.stops
                    legs += WalkLeg(
                        st.names[from], st.lat[from], st.lon[from], st.names[s], st.lat[s], st.lon[s],
                        (Geo.distance(st.lat[from], st.lon[from], st.lat[s], st.lon[s]) * 1.3).toInt(),
                        tau[round][s] - sec, tau[round][s], from, s,
                    )
                    s = from
                }
                L_ACCESS -> {
                    if (round != 0) return null
                    val st = tt.stops
                    val sec = lB[0][s]
                    if (sec > 0 || lA[0][s] > 0) legs += WalkLeg(
                        req.from.name, req.from.lat, req.from.lon, st.names[s], st.lat[s], st.lon[s],
                        (lA[0][s] * 1.3).toInt(), t0, t0 + sec, -1, s,
                    )
                    break
                }
                else -> return null
            }
        }
        legs.reverse()
        if (legs.none { it is TransitLeg }) return null
        // Utolsó gyaloglás a célig
        val last = legs.last()
        val st = tt.stops
        if (egressWalk > 0) {
            legs += WalkLeg(
                st.names[target], st.lat[target], st.lon[target], req.to.name, req.to.lat, req.to.lon,
                (Geo.distance(st.lat[target], st.lon[target], req.to.lat, req.to.lon) * 1.3).toInt(),
                last.arrSec, last.arrSec + egressWalk, target, -1,
            )
        }
        // A kezdő gyaloglást az első járműhöz igazítjuk („ekkor indulj”).
        val first = legs.first()
        if (first is WalkLeg && legs.size > 1) {
            val board = legs[1].depSec
            val arrive = board - minOf(MIN_TRANSFER_SLACK, (board - first.arrSec).coerceAtLeast(0))
            legs[0] = first.copy(depSec = arrive - first.durationSec, arrSec = arrive)
        }
        // A köztes gyaloglásokat az érkezés után közvetlenül hagyjuk (várakozás a megállóban).
        return Journey(req.day, legs)
    }
}
