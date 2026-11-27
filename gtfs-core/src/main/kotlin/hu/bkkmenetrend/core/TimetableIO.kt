package hu.bkkmenetrend.core

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** A tömör offline menetrend bináris formátuma (gzip-elt, változó hosszú egészekkel). */
object TimetableIO {
    const val FORMAT_VERSION = 1
    private const val MAGIC = 0x424B4B54 // "BKKT"

    private fun DataOutputStream.varint(v: Int) {
        var x = v
        while (x and 0x7F.inv() != 0) { writeByte((x and 0x7F) or 0x80); x = x ushr 7 }
        writeByte(x)
    }
    private fun DataOutputStream.zig(v: Int) = varint((v shl 1) xor (v shr 31))
    private fun DataInputStream.varint(): Int {
        var shift = 0; var result = 0
        while (true) {
            val b = readUnsignedByte()
            result = result or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 35) throw IOException("Hibás varint")
        }
    }
    private fun DataInputStream.zig(): Int { val v = varint(); return (v ushr 1) xor -(v and 1) }

    fun write(t: Timetable, out: OutputStream) {
        DataOutputStream(BufferedOutputStream(GZIPOutputStream(out, 1 shl 16), 1 shl 16)).use { o ->
            o.writeInt(MAGIC); o.writeInt(FORMAT_VERSION)
            with(t.meta) {
                o.writeUTF(feedVersion); o.writeUTF(publisher); o.writeUTF(sourceUrl)
                o.writeInt(startDay); o.writeInt(endDay); o.writeLong(compiledAtMillis)
            }
            val s = t.stops
            o.varint(s.size)
            for (i in 0 until s.size) {
                o.writeUTF(s.ids[i]); o.writeUTF(s.names[i]); o.writeUTF(s.codes[i])
                o.writeInt((s.lat[i] * 1e6).toInt()); o.writeInt((s.lon[i] * 1e6).toInt())
                o.writeByte(s.wheelchair[i].toInt())
            }
            o.varint(t.routes.size)
            for (r in t.routes) {
                o.writeUTF(r.id); o.writeUTF(r.shortName); o.writeUTF(r.longName)
                o.varint(r.type); o.writeInt(r.color); o.writeInt(r.textColor); o.zig(r.sortOrder); o.writeUTF(r.agency)
            }
            o.varint(t.services.size)
            for (sv in t.services) {
                o.writeUTF(sv.id); o.varint(sv.days.size)
                var b = 0
                for (i in sv.days.indices) {
                    if (sv.days[i]) b = b or (1 shl (i and 7))
                    if (i and 7 == 7 || i == sv.days.size - 1) { o.writeByte(b); b = 0 }
                }
            }
            o.varint(t.profiles.size)
            for (p in t.profiles) {
                o.varint(p.dep.size)
                val same = p.arr.contentEquals(p.dep)
                o.writeBoolean(same)
                var prev = 0
                for (d in p.dep) { o.zig(d - prev); prev = d }
                if (!same) for (i in p.arr.indices) o.zig(p.dep[i] - p.arr[i])
            }
            o.varint(t.shapes.size)
            for (sh in t.shapes) {
                o.writeUTF(sh.id); o.varint(sh.latE6.size)
                var pla = 0; var plo = 0
                for (i in sh.latE6.indices) {
                    o.zig(sh.latE6[i] - pla); o.zig(sh.lonE6[i] - plo); pla = sh.latE6[i]; plo = sh.lonE6[i]
                }
            }
            o.varint(t.patterns.size)
            for (p in t.patterns) {
                o.varint(p.routeIndex); o.varint(p.direction); o.writeUTF(p.headsign); o.zig(p.shapeIndex)
                o.varint(p.stops.size); p.stops.forEach { o.varint(it) }
                o.varint(p.tripCount)
                var prev = 0
                for (i in 0 until p.tripCount) {
                    o.writeUTF(p.tripIds[i]); o.zig(p.tripStart[i] - prev); prev = p.tripStart[i]
                    o.varint(p.tripProfile[i]); o.varint(p.tripService[i]); o.writeByte(p.tripWheelchair[i].toInt())
                }
            }
            o.writeInt(MAGIC)
        }
    }

    /** Csak a fejléc (metaadat) beolvasása, a teljes menetrend betöltése nélkül. */
    fun readMeta(input: InputStream): FeedMeta =
        DataInputStream(BufferedInputStream(GZIPInputStream(input))).use { readHeader(it) }

    private fun readHeader(i: DataInputStream): FeedMeta {
        if (i.readInt() != MAGIC) throw IOException("Nem BKK menetrendfájl")
        val ver = i.readInt()
        if (ver != FORMAT_VERSION) throw IOException("Nem támogatott formátumverzió: $ver")
        return FeedMeta(ver, i.readUTF(), i.readUTF(), i.readUTF(), i.readInt(), i.readInt(), i.readLong())
    }

    fun read(input: InputStream): Timetable =
        DataInputStream(BufferedInputStream(GZIPInputStream(input, 1 shl 16), 1 shl 16)).use { i ->
            val meta = readHeader(i)
            val ns = i.varint()
            val ids = arrayOfNulls<String>(ns); val names = arrayOfNulls<String>(ns); val codes = arrayOfNulls<String>(ns)
            val lat = DoubleArray(ns); val lon = DoubleArray(ns); val wc = ByteArray(ns)
            for (k in 0 until ns) {
                ids[k] = i.readUTF(); names[k] = i.readUTF(); codes[k] = i.readUTF()
                lat[k] = i.readInt() / 1e6; lon[k] = i.readInt() / 1e6; wc[k] = i.readByte()
            }
            val routes = Array(i.varint()) {
                Route(i.readUTF(), i.readUTF(), i.readUTF(), i.varint(), i.readInt(), i.readInt(), i.zig(), i.readUTF())
            }
            val services = Array(i.varint()) {
                val id = i.readUTF(); val n = i.varint()
                val days = BooleanArray(n)
                var k = 0
                while (k < n) {
                    val b = i.readUnsignedByte()
                    for (bit in 0 until 8) { if (k + bit < n) days[k + bit] = b and (1 shl bit) != 0 }
                    k += 8
                }
                Service(id, days)
            }
            val profiles = Array(i.varint()) {
                val n = i.varint(); val same = i.readBoolean()
                val dep = IntArray(n); var prev = 0
                for (k in 0 until n) { prev += i.zig(); dep[k] = prev }
                val arr = if (same) dep else IntArray(n) { dep[it] - i.zig() }
                Profile(arr, dep)
            }
            val shapes = Array(i.varint()) {
                val id = i.readUTF(); val n = i.varint()
                val la = IntArray(n); val lo = IntArray(n); var pla = 0; var plo = 0
                for (k in 0 until n) { pla += i.zig(); plo += i.zig(); la[k] = pla; lo[k] = plo }
                Shape(id, la, lo)
            }
            val patterns = Array(i.varint()) {
                val route = i.varint(); val dir = i.varint(); val head = i.readUTF(); val shape = i.zig()
                val stops = IntArray(i.varint()) { i.varint() }
                val nt = i.varint()
                val tid = arrayOfNulls<String>(nt); val start = IntArray(nt); val prof = IntArray(nt)
                val svc = IntArray(nt); val w = ByteArray(nt); var prev = 0
                for (k in 0 until nt) {
                    tid[k] = i.readUTF(); prev += i.zig(); start[k] = prev
                    prof[k] = i.varint(); svc[k] = i.varint(); w[k] = i.readByte()
                }
                @Suppress("UNCHECKED_CAST")
                Pattern(route, dir, head, shape, stops, tid as Array<String>, start, prof, svc, w)
            }
            if (i.readInt() != MAGIC) throw IOException("Sérült menetrendfájl")
            @Suppress("UNCHECKED_CAST")
            Timetable(
                meta, Stops(ids as Array<String>, names as Array<String>, codes as Array<String>, lat, lon, wc),
                routes, services, profiles, shapes, patterns,
            )
        }
}
