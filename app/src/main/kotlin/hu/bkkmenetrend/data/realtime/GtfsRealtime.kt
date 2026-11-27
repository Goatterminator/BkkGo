package hu.bkkmenetrend.data.realtime

/**
 * Minimális protobuf olvasó a GTFS-Realtime szabványhoz (gtfs-realtime.proto mezőszámai).
 * Külső függőség nélkül csak azt dekódolja, amire az appnak szüksége van.
 */
class ProtoReader(private val buf: ByteArray, var pos: Int = 0, private val end: Int = buf.size) {
    fun hasMore() = pos < end
    fun varint(): Long {
        var shift = 0; var result = 0L
        while (pos < end) {
            val b = buf[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
        }
        throw IllegalStateException("Csonka protobuf")
    }
    fun fixed32(): Int {
        val v = (buf[pos].toInt() and 0xFF) or ((buf[pos + 1].toInt() and 0xFF) shl 8) or
            ((buf[pos + 2].toInt() and 0xFF) shl 16) or ((buf[pos + 3].toInt() and 0xFF) shl 24)
        pos += 4; return v
    }
    fun float() = Float.fromBits(fixed32())
    fun sub(): ProtoReader { val len = varint().toInt(); val r = ProtoReader(buf, pos, pos + len); pos += len; return r }
    fun string(): String { val len = varint().toInt(); val s = String(buf, pos, len, Charsets.UTF_8); pos += len; return s }
    fun skip(wire: Int) {
        when (wire) {
            0 -> varint()
            1 -> pos += 8
            // Figyelem: `pos += varint()` hibás lenne, mert a `pos` a varint beolvasása ELŐTT értékelődik ki.
            2 -> { val len = varint().toInt(); pos += len }
            5 -> pos += 4
            else -> throw IllegalStateException("Ismeretlen wire típus: $wire")
        }
    }
    /** Mezők bejárása: (mezőszám, wire típus). A callbacknek fel kell dolgoznia vagy át kell ugrania a mezőt. */
    inline fun fields(block: (field: Int, wire: Int) -> Boolean) {
        while (hasMore()) {
            val tag = varint().toInt()
            val f = tag ushr 3; val w = tag and 7
            if (!block(f, w)) skip(w)
        }
    }
}

data class Vehicle(
    val id: String,
    val label: String,
    val licensePlate: String,
    val tripId: String,
    val routeId: String,
    val lat: Double,
    val lon: Double,
    val bearing: Float?,
    val timestamp: Long,
    val stopId: String,
)

data class AlertEntity(val routeId: String, val stopId: String, val routeType: Int)

data class ServiceAlert(
    val id: String,
    val header: String,
    val description: String,
    val url: String,
    val start: Long,
    val end: Long,
    val entities: List<AlertEntity>,
    val effect: Int,
) {
    val routeIds get() = entities.map { it.routeId }.filter { it.isNotEmpty() }.distinct()
    val stopIds get() = entities.map { it.stopId }.filter { it.isNotEmpty() }.distinct()
    fun activeAt(epochSec: Long) = (start == 0L || epochSec >= start) && (end == 0L || epochSec <= end)
    val effectLabel: String get() = when (effect) {
        1 -> "Nincs közlekedés"; 2 -> "Csökkentett szolgáltatás"; 3 -> "Jelentős késések"
        4 -> "Terelés"; 5 -> "Pótló/többletjárat"; 6 -> "Módosított menetrend"; 7 -> "Megállóhely-áthelyezés"
        9 -> "Megálló zárva"; 10 -> "Akadálymentesség"; else -> "Forgalmi változás"
    }
}

class FeedResult<T>(val headerTimestamp: Long, val items: List<T>)

object GtfsRealtimeParser {
    private fun stripAgency(id: String) = id.removePrefix("BKK_")

    private fun translated(r: ProtoReader, prefer: String = "hu"): String {
        val texts = ArrayList<Pair<String, String>>()
        r.fields { f, w ->
            if (f == 1 && w == 2) {
                val t = r.sub(); var text = ""; var lang = ""
                t.fields { tf, tw ->
                    when {
                        tf == 1 && tw == 2 -> { text = t.string(); true }
                        tf == 2 && tw == 2 -> { lang = t.string(); true }
                        else -> false
                    }
                }
                texts += lang to text; true
            } else false
        }
        return texts.firstOrNull { it.first.startsWith(prefer) }?.second
            ?: texts.firstOrNull { it.first.isEmpty() }?.second
            ?: texts.firstOrNull()?.second ?: ""
    }

    private fun header(r: ProtoReader): Long {
        var ts = 0L
        r.fields { f, w -> if (f == 3 && w == 0) { ts = r.varint(); true } else false }
        return ts
    }

    fun parseVehicles(bytes: ByteArray): FeedResult<Vehicle> {
        val root = ProtoReader(bytes)
        var headerTs = 0L
        val out = ArrayList<Vehicle>()
        root.fields { f, w ->
            when {
                f == 1 && w == 2 -> { headerTs = header(root.sub()); true }
                f == 2 && w == 2 -> {
                    val e = root.sub()
                    var entityId = ""
                    e.fields { ef, ew ->
                        when {
                            ef == 1 && ew == 2 -> { entityId = e.string(); true }
                            ef == 4 && ew == 2 -> { parseVehicle(e.sub(), entityId)?.let { out += it }; true }
                            else -> false
                        }
                    }
                    true
                }
                else -> false
            }
        }
        return FeedResult(headerTs, out)
    }

