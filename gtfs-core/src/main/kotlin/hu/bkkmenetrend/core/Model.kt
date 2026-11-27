package hu.bkkmenetrend.core

/** Közlekedési mód a GTFS route_type és a BKK jelölések alapján. */
enum class Mode(val labelHu: String) {
    METRO("Metró"),
    TRAM("Villamos"),
    TROLLEY("Trolibusz"),
    BUS("Autóbusz"),
    NIGHT_BUS("Éjszakai busz"),
    SUBURBAN_RAIL("HÉV"),
    FERRY("Hajó"),
    RAIL("Vasút"),
    OTHER("Egyéb");

    companion object {
        fun from(routeType: Int, color: String, shortName: String): Mode = when (routeType) {
            1, 401 -> METRO
            0, 900 -> TRAM
            11, 800 -> TROLLEY
            109, 100, 2 -> if (shortName.startsWith("H")) SUBURBAN_RAIL else RAIL
            4, 1000, 1200 -> FERRY
            3, 700 -> if (color.equals("000000", true) ||
                (shortName.length == 3 && shortName.startsWith("9"))) NIGHT_BUS else BUS
            else -> OTHER
        }
    }
}

/** A menetrendi adatcsomag metaadatai. */
data class FeedMeta(
    val formatVersion: Int,
    val feedVersion: String,
    val publisher: String,
    val sourceUrl: String,
    /** Érvényesség kezdete/vége, epoch day (LocalDate.toEpochDay). */
    val startDay: Int,
    val endDay: Int,
    /** Mikor készült a helyi csomag (epoch millis). */
    val compiledAtMillis: Long,
)

class Route(
    val id: String,
    val shortName: String,
    val longName: String,
    val type: Int,
    val color: Int,
    val textColor: Int,
    val sortOrder: Int,
    val agency: String,
) {
    val mode: Mode = Mode.from(type, String.format("%06X", color and 0xFFFFFF), shortName)
}

/**
 * Megállók oszlopos tárolása (kevés objektum, gyors betöltés).
 * Csak felszállásra alkalmas megállóhelyek (location_type 0) szerepelnek.
 */
class Stops(
    val ids: Array<String>,
    val names: Array<String>,
    val codes: Array<String>,
    val lat: DoubleArray,
    val lon: DoubleArray,
    /** 0 = nincs adat, 1 = akadálymentes, 2 = nem akadálymentes */
    val wheelchair: ByteArray,
) {
    val size get() = ids.size
}

/** Egy szolgáltatási nap-naptár: mely napokon közlekedik (startDay-től kezdve). */
class Service(val id: String, val days: BooleanArray) {
    fun activeOn(dayIndex: Int) = dayIndex in days.indices && days[dayIndex]
}

/**
 * Megállósor-minta: azonos vonal, irány, célállomás és megállósor.
 * A járatok indulási idő szerint rendezettek.
 */
class Pattern(
    val routeIndex: Int,
    val direction: Int,
    val headsign: String,
    val shapeIndex: Int,
    val stops: IntArray,
    val tripIds: Array<String>,
    /** Első megálló indulása (másodperc a szolgáltatási nap éjfelétől, >24h lehet). */
    val tripStart: IntArray,
    val tripProfile: IntArray,
    val tripService: IntArray,
    /** 0 = nincs adat, 1 = akadálymentes jármű, 2 = nem */
    val tripWheelchair: ByteArray,
) {
    val tripCount get() = tripStart.size
}

/** Megállók közötti menetidő-profil a járat indulásához képest. */
class Profile(val arr: IntArray, val dep: IntArray)

/** Egyszerűsített útvonal-geometria (lat/lon * 1e6 egész párok). */
class Shape(val id: String, val latE6: IntArray, val lonE6: IntArray)

class Timetable(
    val meta: FeedMeta,
    val stops: Stops,
    val routes: Array<Route>,
    val services: Array<Service>,
    val profiles: Array<Profile>,
    val shapes: Array<Shape>,
    val patterns: Array<Pattern>,
) {
    fun tripDep(p: Pattern, trip: Int, pos: Int) = p.tripStart[trip] + profiles[p.tripProfile[trip]].dep[pos]
    fun tripArr(p: Pattern, trip: Int, pos: Int) = p.tripStart[trip] + profiles[p.tripProfile[trip]].arr[pos]

    /** Megálló -> [mintaIndex, pozíció, mintaIndex, pozíció, ...] */
    val stopPatterns: Array<IntArray> by lazy {
        val counts = IntArray(stops.size)
        patterns.forEach { p -> p.stops.forEach { counts[it]++ } }
        val out = Array(stops.size) { IntArray(counts[it] * 2) }
        val fill = IntArray(stops.size)
        patterns.forEachIndexed { pi, p ->
            p.stops.forEachIndexed { pos, s ->
                out[s][fill[s]++] = pi
                out[s][fill[s]++] = pos
            }
        }
        out
    }

    /** Megálló -> az azt érintő vonalak indexei (rendezve). */
    val stopRoutes: Array<IntArray> by lazy {
        Array(stops.size) { s ->
            val sp = stopPatterns[s]
            val set = sortedSetOf<Int>()
            var k = 0
            while (k < sp.size) { set.add(patterns[sp[k]].routeIndex); k += 2 }
            set.sortedWith(compareBy({ routes[it].sortOrder }, { routes[it].shortName })).toIntArray()
        }
    }

    val stopIndexById: Map<String, Int> by lazy {
        HashMap<String, Int>(stops.size * 2).also { m -> stops.ids.forEachIndexed { i, id -> m[id] = i } }
    }
    val routeIndexById: Map<String, Int> by lazy {
        HashMap<String, Int>().also { m -> routes.forEachIndexed { i, r -> m[r.id] = i } }
    }
    /** tripId -> (minta, járat) csomagolva Long-ba. */
    val tripLocator: Map<String, Long> by lazy {
        val m = HashMap<String, Long>(patterns.sumOf { it.tripCount } * 2)
        patterns.forEachIndexed { pi, p -> p.tripIds.forEachIndexed { t, id -> m[id] = (pi.toLong() shl 32) or t.toLong() } }
        m
    }
    fun patternsOfRoute(routeIndex: Int): List<Int> = patterns.indices.filter { patterns[it].routeIndex == routeIndex }
}
