package hu.bkkmenetrend.core

import java.io.File
import java.io.InputStreamReader
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.zip.ZipFile

/**
 * A hivatalos BKK GTFS zip átalakítása tömör, offline használható menetrenddé.
 *
 * Ugyanez a kód fut a fejlesztői gépen (APK-ba csomagolt alapadat) és a telefonon
 * („Offline csomag letöltése”), így a két út mindig azonos eredményt ad.
 */
class GtfsCompiler(
    private val sourceUrl: String = DEFAULT_GTFS_URL,
    private val includeShapes: Boolean = true,
    private val progress: (stage: String, fraction: Float) -> Unit = { _, _ -> },
    private val isCancelled: () -> Boolean = { false },
) {
    companion object {
        const val DEFAULT_GTFS_URL = "https://go.bkk.hu/api/static/v1/public-gtfs/budapest_gtfs.zip"
        private val DATE = DateTimeFormatter.BASIC_ISO_DATE
        private fun day(s: String): Int = LocalDate.parse(s.trim(), DATE).toEpochDay().toInt()
    }

    class CancelledException : RuntimeException("Megszakítva")

    private class IntsKey(val a: IntArray) {
        private val h = a.contentHashCode()
        override fun hashCode() = h
        override fun equals(other: Any?) = other is IntsKey && other.a.contentEquals(a)
    }

    private class TripInfo(
        val route: Int, val service: Int, val direction: Int,
        val headsign: String, val shapeId: String, val wheelchair: Byte,
    ) {
        var seq = -1
        var profile = -1
        var start = 0
    }

    private fun check() { if (isCancelled()) throw CancelledException() }

    fun compile(zipFile: File): Timetable = ZipFile(zipFile).use { zip ->
        fun csv(name: String): CsvReader? {
            val e = zip.getEntry(name) ?: return null
            return CsvReader(InputStreamReader(zip.getInputStream(e), Charsets.UTF_8))
        }
        fun size(name: String) = zip.getEntry(name)?.size?.coerceAtLeast(1) ?: 1L

        // --- feed_info
        progress("Alapadatok", 0f)
        var feedVersion = ""; var publisher = "BKK Zrt."; var fStart = -1; var fEnd = -1
        csv("feed_info.txt")?.let { r ->
            r.next()?.let { row ->
                feedVersion = row.at(r.col("feed_version"))
                publisher = row.at(r.col("feed_publisher_name")).ifEmpty { publisher }
                row.at(r.col("feed_start_date")).takeIf { it.isNotBlank() }?.let { fStart = day(it) }
                row.at(r.col("feed_end_date")).takeIf { it.isNotBlank() }?.let { fEnd = day(it) }
            }
        }

        // --- routes
        val routes = ArrayList<Route>()
        val routeIdx = HashMap<String, Int>()
        csv("routes.txt")!!.let { r ->
            val cId = r.col("route_id"); val cS = r.col("route_short_name"); val cL = r.col("route_long_name")
            val cD = r.col("route_desc"); val cT = r.col("route_type"); val cC = r.col("route_color")
            val cTc = r.col("route_text_color"); val cO = r.col("route_sort_order"); val cA = r.col("agency_id")
            r.forEach { row ->
                val id = row.at(cId)
                routeIdx[id] = routes.size
                routes += Route(
                    id = id,
                    shortName = row.at(cS),
                    longName = row.at(cL).ifEmpty { row.at(cD) },
                    type = row.at(cT).toIntOrNull() ?: 3,
                    color = (row.at(cC).ifEmpty { "009EE3" }.toIntOrNull(16) ?: 0x009EE3) or (0xFF shl 24),
                    textColor = (row.at(cTc).ifEmpty { "FFFFFF" }.toIntOrNull(16) ?: 0xFFFFFF) or (0xFF shl 24),
                    sortOrder = row.at(cO).toIntOrNull() ?: 10_000,
                    agency = row.at(cA),
                )
            }
        }

        // --- stops (csak felszállóhelyek)
        val stopIdx = HashMap<String, Int>()
        val sIds = ArrayList<String>(); val sNames = ArrayList<String>(); val sCodes = ArrayList<String>()
        val sLat = ArrayList<Double>(); val sLon = ArrayList<Double>(); val sWc = ArrayList<Byte>()
        csv("stops.txt")!!.let { r ->
            val cId = r.col("stop_id"); val cN = r.col("stop_name"); val cLa = r.col("stop_lat")
            val cLo = r.col("stop_lon"); val cC = r.col("stop_code"); val cT = r.col("location_type")
            val cW = r.col("wheelchair_boarding")
            r.forEach { row ->
                val lt = row.at(cT)
                if (lt.isNotEmpty() && lt != "0") return@forEach
                val lat = row.at(cLa).toDoubleOrNull() ?: return@forEach
                val lon = row.at(cLo).toDoubleOrNull() ?: return@forEach
                stopIdx[row.at(cId)] = sIds.size
                sIds += row.at(cId); sNames += row.at(cN).trim(); sCodes += row.at(cC)
                sLat += lat; sLon += lon
                sWc += (row.at(cW).toIntOrNull() ?: 0).toByte()
            }
        }
        check()

        // --- calendar + calendar_dates
        val serviceIdx = HashMap<String, Int>()
        val calRows = ArrayList<Array<Any>>() // id, start, end, weekdays BooleanArray
        csv("calendar.txt")?.let { r ->
            val days = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday").map { r.col(it) }
            val cId = r.col("service_id"); val cS = r.col("start_date"); val cE = r.col("end_date")
            r.forEach { row ->
                calRows += arrayOf(row.at(cId), day(row.at(cS)), day(row.at(cE)), BooleanArray(7) { row.at(days[it]) == "1" })
            }
        }
        val exceptions = ArrayList<Triple<String, Int, Int>>()
        csv("calendar_dates.txt")?.let { r ->
            val cId = r.col("service_id"); val cD = r.col("date"); val cT = r.col("exception_type")
            r.forEach { row -> exceptions += Triple(row.at(cId), day(row.at(cD)), row.at(cT).toIntOrNull() ?: 1) }
        }
        if (fStart < 0 || fEnd < 0) {
            val all = calRows.flatMap { listOf(it[1] as Int, it[2] as Int) } + exceptions.map { it.second }
            if (fStart < 0) fStart = all.minOrNull() ?: LocalDate.now().toEpochDay().toInt()
            if (fEnd < 0) fEnd = all.maxOrNull() ?: fStart
        }
        // a kivételek túlnyúlhatnak a feed_info időszakán
        exceptions.forEach { if (it.third == 1) { fStart = minOf(fStart, it.second); fEnd = maxOf(fEnd, it.second) } }
        val nDays = fEnd - fStart + 1
        val serviceDays = ArrayList<BooleanArray>()
        val serviceIds = ArrayList<String>()
        fun svc(id: String): Int = serviceIdx.getOrPut(id) { serviceIds += id; serviceDays += BooleanArray(nDays); serviceIds.size - 1 }
        for (c in calRows) {
            val d = serviceDays[svc(c[0] as String)]
            val wd = c[3] as BooleanArray
            for (x in maxOf(c[1] as Int, fStart)..minOf(c[2] as Int, fEnd)) {
                val dow = LocalDate.ofEpochDay(x.toLong()).dayOfWeek.value - 1
                if (wd[dow]) d[x - fStart] = true
            }
        }
        for ((id, d, t) in exceptions) {
            val i = d - fStart
            if (i in 0 until nDays) serviceDays[svc(id)][i] = (t == 1)
        }

        // --- trips
        progress("Járatok", 0.05f)
        val trips = HashMap<String, TripInfo>(400_000)
        csv("trips.txt")!!.let { r ->
            val cR = r.col("route_id"); val cT = r.col("trip_id"); val cS = r.col("service_id")
            val cH = r.col("trip_headsign"); val cD = r.col("direction_id"); val cSh = r.col("shape_id")
            val cW = r.col("wheelchair_accessible")
            r.forEach { row ->
                val ri = routeIdx[row.at(cR)] ?: return@forEach
                trips[row.at(cT)] = TripInfo(
                    ri, svc(row.at(cS)), row.at(cD).toIntOrNull() ?: 0,
                    row.at(cH), row.at(cSh), (row.at(cW).toIntOrNull() ?: 0).toByte(),
                )
            }
        }
        check()

        // --- stop_times (streamelve, járatonként)
        val seqs = ArrayList<IntArray>(); val seqIdx = HashMap<IntsKey, Int>()
        val profArr = ArrayList<IntArray>(); val profDep = ArrayList<IntArray>(); val profIdx = HashMap<IntsKey, Int>()
        fun internSeq(a: IntArray) = seqIdx.getOrPut(IntsKey(a)) { seqs += a; seqs.size - 1 }
        fun internProfile(arr: IntArray, dep: IntArray): Int {
            val key = IntArray(arr.size * 2).also { arr.copyInto(it); dep.copyInto(it, arr.size) }
            return profIdx.getOrPut(IntsKey(key)) { profArr += arr; profDep += dep; profArr.size - 1 }
        }

        var bSeq = IntArray(256); var bStop = IntArray(256); var bArr = IntArray(256); var bDep = IntArray(256); var bn = 0
        fun push(sq: Int, st: Int, a: Int, d: Int) {
            if (bn == bSeq.size) {
                bSeq = bSeq.copyOf(bn * 2); bStop = bStop.copyOf(bn * 2); bArr = bArr.copyOf(bn * 2); bDep = bDep.copyOf(bn * 2)
            }
            bSeq[bn] = sq; bStop[bn] = st; bArr[bn] = a; bDep[bn] = d; bn++
        }
        fun finish(info: TripInfo?) {
            if (info == null || bn == 0) { bn = 0; return }
            if (info.seq >= 0) { // nem egybefüggő járat: korábbi sorok visszaállítása
                val s = seqs[info.seq]; val pa = profArr[info.profile]; val pd = profDep[info.profile]
                for (i in s.indices) push(-1_000_000 + i, s[i], info.start + pa[i], info.start + pd[i])
            }
            val order = (0 until bn).sortedBy { bSeq[it] }
            val stops = IntArray(bn) { bStop[order[it]] }
            val arr = IntArray(bn) { bArr[order[it]] }
            val dep = IntArray(bn) { bDep[order[it]] }
            // hiányzó idők pótlása
            for (i in 0 until bn) {
                if (dep[i] < 0) dep[i] = arr[i]
                if (arr[i] < 0) arr[i] = dep[i]
            }
            var last = -1
            for (i in 0 until bn) {
                if (dep[i] < 0) { dep[i] = maxOf(last, 0); arr[i] = dep[i] } else last = dep[i]
            }
            val start = dep[0]
            for (i in 0 until bn) { arr[i] -= start; dep[i] -= start }
            info.seq = internSeq(stops)
            info.profile = internProfile(arr, dep)
            info.start = start
            bn = 0
        }
        val stTotal = size("stop_times.txt").toFloat()
        var stRead = 0L
        csv("stop_times.txt")!!.let { r ->
            val cT = r.col("trip_id"); val cS = r.col("stop_id"); val cA = r.col("arrival_time")
            val cD = r.col("departure_time"); val cQ = r.col("stop_sequence")
            var curId = ""; var cur: TripInfo? = null; var n = 0
            r.forEach { row ->
                val tid = row.at(cT)
                if (tid != curId) {
                    finish(cur); curId = tid; cur = trips[tid]
                }
                if (++n and 0xFFFF == 0) {
                    check()
                    stRead += 0x10000L * 80 // durva becslés: ~80 bájt/sor
                    progress("Menetrend feldolgozása", 0.1f + 0.75f * (stRead / stTotal).coerceAtMost(1f))
                }
                if (cur == null) return@forEach
                val st = stopIdx[row.at(cS)] ?: return@forEach
                push(row.at(cQ).toIntOrNull() ?: bn, st, parseGtfsTime(row.at(cA)), parseGtfsTime(row.at(cD)))
            }
            finish(cur)
        }
        check()

        // --- minták építése
        progress("Mintázatok", 0.86f)
        data class PKey(val route: Int, val dir: Int, val head: String, val shape: String, val seq: Int)
        val groups = LinkedHashMap<PKey, ArrayList<Pair<String, TripInfo>>>()
        for ((id, t) in trips) {
            if (t.seq < 0) continue
            groups.getOrPut(PKey(t.route, t.direction, t.headsign, t.shapeId, t.seq)) { ArrayList() } += id to t
        }
        val usedShapes = LinkedHashMap<String, Int>()
        if (includeShapes) groups.keys.forEach { if (it.shape.isNotEmpty()) usedShapes.getOrPut(it.shape) { usedShapes.size } }

        // csak a használt profilok
        val profRemap = IntArray(profArr.size) { -1 }
        val profiles = ArrayList<Profile>()
        val patterns = groups.entries
            .sortedWith(compareBy({ routes[it.key.route].sortOrder }, { it.key.route }, { it.key.dir }, { it.key.head }))
            .map { (k, list) ->
                list.sortBy { it.second.start }
                Pattern(
                    routeIndex = k.route, direction = k.dir, headsign = k.head,
                    shapeIndex = if (includeShapes) usedShapes[k.shape] ?: -1 else -1,
                    stops = seqs[k.seq],
                    tripIds = Array(list.size) { list[it].first },
                    tripStart = IntArray(list.size) { list[it].second.start },
                    tripProfile = IntArray(list.size) {
                        val p = list[it].second.profile
                        if (profRemap[p] < 0) { profRemap[p] = profiles.size; profiles += Profile(profArr[p], profDep[p]) }
                        profRemap[p]
                    },
                    tripService = IntArray(list.size) { list[it].second.service },
                    tripWheelchair = ByteArray(list.size) { list[it].second.wheelchair },
                )
            }

        // --- shapes
        val shapes = Array(usedShapes.size) { Shape("", IntArray(0), IntArray(0)) }
        if (includeShapes && usedShapes.isNotEmpty()) {
            progress("Útvonal-geometriák", 0.9f)
            val pts = HashMap<String, ArrayList<Long>>() // seq<<40 | lat | lon tömörítve külön
            val raw = HashMap<String, Triple<ArrayList<Int>, ArrayList<Int>, ArrayList<Int>>>()
            csv("shapes.txt")?.let { r ->
                val cI = r.col("shape_id"); val cLa = r.col("shape_pt_lat"); val cLo = r.col("shape_pt_lon"); val cS = r.col("shape_pt_sequence")
                r.forEach { row ->
                    val id = row.at(cI)
                    if (id !in usedShapes) return@forEach
                    val t = raw.getOrPut(id) { Triple(ArrayList(), ArrayList(), ArrayList()) }
                    t.first += row.at(cS).toIntOrNull() ?: t.first.size
                    t.second += ((row.at(cLa).toDoubleOrNull() ?: 0.0) * 1e6).toInt()
                    t.third += ((row.at(cLo).toDoubleOrNull() ?: 0.0) * 1e6).toInt()
                }
            }
            pts.clear()
            for ((id, i) in usedShapes) {
                val t = raw[id] ?: continue
                val order = t.first.indices.sortedBy { t.first[it] }
                val la = IntArray(order.size) { t.second[order[it]] }
                val lo = IntArray(order.size) { t.third[order[it]] }
                val keep = Geo.simplify(la, lo, toleranceMeters = 4.0)
                shapes[i] = Shape(id, IntArray(keep.size) { la[keep[it]] }, IntArray(keep.size) { lo[keep[it]] })
            }
        }

        progress("Kész", 1f)
        Timetable(
            meta = FeedMeta(
                formatVersion = TimetableIO.FORMAT_VERSION,
                feedVersion = feedVersion,
                publisher = publisher,
                sourceUrl = sourceUrl,
                startDay = fStart,
                endDay = fEnd,
                compiledAtMillis = System.currentTimeMillis(),
            ),
            stops = Stops(
                sIds.toTypedArray(), sNames.toTypedArray(), sCodes.toTypedArray(),
                sLat.toDoubleArray(), sLon.toDoubleArray(), sWc.toByteArray(),
            ),
            routes = routes.toTypedArray(),
            services = Array(serviceIds.size) { Service(serviceIds[it], serviceDays[it]) },
            profiles = profiles.toTypedArray(),
            shapes = shapes,
            patterns = patterns.toTypedArray(),
        )
    }
}