    private fun parseVehicle(r: ProtoReader, entityId: String): Vehicle? {
        var tripId = ""; var routeId = ""; var lat = Double.NaN; var lon = Double.NaN; var bearing: Float? = null
        var ts = 0L; var vid = ""; var label = ""; var plate = ""; var stopId = ""
        r.fields { f, w ->
            when {
                f == 1 && w == 2 -> { // TripDescriptor
                    val t = r.sub()
                    t.fields { tf, tw ->
                        when {
                            tf == 1 && tw == 2 -> { tripId = stripAgency(t.string()); true }
                            tf == 5 && tw == 2 -> { routeId = stripAgency(t.string()); true }
                            else -> false
                        }
                    }; true
                }
                f == 2 && w == 2 -> { // Position
                    val p = r.sub()
                    p.fields { pf, pw ->
                        when {
                            pf == 1 && pw == 5 -> { lat = p.float().toDouble(); true }
                            pf == 2 && pw == 5 -> { lon = p.float().toDouble(); true }
                            pf == 3 && pw == 5 -> { bearing = p.float(); true }
                            else -> false
                        }
                    }; true
                }
                f == 5 && w == 0 -> { ts = r.varint(); true }
                f == 7 && w == 2 -> { stopId = stripAgency(r.string()); true }
                f == 8 && w == 2 -> { // VehicleDescriptor
                    val v = r.sub()
                    v.fields { vf, vw ->
                        when {
                            vf == 1 && vw == 2 -> { vid = v.string(); true }
                            vf == 2 && vw == 2 -> { label = v.string(); true }
                            vf == 3 && vw == 2 -> { plate = v.string(); true }
                            else -> false
                        }
                    }; true
                }
                else -> false
            }
        }
        if (lat.isNaN() || lon.isNaN()) return null
        return Vehicle(vid.ifEmpty { entityId }, label, plate, tripId, routeId, lat, lon, bearing, ts, stopId)
    }

    fun parseAlerts(bytes: ByteArray): FeedResult<ServiceAlert> {
        val root = ProtoReader(bytes)
        var headerTs = 0L
        val out = ArrayList<ServiceAlert>()
        root.fields { f, w ->
            when {
                f == 1 && w == 2 -> { headerTs = header(root.sub()); true }
                f == 2 && w == 2 -> {
                    val e = root.sub()
                    var entityId = ""
                    e.fields { ef, ew ->
                        when {
                            ef == 1 && ew == 2 -> { entityId = e.string(); true }
                            ef == 5 && ew == 2 -> { out += parseAlert(e.sub(), entityId); true }
                            else -> false
                        }
                    }
                    true
                }
                else -> false
            }
        }
        return FeedResult(headerTs, out)
    }

    private fun parseAlert(r: ProtoReader, id: String): ServiceAlert {
        var start = Long.MAX_VALUE; var end = 0L; var hasPeriod = false
        val entities = ArrayList<AlertEntity>()
        var effect = 0; var url = ""; var header = ""; var desc = ""
        r.fields { f, w ->
            when {
                f == 1 && w == 2 -> {
                    val p = r.sub(); var s = 0L; var e = 0L
                    p.fields { pf, pw ->
                        when {
                            pf == 1 && pw == 0 -> { s = p.varint(); true }
                            pf == 2 && pw == 0 -> { e = p.varint(); true }
                            else -> false
                        }
                    }
                    hasPeriod = true
                    start = minOf(start, s)
                    end = if (e == 0L || end == Long.MAX_VALUE) Long.MAX_VALUE else maxOf(end, e)
                    true
                }
                f == 5 && w == 2 -> {
                    val s = r.sub(); var route = ""; var stop = ""; var type = -1
                    s.fields { sf, sw ->
                        when {
                            sf == 2 && sw == 2 -> { route = stripAgency(s.string()); true }
                            sf == 3 && sw == 0 -> { type = s.varint().toInt(); true }
                            sf == 5 && sw == 2 -> { stop = stripAgency(s.string()); true }
                            sf == 4 && sw == 2 -> { // TripDescriptor -> route_id
                                val t = s.sub()
                                t.fields { tf, tw -> if (tf == 5 && tw == 2) { route = stripAgency(t.string()); true } else false }
                                true
                            }
                            else -> false
                        }
                    }
                    entities += AlertEntity(route, stop, type); true
                }
                f == 7 && w == 0 -> { effect = r.varint().toInt(); true }
                f == 8 && w == 2 -> { url = translated(r.sub()); true }
                f == 10 && w == 2 -> { header = translated(r.sub()); true }
                f == 11 && w == 2 -> { desc = translated(r.sub()); true }
                else -> false
            }
        }
        return ServiceAlert(
            id, header, desc, url,
            if (hasPeriod && start != Long.MAX_VALUE) start else 0L,
            if (end == Long.MAX_VALUE) 0L else end,
            entities, effect,
        )
    }
}
