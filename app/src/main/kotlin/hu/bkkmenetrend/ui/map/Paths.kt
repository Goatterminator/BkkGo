package hu.bkkmenetrend.ui.map

import hu.bkkmenetrend.core.Timetable

/**
 * Egy minta útvonala két pozíció között. Ha van geometria (shape), azt vágjuk ki
 * a megállókhoz legközelebbi pontoknál, különben a megállókat kötjük össze.
 */
fun patternPath(tt: Timetable, patternIndex: Int, fromPos: Int = 0, toPos: Int = -1): MapLine {
    val p = tt.patterns[patternIndex]
    val end = if (toPos < 0) p.stops.size - 1 else toPos
    val route = tt.routes[p.routeIndex]
    val shape = if (p.shapeIndex >= 0) tt.shapes.getOrNull(p.shapeIndex) else null
    if (shape != null && shape.latE6.size >= 2) {
        fun nearest(stop: Int, startAt: Int): Int {
            val la = tt.stops.lat[stop]; val lo = tt.stops.lon[stop]
            var best = startAt; var bd = Double.MAX_VALUE
            for (i in startAt until shape.latE6.size) {
                val dla = shape.latE6[i] / 1e6 - la; val dlo = (shape.lonE6[i] / 1e6 - lo) * 0.68
                val d = dla * dla + dlo * dlo
                if (d < bd) { bd = d; best = i }
            }
            return best
        }
        val a = if (fromPos == 0) 0 else nearest(p.stops[fromPos], 0)
        val b = if (end == p.stops.size - 1) shape.latE6.size - 1 else nearest(p.stops[end], a)
        if (b > a) {
            return MapLine(route.color, DoubleArray(b - a + 1) { shape.latE6[a + it] / 1e6 }, DoubleArray(b - a + 1) { shape.lonE6[a + it] / 1e6 })
        }
    }
    val idx = (fromPos..end).map { p.stops[it] }
    return MapLine(route.color, DoubleArray(idx.size) { tt.stops.lat[idx[it]] }, DoubleArray(idx.size) { tt.stops.lon[idx[it]] })
}
