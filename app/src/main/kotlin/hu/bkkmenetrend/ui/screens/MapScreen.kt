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
    var feedNow by remember { mutableStateOf(hu.bkkmenetrend.ui.map.VehicleFeed()) }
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
            // Élő járművek; ahol nincs (offline, kulcs nélkül, metró): menetrend szerinti becslés.
            val feed = hu.bkkmenetrend.ui.map.rememberVehicleFeed(
                tt, settings, showVehicles, center, if (zoom < 13) 6000.0 else if (zoom < 15) 3000.0 else 1500.0, zoom,
            )
            androidx.compose.runtime.SideEffect { feedNow = feed }
            val shownVehicles = feed.vehicles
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
                FilterChip(selected = showVehicles, onClick = { showVehicles = !showVehicles }, label = { Text("Járművek") })
                Spacer(Modifier.width(8.dp))
                FilterChip(selected = settings.map3d, onClick = { scope.launch { c.settings.update { it.copy(map3d = !it.map3d) } } },
                    label = { Text("3D") }, leadingIcon = { Icon(Icons.Filled.Layers, null) })
            }
            val note = listOfNotNull(feedNow.note, if (zoom < 14) "Nagyíts rá a megállók megjelenítéséhez" else null)
                .joinToString(" · ").ifBlank { null }
            if (showVehicles && (note != null || feedNow.liveCount > 0)) {
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier.padding(top = 6.dp)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (feedNow.liveCount > 0) LiveBadge(text = "${feedNow.liveCount} jármű élőben")
                        note?.let { Text((if (feedNow.liveCount > 0) "  ·  " else "") + it, style = MaterialTheme.typography.labelMedium) }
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
