package hu.bkkmenetrend.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.data.realtime.Live
import hu.bkkmenetrend.data.realtime.Vehicle
import hu.bkkmenetrend.ui.components.EmptyState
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
import kotlinx.coroutines.launch

/** Vonal adatlap: irányok, megállók, térkép és élő járművek. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RouteScreen(nav: Nav, settings: Settings, routeId: String, dirArg: Int) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val favs by c.favorites.routes.collectAsStateWithLifecycle(emptyList())
    val net by netState()
    WithTimetable { tt ->
        val t = tt.index.tt
        val ri = t.routeIndexById[routeId]
        if (ri == null) {
            Column { AppTopBar("Vonal", onBack = nav::back); EmptyState(Icons.Filled.Route, "A vonal nem található", "A menetrendi adatok frissülhettek.") }
            return@WithTimetable
        }
        val route = t.routes[ri]
        // Irányonként a legtöbb járatot tartalmazó minta a jellemző útvonal.
        val main = remember(ri) {
            tt.index.tt.patternsOfRoute(ri).groupBy { t.patterns[it].direction }
                .toSortedMap().values.map { list -> list.maxBy { t.patterns[it].tripCount } }
        }
        var tab by remember(ri) { mutableIntStateOf(main.indexOfFirst { t.patterns[it].direction == dirArg }.coerceAtLeast(0)) }
        val pi = main.getOrNull(tab) ?: return@WithTimetable
        val p = t.patterns[pi]
        val isFav = favs.any { it.routeId == route.id }
        var vehicles by remember { mutableStateOf(emptyList<Vehicle>()) }
        produceTicking(listOf(route.id, net.online), 15_000) {
            vehicles = (c.realtime.vehicles() as? Live.Ok)?.data?.filter { it.routeId == route.id }.orEmpty()
        }
        val line = remember(pi) { patternPath(t, pi) }

        Column(Modifier.fillMaxSize()) {
            AppTopBar("${route.shortName} — ${route.mode.labelHu}", onBack = nav::back, subtitle = route.longName) {
                IconButton(onClick = { scope.launch { c.favorites.toggleRoute(route, isFav) } }) {
                    Icon(if (isFav) Icons.Filled.Star else Icons.Outlined.StarOutline, if (isFav) "Eltávolítás a kedvencekből" else "Hozzáadás a kedvencekhez")
                }
            }
            if (main.size > 1) PrimaryTabRow(selectedTabIndex = tab) {
                main.forEachIndexed { i, mp ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text("→ ${t.patterns[mp].headsign}", maxLines = 1, overflow = TextOverflow.Ellipsis) })
                }
            }
            TransitMap(
                Modifier.fillMaxWidth().height(220.dp),
                camera = CameraRequest(line.lats[0], line.lons[0], 13.0, token = pi, bounds = line.lats.indices.map { line.lats[it] to line.lons[it] }),
                stops = p.stops.map { s -> MapStop(t.stops.ids[s], t.stops.names[s], t.stops.lat[s], t.stops.lon[s], route.color) },
                lines = listOf(line),
                vehicles = vehicles.map { MapVehicle(it.id, it.lat, it.lon, it.bearing, route.color, route.textColor, route.shortName, route.mode) },
                enable3d = settings.map3d, offlineMapPath = settings.offlineMapPath,
                onStopClick = { id -> t.stopIndexById[id]?.let { nav.to(Dest.stop(tt.index.groupOf(it).key)) } },
            )
            Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LineBadge(route, large = true)
                Spacer(Modifier.width(10.dp))
                if (vehicles.isNotEmpty()) LiveBadge(text = "${vehicles.size} jármű élőben a térképen")
                else Text(if (net.online) "${p.stops.size} megálló" else "Offline: élő járműadatok nem érhetők el",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(p.stops.toList()) { i, s ->
                    Row(Modifier.fillMaxWidth().clickableItem { nav.to(Dest.stop(tt.index.groupOf(s).key)) }.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}.", Modifier.width(36.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(t.stops.names[s], Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        if (t.stops.wheelchair[s].toInt() == 1) WheelchairMark()
                    }
                    HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
