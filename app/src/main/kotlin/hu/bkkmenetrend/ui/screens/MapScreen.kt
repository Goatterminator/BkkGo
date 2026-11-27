package hu.bkkmenetrend.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.bkkmenetrend.core.Geo
import hu.bkkmenetrend.core.estimatedPositions
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.data.realtime.Live
import hu.bkkmenetrend.data.realtime.Vehicle
import hu.bkkmenetrend.ui.components.LiveBadge
import hu.bkkmenetrend.ui.map.BUDAPEST_CENTER
import hu.bkkmenetrend.ui.map.CameraRequest
import hu.bkkmenetrend.ui.map.MapStop
import hu.bkkmenetrend.ui.map.MapVehicle
import hu.bkkmenetrend.ui.map.TransitMap
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.util.LocationHelper
import kotlinx.coroutines.launch

/** Teljes képernyős térkép: megállók a látható területen, élő járművek (ha elérhető), opcionális 3D. */
@Composable
fun MapScreen(nav: Nav, settings: Settings) {
    val c = appContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val net by netState()
    var center by remember { mutableStateOf(BUDAPEST_CENTER.lat to BUDAPEST_CENTER.lon) }
    var zoom by remember { mutableStateOf(BUDAPEST_CENTER.zoom) }
    var cam by remember { mutableStateOf(BUDAPEST_CENTER.copy(zoom = 13.0)) }
    var token by remember { mutableIntStateOf(0) }
    var me by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var showVehicles by remember { mutableStateOf(true) }
    var vehicles by remember { mutableStateOf<List<Vehicle>>(emptyList()) }
    var liveNote by remember { mutableStateOf<String?>(null) }
    var estTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(5_000); estTick++ } }
    val collectedList by c.games.collected.collectAsStateWithLifecycle(emptyList())
    val collectedKeys = remember(collectedList) { collectedList.map { it.key }.toSet() }

    fun locate() = scope.launch {
        LocationHelper.current(context)?.let { l ->
            me = l.latitude to l.longitude
            token++; cam = CameraRequest(l.latitude, l.longitude, 16.0, token)
            c.timetable.current?.let { tt ->
                c.games.collectQuietly(tt.index, l.latitude, l.longitude)?.let { name ->
                    android.widget.Toast.makeText(context, "🏅 Új pecsét: $name", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.any { it }) locate() }
    LaunchedEffect(Unit) { if (LocationHelper.hasPermission(context)) locate() }

    produceTicking(listOf(showVehicles, net.online), 15_000) {
        if (!showVehicles) { vehicles = emptyList(); liveNote = null; return@produceTicking }
        when (val r = c.realtime.vehicles()) {
            is Live.Ok -> { vehicles = r.data; liveNote = null }
            Live.NoKey -> { vehicles = emptyList(); liveNote = "Élő járművekhez BKK API-kulcs kell (Beállítások)" }
            Live.Offline -> { vehicles = emptyList(); liveNote = "Offline: élő járműadatok nem érhetők el" }
            is Live.Error -> { vehicles = emptyList(); liveNote = "Élő adat nem érhető el: ${r.message}" }
        }
    }

    Box(Modifier.fillMaxSize()) {
        WithTimetable { tt ->
            val t = tt.index.tt
            val radius = when { zoom >= 16 -> 600.0; zoom >= 15 -> 1000.0; zoom >= 14 -> 1600.0; else -> 0.0 }
            val stops = remember(center, radius, tt, collectedKeys) {
                if (radius == 0.0) emptyList() else tt.index.grid.near(center.first, center.second, radius).take(400)
                    .filter { t.stopPatterns[it.first].isNotEmpty() }
                    .map { (s, _) ->
                        val g = tt.index.groupOf(s)
                        if (g.key in collectedKeys) MapStop(g.key, g.name, t.stops.lat[s], t.stops.lon[s], 0xFFFFB300.toInt(), selected = true)
                        else MapStop(g.key, g.name, t.stops.lat[s], t.stops.lon[s], g.routes.firstOrNull()?.let { t.routes[it].color } ?: 0xFF2F5DA8.toInt())
                    }
            }
            // Metrók: föld alatt nincs élő pozíció, ezért menetrend alapján becsüljük (jelölve).
            val estimates = remember(estTick, tt, showVehicles) {
                if (!showVehicles) emptyList() else
                    tt.index.estimatedPositions(System.currentTimeMillis() / 1000) { it.mode == hu.bkkmenetrend.core.Mode.METRO }
            }
            val shownVehicles = remember(vehicles, estimates, center, zoom) {
                val r = if (zoom < 13) 6000.0 else 3000.0
                val live = vehicles.filter { Geo.distance(it.lat, it.lon, center.first, center.second) < r }.take(300).mapNotNull { v ->
                    val ri = t.routeIndexById[v.routeId] ?: return@mapNotNull null
                    val route = t.routes[ri]
                    MapVehicle(v.tripId.ifEmpty { v.id }, v.lat, v.lon, v.bearing, route.color, route.textColor, route.shortName, route.mode)
                }
                val liveRoutes = live.map { it.label }.toSet()
                val est = estimates.filter { t.routes[it.routeIndex].shortName !in liveRoutes }.map { e ->
                    val route = t.routes[e.routeIndex]
                    MapVehicle("est:" + e.tripId, e.lat, e.lon, e.bearing, route.color, route.textColor, route.shortName, route.mode, estimated = true)
                }
                live + est
            }
            TransitMap(
                Modifier.fillMaxSize(), camera = cam, stops = stops, vehicles = shownVehicles, me = me,
                enable3d = settings.map3d, offlineMapPath = settings.offlineMapPath,
                onStopClick = { nav.to(Dest.stop(it)) },
                onVehicleClick = { raw -> val id = raw.removePrefix("est:"); if (t.tripLocator.containsKey(id)) nav.to(Dest.trip(id)) },
                onCameraIdle = { lat, lon, z -> center = lat to lon; zoom = z },
                // állapotsor + a felső gombsor magassága: az iránytű a gombok mellé, jobbra kerül
                compassTop = with(androidx.compose.ui.platform.LocalDensity.current) {
                    androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(this).toDp()
                } + 16.dp,
            )
        }
        Column(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(12.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = showVehicles, onClick = { showVehicles = !showVehicles }, label = { Text("Élő járművek") })
                Spacer(Modifier.width(8.dp))
                FilterChip(selected = settings.map3d, onClick = { scope.launch { c.settings.update { it.copy(map3d = !it.map3d) } } },
                    label = { Text("3D") }, leadingIcon = { Icon(Icons.Filled.Layers, null) })
            }
            val note = listOfNotNull(liveNote ?: if (zoom < 14) "Nagyíts rá a megállók megjelenítéséhez" else null,
                if (showVehicles) "metrók: menetrend szerinti becslés" else null).joinToString(" · ").ifBlank { null }
            if (note != null || (showVehicles && vehicles.isNotEmpty())) {
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier.padding(top = 6.dp)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        if (liveNote == null && vehicles.isNotEmpty()) LiveBadge(text = "${vehicles.size} jármű élőben")
                        note?.let { Text((if (vehicles.isNotEmpty() && liveNote == null) "  ·  " else "") + it, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
        }
        SmallFloatingActionButton(
            onClick = { if (LocationHelper.hasPermission(context)) locate() else perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp, 16.dp, 16.dp, 36.dp),
        ) { Icon(Icons.Filled.MyLocation, "Saját helyzetem") }
    }
}
