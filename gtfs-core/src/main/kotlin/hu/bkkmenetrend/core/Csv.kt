package hu.bkkmenetrend.core

import java.io.Reader

/**
 * Gyors, kevés memóriát használó CSV olvasó (RFC 4180, idézőjeles mezőkkel).
 * Nagy GTFS fájlokhoz (stop_times.txt > 500 MB) készült: soronként dolgozik.
 */
class CsvReader(private val reader: Reader) {
    private val buf = CharArray(1 shl 16)
    private var len = 0
    private var pos = 0
    private val field = StringBuilder(64)
    private val row = ArrayList<String>(16)

    val header: Map<String, Int>

    init {
        val h = next() ?: emptyList()
        header = h.mapIndexed { i, name -> name.trim().removePrefix("﻿") to i }.toMap()
    }

    fun col(name: String): Int = header[name] ?: -1

    private fun read(): Int {
        if (pos >= len) {
            len = reader.read(buf, 0, buf.size)
            pos = 0
            if (len <= 0) return -1
        }
        return buf[pos++].code
    }

    /** A következő sor mezői; null a fájl végén. A visszaadott lista újrahasznosított. */
    fun next(): List<String>? {
        row.clear()
        field.setLength(0)
        var c = read()
        if (c == -1) return null
        var inQuotes = false
        var any = false
        while (true) {
            if (c == -1) {
                if (any || field.isNotEmpty() || row.isNotEmpty()) row.add(field.toString())
                return if (row.isEmpty()) null else row
            }
            val ch = c.toChar()
            if (inQuotes) {
                if (ch == '"') {
                    val n = read()
                    if (n == '"'.code) field.append('"') else { inQuotes = false; c = n; continue }
                } else field.append(ch)
            } else when (ch) {
                '"' -> { inQuotes = true; any = true }
                ',' -> { row.add(field.toString()); field.setLength(0); any = true }
                '\r' -> {}
                '\n' -> {
                    if (!any && field.isEmpty() && row.isEmpty()) { c = read(); continue } // üres sor
                    row.add(field.toString()); return row
                }
                else -> { field.append(ch); any = true }
            }
            c = read()
        }
    }

    inline fun forEach(block: (List<String>) -> Unit) {
        while (true) block(next() ?: break)
    }
}

internal fun List<String>.at(i: Int): String = if (i in indices) this[i] else ""

/** "HH:MM:SS" -> másodperc (24 óránál nagyobb is lehet). Hiba esetén -1. */
internal fun parseGtfsTime(s: String): Int {
    if (s.isEmpty()) return -1
    var h = 0; var m = 0; var sec = 0; var part = 0; var cur = 0
    for (ch in s) {
        if (ch == ':') {
            when (part) { 0 -> h = cur; 1 -> m = cur }
            part++; cur = 0
        } else if (ch in '0'..'9') cur = cur * 10 + (ch - '0') else if (ch != ' ') return -1
    }
    if (part != 2) return -1
    sec = cur
    return h * 3600 + m * 60 + sec
}
