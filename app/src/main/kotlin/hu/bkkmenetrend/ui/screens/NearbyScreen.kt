package hu.bkkmenetrend.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.ui.components.EmptyState
import hu.bkkmenetrend.ui.map.CameraRequest
import hu.bkkmenetrend.ui.map.MapStop
import hu.bkkmenetrend.ui.map.TransitMap
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.util.Fmt
import hu.bkkmenetrend.util.LocationHelper
import kotlinx.coroutines.launch

/** Közeli megállók listában és térképen. Helymeghatározás nélkül a térkép közepét használjuk. */
@Composable
fun NearbyScreen(nav: Nav, settings: Settings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appC = appContainer()
    var showMap by rememberSaveable { mutableStateOf(false) }
    var me by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var center by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locating by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var camToken by remember { mutableIntStateOf(0) }

    fun locate() = scope.launch {
        locating = true
        LocationHelper.current(context)?.let { loc ->
            me = loc.latitude to loc.longitude; center = me; camToken++
            appC.timetable.current?.let { tt ->
                appC.games.collectQuietly(tt.index, loc.latitude, loc.longitude)?.let { name ->
                    android.widget.Toast.makeText(context, "🏅 Új pecsét: $name", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
        locating = false
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) locate() else denied = true
    }
    LaunchedEffect(Unit) {
        if (LocationHelper.hasPermission(context)) locate()
        else perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Közeli megállók", onBack = nav::back) {
            IconButton(onClick = { locate() }) { Icon(Icons.Filled.MyLocation, "Helyzetem frissítése") }
            IconButton(onClick = { showMap = !showMap }) {
                Icon(if (showMap) Icons.AutoMirrored.Filled.List else Icons.Filled.Map, if (showMap) "Lista nézet" else "Térkép nézet")
            }
        }
        if (locating) LinearProgressIndicator(Modifier.fillMaxWidth())
        WithTimetable { tt ->
            val c = center
            if (c == null) {
                EmptyState(Icons.Filled.NearMe, if (denied) "Helymeghatározás nélkül" else "Helyzet keresése…",
                    if (denied) "Engedélyezd a helymeghatározást, vagy nézd meg a térképen a megállókat." else "Egy pillanat…") {
                    Button(onClick = { center = 47.4979 to 19.0402; showMap = true; camToken++ }) { Text("Térkép megnyitása (Belváros)") }
                }
                return@WithTimetable
            }
            val near = remember(c, tt) { tt.index.nearbyGroups(c.first, c.second, 700.0, 40) }
            if (showMap) {
                TransitMap(
                    Modifier.fillMaxSize(),
                    camera = CameraRequest(c.first, c.second, 16.0, token = camToken),
                    stops = near.flatMap { (g, _) ->
                        g.members.map { s -> MapStop(g.key, g.name, tt.index.tt.stops.lat[s], tt.index.tt.stops.lon[s],
                            g.routes.firstOrNull()?.let { tt.index.tt.routes[it].color } ?: 0xFF2F5DA8.toInt()) }
                    },
                    me = me, enable3d = settings.map3d, offlineMapPath = settings.offlineMapPath,
                    onStopClick = { key -> nav.to(Dest.stop(key)) },
                    onCameraIdle = { lat, lon, zoom ->
                        if (zoom >= 14.5 && hu.bkkmenetrend.core.Geo.distance(lat, lon, c.first, c.second) > 250) center = lat to lon
                    },
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    if (me == null) item {
                        Text("A térkép középpontja körüli megállók láthatók.", Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (near.isEmpty()) item {
                        EmptyState(Icons.Filled.NearMe, "Nincs megálló a közelben", "700 méteren belül nem található BKK megálló.")
                    }
                    items(near, key = { it.first.key }) { (g, d) ->
                        StopItem(tt.index.tt, g, null, distance = "${Fmt.meters(d.toInt())} · ${(hu.bkkmenetrend.core.Geo.walkSeconds(d) + 59) / 60} p") {
                            nav.to(Dest.stop(g.key))
                        }
                    }
                }
            }
        }
    }
}
