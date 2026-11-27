package hu.bkkmenetrend.ui.map

import hu.bkkmenetrend.core.Mode
import org.maplibre.geojson.Feature
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.cos
import kotlin.math.sin

/**
 * Részletes 3D járműmodell a térképre, kiemelt (extrudált) téglatestekből összerakva.
 * Minden elem egy alaprajz-téglalap + alsó/felső magasság + szín; a MapLibre egyetlen
 * fill-extrusion rétegben, mélységpufferrel rajzolja ki őket.
 *
 * Helyi koordináták méterben: f = előre (a jármű eleje +L/2), r = jobbra.
 */
object VehicleModel {
    private const val GLASS = "#1A2430"
    private const val DARK = "#16191E"
    private const val UNDER = "#262A31"
    private const val ROOF_EQ = "#D5DAE0"
    private const val DOOR = "#2E343C"
    private const val JOINT = "#2A2D33"
    private const val HEAD = "#FFF4CF"
    private const val TAIL = "#E0262B"
    private const val SIGN = "#FFB000"
    private const val POLE = "#3A3D42"

    private data class Spec(val length: Double, val width: Double, val height: Double, val sections: Int, val doors: Int, val axles: List<Double>)

    private fun spec(mode: Mode, label: String): Spec = when (mode) {
        // M1: rövid, kis szelvényű „Földalatti”; a többi metró hosszú, 5-6 kocsis szerelvény
        Mode.METRO -> if (label == "M1") Spec(30.0, 2.3, 2.9, 3, 6, listOf(-12.5, -3.0, 3.0, 12.5))
            else Spec(84.0, 2.8, 3.6, 6, 12, listOf(-38.0, -30.0, -24.0, -16.0, -10.0, -2.0, 2.0, 10.0, 16.0, 24.0, 30.0, 38.0))
        // Hosszú, alacsonypadlós villamos 5 szekcióval
        Mode.TRAM -> Spec(32.0, 2.4, 3.4, 5, 6, listOf(-13.5, -6.5, 0.0, 6.5, 13.5))
        Mode.SUBURBAN_RAIL, Mode.RAIL -> Spec(42.0, 2.9, 3.7, 3, 6, listOf(-18.5, -12.0, -1.5, 1.5, 12.0, 18.5))
        Mode.TROLLEY -> Spec(18.0, 2.55, 3.2, 2, 4, listOf(6.2, 0.6, -6.6))
        Mode.FERRY -> Spec(26.0, 6.0, 2.6, 1, 0, emptyList())
        else -> Spec(12.0, 2.55, 3.1, 1, 3, listOf(3.6, -2.4)) // szóló busz
    }

