package hu.bkkmenetrend.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.bkkmenetrend.core.Place
import hu.bkkmenetrend.core.StopGroup
import hu.bkkmenetrend.data.resolve
import hu.bkkmenetrend.ui.components.ModeIcon
import hu.bkkmenetrend.ui.components.RouteBadges
import hu.bkkmenetrend.ui.components.SectionHeader
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.util.LocationHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Hely kiválasztása: jelenlegi helyzet, kedvencek, előzmények, megállók (offline) és címek (online). */
@Composable
fun PlacePickerScreen(nav: Nav, vm: PlannerViewModel, field: PlaceField) {
    val context = LocalContext.current
    val c = appContainer()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var locating by remember { mutableStateOf(false) }
    var locError by remember { mutableStateOf<String?>(null) }
    var addresses by remember { mutableStateOf<List<Place>>(emptyList()) }
    val favStops by c.favorites.stops.collectAsStateWithLifecycle(emptyList())
    val journeys by c.favorites.journeys.collectAsStateWithLifecycle(emptyList())
    val net by netState()
    val focus = remember { FocusRequester() }

    fun pick(p: Place) { vm.setPlace(field, p); nav.back() }

    fun useLocation() {
        scope.launch {
            locating = true; locError = null
            val loc = LocationHelper.current(context)
            locating = false
            if (loc != null) pick(Place(CURRENT_LOCATION, loc.latitude, loc.longitude))
            else locError = "A helyzet nem határozható meg. Ellenőrizd, hogy be van-e kapcsolva a helymeghatározás."
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) useLocation() else locError = "Helymeghatározási engedély nélkül válassz megállót vagy címet."
    }

    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(query, net.online) {
        addresses = emptyList()
        if (query.length >= 3 && net.online) { delay(450); addresses = vm.geocode(query) }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(if (field == PlaceField.FROM) "Honnan indulsz?" else "Hová utazol?", onBack = nav::back)
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
            placeholder = { Text("Megálló vagy cím") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Törlés") } },
        )
        WithTimetable { tt ->
            val results = remember(query, tt) { tt.index.searchStops(query) }
            LazyColumn(Modifier.fillMaxSize()) {
                if (query.isBlank()) {
                    item {
                        ListItem(
                            headlineContent = { Text(CURRENT_LOCATION) },
                            supportingContent = { Text(locError ?: "GPS / hálózati helymeghatározás") },
                            leadingContent = { if (locating) CircularProgressIndicator(Modifier.padding(2.dp)) else Icon(Icons.Filled.MyLocation, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.clickableItem {
                                if (LocationHelper.hasPermission(context)) useLocation()
                                else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                        )
                    }
                    val favGroups = favStops.mapNotNull { tt.index.resolve(it) }
                    if (favGroups.isNotEmpty()) {
                        item { SectionHeader("Kedvenc megállók") }
                        items(favGroups, key = { "f" + it.key }) { g -> StopItem(tt.index.tt, g, Icons.Filled.Star) { pick(g.toPlace()) } }
                    }
                    val recent = journeys.flatMap { listOf(it.toName to Place(it.toName, it.toLat, it.toLon, it.toKey), it.fromName to Place(it.fromName, it.fromLat, it.fromLon, it.fromKey)) }
                        .distinctBy { it.first }.take(8)
                    if (recent.isNotEmpty()) {
                        item { SectionHeader("Előzmények") }
                        items(recent, key = { "r" + it.first }) { (name, p) ->
                            ListItem(
                                headlineContent = { Text(name) },
                                leadingContent = { Icon(Icons.Filled.History, null) },
                                modifier = Modifier.clickableItem { pick(p) },
                                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                            )
                        }
                    }
                } else {
                    if (results.isNotEmpty()) item { SectionHeader("Megállók (offline is)") }
                    items(results, key = { "s" + it.key }) { g -> StopItem(tt.index.tt, g, null) { pick(g.toPlace()) } }
                    if (addresses.isNotEmpty()) {
                        item { SectionHeader("Címek (online keresés)") }
                        items(addresses, key = { "a" + it.name + it.lat }) { p ->
                            ListItem(
                                headlineContent = { Text(p.name) },
                                leadingContent = { Icon(Icons.Filled.Home, null) },
                                modifier = Modifier.clickableItem { pick(p) },
                                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                            )
                        }
                    }
                    if (!net.online) item {
                        Text("Címkeresés csak internetkapcsolattal érhető el; megállók offline is kereshetők.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp))
                    }
                    if (results.isEmpty() && addresses.isEmpty() && net.online && query.length >= 3) item {
                        Text("Nincs találat.", modifier = Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

fun StopGroup.toPlace() = Place(name, lat, lon, key)

@Composable
fun StopItem(tt: hu.bkkmenetrend.core.Timetable, g: StopGroup, icon: androidx.compose.ui.graphics.vector.ImageVector?, distance: String? = null, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(g.name) },
        supportingContent = {
            Column {
                RouteBadges(g.routes.map { tt.routes[it] }, max = 10, modifier = Modifier.padding(top = 4.dp))
            }
        },
        leadingContent = {
            if (icon != null) Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            else g.modes.firstOrNull()?.let { ModeIcon(it) } ?: Icon(Icons.Filled.Place, null)
        },
        trailingContent = distance?.let { { Text(it, style = MaterialTheme.typography.labelMedium) } },
        modifier = Modifier.clickableItem(onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

fun Modifier.clickableItem(onClick: () -> Unit): Modifier =
    this.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
