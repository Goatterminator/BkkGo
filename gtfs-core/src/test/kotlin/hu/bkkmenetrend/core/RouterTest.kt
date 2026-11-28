package hu.bkkmenetrend.core

import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CsvTest {
    @Test fun parsesQuotedFields() {
        val r = CsvReader("a,b,c\n1,\"x, \"\"y\"\"\",3\r\n\n4,,6".reader())
        assertEquals(mapOf("a" to 0, "b" to 1, "c" to 2), r.header)
        assertEquals(listOf("1", "x, \"y\"", "3"), r.next()!!.toList())
        assertEquals(listOf("4", "", "6"), r.next()!!.toList())
        assertEquals(null, r.next())
    }

    @Test fun parsesTimes() {
        assertEquals(29 * 3600 + 44 * 60, parseGtfsTime("29:44:00"))
        assertEquals(-1, parseGtfsTime(""))
    }
}

/** Valós BKK adatokon fut, ha az offline menetrend már elkészült (app/src/main/assets/timetable.bin). */
class RouterTest {
    private val file = File("../app/src/main/assets/timetable.bin")
    private val idx by lazy { TransitIndex(file.inputStream().use { TimetableIO.read(it) }) }

    private fun place(name: String): Place {
        val g = idx.searchStops(name).first()
        return Place(g.name, g.lat, g.lon, g.key)
    }

    private fun fmt(s: Int) = "%02d:%02d".format(s / 3600, s / 60 % 60)

    private fun describe(j: Journey) = buildString {
        append("${fmt(j.depSec)}→${fmt(j.arrSec)} (${j.durationSec / 60} p, ${j.transfers} átsz.): ")
        append(j.legs.joinToString(" | ") { l ->
            when (l) {
                is WalkLeg -> "gyalog ${l.durationSec / 60}p"
                is TransitLeg -> "${idx.tt.routes[l.routeIndex].shortName} ${idx.tt.stops.names[l.boardStop]} ${fmt(l.depSec)} → ${idx.tt.stops.names[l.alightStop]} ${fmt(l.arrSec)}"
            }
        })
    }

    @Test fun plansRealJourneys() {
        if (!file.exists()) return
        val t0 = System.currentTimeMillis()
        idx.groups.size
        println("Betöltés+index: ${System.currentTimeMillis() - t0} ms, ${idx.groups.size} csoport")
        val day = maxOf(LocalDate.of(2026, 12, 1).toEpochDay().toInt(), idx.tt.meta.startDay + 2)
        val router = Router(idx)
        val cases = listOf(
            "Deák Ferenc tér" to "Örs vezér tere",
            "Kelenföld vasútállomás" to "Újpest-központ",
            "Széll Kálmán tér" to "Csepel",
            "Hűvösvölgy" to "Népliget",
        )
        for ((a, b) in cases) {
            val t = System.currentTimeMillis()
            val res = router.plan(RoutingRequest(place(a), place(b), day, 8 * 3600))
            println("\n$a → $b (${System.currentTimeMillis() - t} ms)")
            res.forEach { println("  " + describe(it)) }
            assertTrue(res.isNotEmpty(), "Nincs találat: $a → $b")
            assertTrue(res.all { it.depSec >= 8 * 3600 - 15 * 60 })
        }
        // éjszakai út
        val night = router.plan(RoutingRequest(place("Astoria"), place("Kelenföld vasútállomás"), day, 2 * 3600 + 30 * 60))
        println("\nÉjszaka:"); night.forEach { println("  " + describe(it)) }
        assertTrue(night.isNotEmpty())
        // érkezési időre
        val arr = router.plan(RoutingRequest(place("Deák Ferenc tér"), place("Örs vezér tere"), day, 9 * 3600, arriveBy = true))
        println("\nÉrkezés 9:00-ra:"); arr.forEach { println("  " + describe(it)) }
        assertTrue(arr.isNotEmpty() && arr.all { it.arrSec <= 9 * 3600 })
        // akadálymentes
        val wc = router.plan(RoutingRequest(place("Deák Ferenc tér"), place("Örs vezér tere"), day, 8 * 3600, wheelchair = true))
        println("\nAkadálymentes:"); wc.forEach { println("  " + describe(it)) }
    }

    @Test fun departuresAtStop() {
        if (!file.exists()) return
        val g = idx.searchStops("Deák Ferenc tér").first()
        val day = idx.tt.meta.startDay + 2
        val deps = idx.departures(g.members, serviceDayStartEpoch(day) + 8 * 3600, 20 * 60)
        println("${g.name}: ${deps.size} indulás 20 percen belül")
        deps.take(8).forEach { println("  ${idx.tt.routes[it.routeIndex].shortName} → ${it.headsign}") }
        assertTrue(deps.size > 10)
        assertTrue(deps.zipWithNext().all { (a, b) -> a.epochSec <= b.epochSec })
    }
}

class EstimateTest {
    private val file = java.io.File("../app/src/main/assets/timetable.bin")
    @org.junit.jupiter.api.Test fun metroEstimates() {
        if (!file.exists()) return
        val idx = TransitIndex(file.inputStream().use { TimetableIO.read(it) })
        val t = serviceDayStartEpoch(idx.tt.meta.startDay + 2) + 8 * 3600
        val est = idx.estimatedPositions(t) { it.mode == Mode.METRO }
        val t0 = System.currentTimeMillis()
        val all = idx.estimatedPositions(t) { true }
        println("Összes becsült jármű: ${all.size} (${System.currentTimeMillis() - t0} ms)")
        val t1 = System.currentTimeMillis()
        val box = idx.estimatedPositions(t, doubleArrayOf(47.49, 19.03, 47.51, 19.07)) { true }
        println("Belváros dobozban: ${box.size} (${System.currentTimeMillis() - t1} ms)")
        println("Metró becslés 8:00-kor: " + est.groupBy { idx.tt.routes[it.routeIndex].shortName }.mapValues { it.value.size })
        kotlin.test.assertTrue(est.size > 20)
        kotlin.test.assertTrue(est.all { it.lat in 47.3..47.7 && it.lon in 18.9..19.3 })
    }
}
