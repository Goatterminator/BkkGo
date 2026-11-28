package hu.bkkmenetrend.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import hu.bkkmenetrend.core.Geo
import hu.bkkmenetrend.core.Mode
import hu.bkkmenetrend.core.estimatedPositions
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.data.TimetableState
import hu.bkkmenetrend.data.realtime.Live
import hu.bkkmenetrend.data.realtime.Vehicle
import hu.bkkmenetrend.ui.screens.appContainer
import hu.bkkmenetrend.ui.screens.netState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Mit mutatunk és miért — a felületen ebből írjuk ki az állapotot. */
data class VehicleFeed(
    val vehicles: List<MapVehicle> = emptyList(),
    val liveCount: Int = 0,
    val estimatedCount: Int = 0,
    /** Élő járművek száma az egész hálózaton (nem csak a környéken). */
    val totalLive: Int = 0,
    /** Felhasználónak szóló magyarázat (pl. „menetrend szerinti becslés”). */
    val note: String? = null,
)

/**
 * Járművek a térképre:
 *  - online + API-kulcs: élő pozíciók (15 mp-enként), a hiányzó vonalakra (pl. metró) becslés;
 *  - kulcs nélkül vagy offline: ha a beállítás engedi, minden jármű menetrend alapján becsülve,
 *    folyamatosan mozogva (közelről ~2×/mp frissítés).
 * A becsült járművek mindig `estimated = true` jelölést kapnak.
 */
@Composable
fun rememberVehicleFeed(
    tt: TimetableState.Ready,
    settings: Settings,
    enabled: Boolean,
    center: Pair<Double, Double>,
    radiusM: Double,
    zoom: Double,
    routeFilter: (Int) -> Boolean = { true },
    tripFilter: String? = null,
): VehicleFeed {
    val c = appContainer()
    val net by netState()
    val t = tt.index.tt
    var live by remember { mutableStateOf<List<Vehicle>>(emptyList()) }
    var liveStatus by remember { mutableStateOf<Live<*>?>(null) }
    var feed by remember { mutableStateOf(VehicleFeed()) }
    val centerNow by rememberUpdatedState(center)
    val radiusNow by rememberUpdatedState(radiusM)
    val zoomNow by rememberUpdatedState(zoom)
    val routeOk by rememberUpdatedState(routeFilter)

    // élő adatok
    LaunchedEffect(enabled, net.online, settings.apiKey) {
        live = emptyList(); liveStatus = null
        if (!enabled) return@LaunchedEffect
        while (isActive) {
            val r = c.realtime.vehicles()
            liveStatus = r
            live = (r as? Live.Ok)?.data.orEmpty()
            delay(15_000)
        }
    }

    // összefésülés + becslés, közelről sűrűbben (folyamatos mozgás)
    LaunchedEffect(enabled, live, settings.estimatedVehicles, tripFilter, tt) {
        if (!enabled) { feed = VehicleFeed(); return@LaunchedEffect }
        while (isActive) {
            val ctr = centerNow; val rad = radiusNow
            val result = withContext(Dispatchers.Default) {
                val liveVeh = live.asSequence()
                    .filter { tripFilter == null || it.tripId == tripFilter }
                    .filter { Geo.distance(it.lat, it.lon, ctr.first, ctr.second) < rad }
                    .mapNotNull { v ->
                        val ri = t.routeIndexById[v.routeId] ?: return@mapNotNull null
                        if (!routeOk(ri)) return@mapNotNull null
                        val r = t.routes[ri]
                        MapVehicle(v.tripId.ifEmpty { v.id }, v.lat, v.lon, v.bearing, r.color, r.textColor, r.shortName, r.mode)
                    }.take(400).toList()
                val haveLive = liveVeh.isNotEmpty()
                val liveRoutes = liveVeh.map { it.label }.toSet()
                // Ha van élő adat: csak a hiányzó metrókat becsüljük. Ha nincs: (beállítástól függően) mindent.
                val estimateAll = !haveLive && settings.estimatedVehicles
                val dLat = rad / 111_320.0; val dLon = rad / (111_320.0 * kotlin.math.cos(Math.toRadians(ctr.first)))
                val box = doubleArrayOf(ctr.first - dLat, ctr.second - dLon, ctr.first + dLat, ctr.second + dLon)
                val est = tt.index.estimatedPositions(System.currentTimeMillis() / 1000, box) { r ->
                    (estimateAll || (r.mode == Mode.METRO && r.shortName !in liveRoutes)) && routeOk(t.routeIndexById[r.id] ?: -1)
                }.asSequence()
                    .filter { tripFilter == null || it.tripId == tripFilter }
                    .take(500)
                    .map { e ->
                        val r = t.routes[e.routeIndex]
                        MapVehicle("est:" + e.tripId, e.lat, e.lon, e.bearing, r.color, r.textColor, r.shortName, r.mode, estimated = true)
                    }.toList()
                val note = when {
                    haveLive && est.isNotEmpty() -> "metrók: menetrend szerinti becslés"
                    !haveLive && est.isNotEmpty() -> when {
                        !net.online -> "Offline: menetrend szerinti becslés"
                        !settings.hasApiKey -> "Menetrend szerinti becslés (élő adathoz API-kulcs kell)"
                        else -> "Élő adat nem érhető el: menetrend szerinti becslés"
                    }
                    !haveLive && !settings.estimatedVehicles && liveStatus !is Live.Ok ->
                        if (!net.online) "Offline: élő járműadatok nem érhetők el" else if (!settings.hasApiKey) "Élő járművekhez API-kulcs kell" else null
                    else -> null
                }
                VehicleFeed(liveVeh + est, liveVeh.size, est.size, totalLive = live.size, note = note)
            }
            feed = result
            // közelről folyamatosabb mozgás; ha nincs becsült jármű, ritkábban
            delay(if (result.estimatedCount == 0) 3_000 else if (zoomNow >= 15) 500 else if (zoomNow >= 13) 1_000 else 2_000)
        }
    }
    return feed
}
