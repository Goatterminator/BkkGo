package hu.bkkmenetrend.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DepartureBoard
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.ui.components.BannerKind
import hu.bkkmenetrend.ui.components.EmptyState
import hu.bkkmenetrend.ui.components.InfoBanner
import hu.bkkmenetrend.ui.components.LineBadge
import hu.bkkmenetrend.ui.map.CameraRequest
import hu.bkkmenetrend.ui.map.MapStop
import hu.bkkmenetrend.ui.map.TransitMap
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav
import kotlinx.coroutines.launch

@Composable
fun StopScreen(nav: Nav, settings: Settings, key: String) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val favs by c.favorites.stops.collectAsStateWithLifecycle(emptyList())
    val activity = androidx.compose.ui.platform.LocalContext.current as androidx.activity.ComponentActivity
    val planner: PlannerViewModel = viewModel(activity)
    WithTimetable { tt ->
        val g = tt.index.groupByKey[key]
        if (g == null) {
            Column { AppTopBar("Megálló", onBack = nav::back); EmptyState(Icons.Filled.DepartureBoard, "A megálló nem található", "Lehet, hogy a frissített menetrendben megváltozott.") }
            return@WithTimetable
        }
        val isFav = favs.any { it.key == g.key }
        var filter by remember(key) { mutableIntStateOf(-1) }
        val board = rememberDepartureBoard(tt, g, routeFilter = filter)
        val net by netState()
        val now = nowTicker(15_000)
        val t = tt.index.tt
        Column(Modifier.fillMaxSize()) {
            AppTopBar(g.name, onBack = nav::back, subtitle = g.modes.joinToString(" · ") { it.labelHu }) {
                IconButton(onClick = {
                    val nowS = System.currentTimeMillis() / 1000
                    board.departures.filter { board.effectiveTime(it) > nowS + 60 }.minByOrNull { board.effectiveTime(it) }?.let { d ->
                        c.games.waiting.value = hu.bkkmenetrend.data.WaitTarget(
                            "${t.routes[d.routeIndex].shortName} → ${d.headsign} · ${g.name}", board.effectiveTime(d))
                    }
                    nav.tab(Dest.GAMES)
                }) { Icon(Icons.Filled.SportsEsports, "Játék, amíg vársz") }
                IconButton(onClick = { planner.setPlace(PlaceField.TO, g.toPlace()); nav.to(Dest.PLANNER) }) {
                    Icon(Icons.Filled.Directions, "Útvonaltervezés ide")
                }
                IconButton(onClick = { scope.launch { c.favorites.toggleStop(tt.index, g, isFav) } }) {
                    Icon(if (isFav) Icons.Filled.Star else Icons.Outlined.StarOutline, if (isFav) "Eltávolítás a kedvencekből" else "Hozzáadás a kedvencekhez")
                }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    TransitMap(
                        Modifier.fillMaxWidth().height(170.dp),
                        camera = CameraRequest(g.lat, g.lon, 16.5, token = g.key.hashCode()),
                        stops = g.members.map { s -> MapStop(t.stops.ids[s], t.stops.names[s], t.stops.lat[s], t.stops.lon[s], 0xFF2F5DA8.toInt(), true) },
                        enable3d = settings.map3d, offlineMapPath = settings.offlineMapPath,
                    )
                }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = filter < 0, onClick = { filter = -1 }, label = { Text("Összes") })
                        g.routes.forEach { r ->
                            FilterChip(selected = filter == r, onClick = { filter = if (filter == r) -1 else r },
                                label = { LineBadge(t.routes[r]) })
                        }
                    }
                }
                liveStatusText(board.liveStatus, net.online)?.let { msg ->
                    item {
                        InfoBanner(msg, if (net.online) BannerKind.INFO else BannerKind.OFFLINE, Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            actionLabel = if (board.liveStatus is hu.bkkmenetrend.data.realtime.Live.NoKey && net.online) "Beállítás" else null,
                            onAction = { nav.to(Dest.SETTINGS) })
                    }
                }
                val list = board.departures.filter { board.effectiveTime(it) >= now - 30 }.sortedBy { board.effectiveTime(it) }
                if (list.isEmpty()) item {
                    EmptyState(Icons.Filled.DepartureBoard, "Nincs indulás a következő másfél órában",
                        "Előfordulhat, hogy ebben az időszakban nem közlekedik járat ebből a megállóból.")
                }
                items(list, key = { it.tripId + it.stop }) { d ->
                    DepartureRow(t, d, board, now, showStopName = false) { nav.to(Dest.trip(d.tripId, d.pos, d.serviceDay)) }
                    HorizontalDivider(Modifier.padding(start = 80.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
                item {
                    Text("Forrás: BKK menetrendi adatok (GTFS ${tt.meta.feedVersion})" +
                        if (board.liveFresh) " és BKK FUTÁR valós idejű adatok." else ".",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp))
                }
            }
        }
    }
}
