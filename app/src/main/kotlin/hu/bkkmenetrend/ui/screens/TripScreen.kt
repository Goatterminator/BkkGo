package hu.bkkmenetrend.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.core.nowServiceTime
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.data.realtime.Live
import hu.bkkmenetrend.data.realtime.Vehicle
import hu.bkkmenetrend.ui.components.BannerKind
import hu.bkkmenetrend.ui.components.EmptyState
import hu.bkkmenetrend.ui.components.InfoBanner
import hu.bkkmenetrend.ui.components.LineBadge
import hu.bkkmenetrend.ui.components.LiveBadge
import hu.bkkmenetrend.ui.components.WheelchairMark
import hu.bkkmenetrend.ui.map.CameraRequest
import hu.bkkmenetrend.ui.map.MapStop
import hu.bkkmenetrend.ui.map.MapVehicle
import hu.bkkmenetrend.ui.map.TransitMap
import hu.bkkmenetrend.ui.map.patternPath
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.util.Fmt

/** Egy konkrét járat menete, megállónkénti időpontokkal és (ha elérhető) élő pozícióval. */
@Composable
fun TripScreen(nav: Nav, settings: Settings, tripId: String, stopPos: Int, dayArg: Int) {
    val c = appContainer()
    val net by netState()
    WithTimetable { tt ->
        val t = tt.index.tt
        val loc = t.tripLocator[tripId]
        if (loc == null) {
            Column { AppTopBar("Járat", onBack = nav::back); EmptyState(Icons.Filled.Route, "A járat nem található", "A menetrendi adatok frissülhettek.") }
            return@WithTimetable
        }
        val pi = (loc ushr 32).toInt(); val trip = (loc and 0xFFFFFFFFL).toInt()
        val p = t.patterns[pi]
        val route = t.routes[p.routeIndex]
        val day = if (dayArg >= 0) dayArg else nowServiceTime().first
        val feed = hu.bkkmenetrend.ui.map.rememberVehicleFeed(tt, settings, true, t.stops.lat[p.stops[0]] to t.stops.lon[p.stops[0]], 60_000.0, 14.0,
            routeFilter = { it == p.routeIndex }, tripFilter = tripId)
        val mv = feed.vehicles.firstOrNull()
        val vehicle = mv?.let { Vehicle(it.id, "", "", tripId, route.id, it.lat, it.lon, it.bearing, if (it.estimated) 0L else System.currentTimeMillis() / 1000, "") }
        val estimated = mv?.estimated == true
        val now = nowTicker(15_000)
        val line = remember(pi) { patternPath(t, pi) }
        val list = rememberLazyListState()
        LaunchedEffect(Unit) { if (stopPos > 2) list.scrollToItem(stopPos - 1) }
        Column(Modifier.fillMaxSize()) {
            AppTopBar("${route.shortName} → ${p.headsign}", onBack = nav::back, subtitle = "${route.mode.labelHu} · ${Fmt.dayName(day)}") {
                IconButton(onClick = { nav.to(Dest.route(route.id, p.direction)) }) { Icon(Icons.AutoMirrored.Filled.List, "Vonal összes megállója") }
            }
            TransitMap(
                Modifier.fillMaxWidth().height(220.dp),
                camera = vehicle?.let { CameraRequest(it.lat, it.lon, 15.5, token = 1) }
                    ?: CameraRequest(line.lats[0], line.lons[0], 13.0, token = 0, bounds = line.lats.indices.map { line.lats[it] to line.lons[it] }),
                stops = p.stops.mapIndexed { i, s -> MapStop(t.stops.ids[s], t.stops.names[s], t.stops.lat[s], t.stops.lon[s], route.color, i == stopPos) },
                lines = listOf(line),
                vehicles = listOfNotNull(mv),
                enable3d = settings.map3d, offlineMapPath = settings.offlineMapPath,
                onStopClick = { id -> t.stopIndexById[id]?.let { nav.to(Dest.stop(tt.index.groupOf(it).key)) } },
            )
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LineBadge(route, large = true)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    if (vehicle != null && !estimated) LiveBadge(text = "élő járműpozíció")
                    else if (vehicle != null) Text("Becsült helyzet a menetrend alapján (nem élő adat)",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else Text(if (net.online) "Élő pozíció nem elérhető ehhez a járathoz" else "Offline: csak menetrend szerinti adatok",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    vehicle?.label?.takeIf { it.isNotBlank() }?.let {
                        Text("Jármű: $it ${vehicle?.licensePlate.orEmpty()}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (p.tripWheelchair[trip].toInt() == 1) WheelchairMark()
            }
            LazyColumn(Modifier.fillMaxSize(), state = list) {
                items(p.stops.indices.toList()) { pos ->
                    val s = p.stops[pos]
                    val epoch = Fmt.epoch(day, t.tripDep(p, trip, pos))
                    val passed = epoch < now - 30
                    val isVehicleHere = vehicle?.stopId == t.stops.ids[s]
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                            .clickableItem { nav.to(Dest.stop(tt.index.groupOf(s).key)) }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(Fmt.clock(epoch), Modifier.width(56.dp), style = MaterialTheme.typography.bodyMedium,
                            color = if (passed) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (pos == stopPos) FontWeight.Bold else FontWeight.Normal)
                        Box(Modifier.width(24.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            Box(Modifier.width(4.dp).fillMaxHeight().background(Color(route.color).copy(alpha = if (passed) 0.35f else 1f)))
                            Box(Modifier.size(if (pos == stopPos || isVehicleHere) 14.dp else 10.dp).clip(CircleShape)
                                .background(if (isVehicleHere) MaterialTheme.colorScheme.tertiary else Color(route.color)))
                        }
                        Text(t.stops.names[s], Modifier.padding(start = 10.dp, top = 12.dp, bottom = 12.dp).weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (passed) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (pos == stopPos) FontWeight.SemiBold else FontWeight.Normal)
                        if (t.stops.wheelchair[s].toInt() == 1) WheelchairMark()
                    }
                }
                item {
                    InfoBanner("Az időpontok a menetrend szerintiek; a járművek valós idejű helyzete eltérhet.",
                        BannerKind.INFO, Modifier.padding(16.dp))
                }
            }
        }
    }
}