    /** Elemek egy járműhöz. `bearing` fokban (észak = 0, óramutató szerint). */
    fun build(id: String, lat: Double, lon: Double, bearing: Float?, mode: Mode, color: String, roof: String, label: String = ""): List<Feature> {
        val s = spec(mode, label)
        val metro = mode == Mode.METRO
        val th = Math.toRadians((bearing ?: 0f).toDouble())
        val fx = sin(th); val fy = cos(th)
        val rx = cos(th); val ry = -sin(th)
        val mLat = 111_320.0; val mLon = 111_320.0 * cos(Math.toRadians(lat))
        val out = ArrayList<Feature>(48)

        fun pt(f: Double, r: Double) = Point.fromLngLat(lon + (fx * f + rx * r) / mLon, lat + (fy * f + ry * r) / mLat)
        fun part(f0: Double, f1: Double, r0: Double, r1: Double, base: Double, top: Double, c: String) {
            val ring = listOf(pt(f0, r0), pt(f1, r0), pt(f1, r1), pt(f0, r1), pt(f0, r0))
            out += Feature.fromGeometry(Polygon.fromLngLats(listOf(ring))).apply {
                addStringProperty("id", id)
                addNumberProperty("base", base); addNumberProperty("top", top)
                addStringProperty("c", c)
                addBooleanProperty("metro", metro)
            }
        }

        val L = s.length; val W = s.width; val H = s.height
        val hl = L / 2; val hw = W / 2

        if (mode == Mode.FERRY) {
            part(-hl, hl - 3, -hw, hw, 0.0, 1.2, "#F2F2F2")
            part(hl - 3, hl, -hw * 0.5, hw * 0.5, 0.0, 1.2, "#F2F2F2")
            part(-hl + 3, hl - 6, -hw + 0.6, hw - 0.6, 1.2, 2.2, color)
            part(-hl + 4, hl - 7, -hw + 0.62, hw - 0.62, 1.4, 2.0, GLASS)
            return out
        }

        val floor = 0.35; val beltLine = 1.15; val windowTop = H - 0.75; val roofLine = H - 0.3
        // alváz és kerekek
        part(-hl + 0.4, hl - 0.4, -hw + 0.2, hw - 0.2, 0.12, floor, UNDER)
        for (a in s.axles) {
            part(a - 0.48, a + 0.48, -hw - 0.03, -hw + 0.3, 0.0, 0.85, DARK)
            part(a - 0.48, a + 0.48, hw - 0.3, hw + 0.03, 0.0, 0.85, DARK)
        }
        // alsó karosszéria (vonalszín)
        part(-hl, hl, -hw, hw, floor, beltLine, color)
        // ablaksor: üveg, kicsit keskenyebb, rajta ablakoszlopok
        part(-hl + 0.05, hl - 0.05, -hw + 0.03, hw - 0.03, beltLine, windowTop, GLASS)
        var p = -hl + 1.4
        while (p < hl - 1.6) { part(p, p + 0.22, -hw, hw, beltLine, windowTop, color); p += 2.1 }
        // homlok és hátfal oszlopai (szélvédő keretezése)
        part(hl - 0.12, hl, -hw, -hw + 0.25, beltLine, windowTop, color)
        part(hl - 0.12, hl, hw - 0.25, hw, beltLine, windowTop, color)
        part(-hl, -hl + 0.12, -hw, -hw + 0.3, beltLine, windowTop, color)
        part(-hl, -hl + 0.12, hw - 0.3, hw, beltLine, windowTop, color)
        // felső sáv és tető
        part(-hl, hl, -hw, hw, windowTop, roofLine, color)
        part(-hl + 0.15, hl - 0.15, -hw + 0.08, hw - 0.08, roofLine, H, roof)

        // ajtók a jobb oldalon (kissé kiállnak, így látszanak)
        if (s.doors > 0) {
            val step = (L - 3.0) / s.doors
            for (i in 0 until s.doors) {
                val c = hl - 1.4 - i * step
                part(c - 0.6, c + 0.6, hw - 0.02, hw + 0.04, floor, windowTop - 0.05, DOOR)
                part(c - 0.04, c + 0.04, hw + 0.04, hw + 0.06, floor, windowTop - 0.05, "#5A626C")
            }
        }
        // csuklók (harmonika) a szekcióhatárokon
        if (s.sections > 1) {
            val sec = L / s.sections
            for (i in 1 until s.sections) {
                val c = -hl + i * sec
                part(c - 0.35, c + 0.35, -hw - 0.02, hw + 0.02, floor, roofLine, JOINT)
            }
        }
        // elöl: fényszórók, viszonylatjelző; hátul: lámpák
        part(hl - 0.03, hl + 0.04, -hw + 0.15, -hw + 0.5, 0.55, 0.8, HEAD)
        part(hl - 0.03, hl + 0.04, hw - 0.5, hw - 0.15, 0.55, 0.8, HEAD)
        part(hl - 0.03, hl + 0.05, -hw + 0.35, hw - 0.35, windowTop + 0.05, roofLine - 0.05, SIGN)
        part(-hl - 0.04, -hl + 0.03, -hw + 0.15, -hw + 0.45, 0.6, 1.0, TAIL)
        part(-hl - 0.04, -hl + 0.03, hw - 0.45, hw - 0.15, 0.6, 1.0, TAIL)

        // tetőberendezések
        when (mode) {
            Mode.METRO -> {
                // a metró harmadik sínről kap áramot: nincs áramszedő, csak lapos tetőegységek
                val sec = L / s.sections
                for (i in 0 until s.sections) { val c = -hl + sec * (i + 0.5); part(c - 1.5, c + 1.5, -hw + 0.5, hw - 0.5, H, H + 0.2, ROOF_EQ) }
            }
            Mode.TRAM, Mode.SUBURBAN_RAIL, Mode.RAIL -> {
                val sec = L / s.sections
                for (i in 0 until s.sections step 2) {
                    val c = -hl + sec * (i + 0.5)
                    part(c - 1.1, c + 1.1, -hw + 0.4, hw - 0.4, H, H + 0.35, ROOF_EQ)
                }
                // áramszedő (pantográf) a középső szekción
                val c = 0.0
                part(c - 0.6, c + 0.6, -0.5, 0.5, H, H + 0.25, POLE)
                part(c - 0.07, c + 0.07, -0.07, 0.07, H + 0.25, H + 1.15, POLE)
                part(c - 0.1, c + 0.1, -0.85, 0.85, H + 1.15, H + 1.25, POLE)
            }
            Mode.TROLLEY -> {
                part(hl - 5.5, hl - 2.5, -hw + 0.4, hw - 0.4, H, H + 0.35, ROOF_EQ)
                // két áramszedő rúd hátrafelé
                part(-1.5, 1.0, -0.6, 0.6, H, H + 0.25, POLE)
                for (r in listOf(-0.35, 0.35)) part(-hl + 0.5, 0.8, r - 0.05, r + 0.05, H + 0.9, H + 1.0, POLE)
            }
            else -> part(hl - 5.0, hl - 2.0, -hw + 0.4, hw - 0.4, H, H + 0.35, ROOF_EQ) // klíma
        }
        return out
    }
}
