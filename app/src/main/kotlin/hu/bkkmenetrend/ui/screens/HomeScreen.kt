package hu.bkkmenetrend.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.bkkmenetrend.core.StopGroup
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.data.TimetableState
import hu.bkkmenetrend.data.db.SavedJourney
import hu.bkkmenetrend.data.fromPlace
import hu.bkkmenetrend.data.resolve
import hu.bkkmenetrend.data.toPlace
import hu.bkkmenetrend.ui.components.BannerKind
import hu.bkkmenetrend.ui.components.IconTile
import hu.bkkmenetrend.ui.components.IosSearchField
import hu.bkkmenetrend.data.HomeBlock
import androidx.compose.ui.graphics.Color
import hu.bkkmenetrend.ui.components.InfoBanner
import hu.bkkmenetrend.ui.components.ListCard
import hu.bkkmenetrend.ui.components.SectionHeader
import hu.bkkmenetrend.ui.components.StatusPill
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav

@Composable
fun HomeScreen(nav: Nav, planner: PlannerViewModel, settings: Settings) {
    val c = appContainer()
    val st by timetableState()
    val net by netState()
    val favStopsOrNull by c.favorites.stops.collectAsStateWithLifecycle(null)
    val journeysOrNull by c.favorites.journeys.collectAsStateWithLifecycle(null)
    val loaded = favStopsOrNull != null && journeysOrNull != null
    val favStops = favStopsOrNull.orEmpty()
    val journeys = journeysOrNull.orEmpty()
    val ready = st as? TimetableState.Ready

    val ap = settings.appearance
    Column(Modifier.fillMaxSize()) {
    AppTopBar("BKK Menetrend", large = true) {
        IconButton(onClick = { nav.to(Dest.SEARCH) }) { Icon(Icons.Filled.Search, "Keresés: megálló vagy járat", tint = MaterialTheme.colorScheme.primary) }
        IconButton(onClick = { nav.to(Dest.SETTINGS) }) { Icon(Icons.Filled.Settings, "Beállítások", tint = MaterialTheme.colorScheme.primary) }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        if (ap.shows(HomeBlock.STATUS)) item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                StatusPill(
                    online = net.online,
                    dataText = ready?.statusText() ?: "Menetrend betöltése…",
                    warn = ready?.needsWarning() == true,
                    onClick = { nav.to(Dest.OFFLINE) },
                )
            }
        }
        item {
            // Fő belépési pont: iOS-szerű keresőmező, egy kézzel is jól elérhető.
            IosSearchField("", {}, "Hová utazol?", Modifier.padding(horizontal = 16.dp, vertical = 10.dp), onClick = {
                planner.setPlace(PlaceField.TO, null); nav.to(Dest.PLANNER); nav.to(Dest.place(PlaceField.TO))
            })
        }
        if (ap.shows(HomeBlock.QUICK)) item {
            // Nagy betűméretnél a csempék helyett lista: így nem törnek szét a szavak.
            if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f) {
                hu.bkkmenetrend.ui.components.GroupedCard {
                    hu.bkkmenetrend.ui.components.GroupedRow("Útvonaltervezés", icon = Icons.Filled.Directions, iconTint = MaterialTheme.colorScheme.primary, onClick = { nav.to(Dest.PLANNER) })
                    hu.bkkmenetrend.ui.components.Hairline(62.dp)
                    hu.bkkmenetrend.ui.components.GroupedRow("Közeli megállók", icon = Icons.Filled.NearMe, iconTint = Color(0xFF34C759), onClick = { nav.to(Dest.NEARBY) })
                    hu.bkkmenetrend.ui.components.Hairline(62.dp)
                    hu.bkkmenetrend.ui.components.GroupedRow("Kedvencek", icon = Icons.Filled.Star, iconTint = Color(0xFFFF9500), onClick = { nav.tab(Dest.FAVORITES) })
                }
            } else Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction(Icons.Filled.Directions, "Útvonal-\ntervezés", MaterialTheme.colorScheme.primary, Modifier.weight(1f)) { nav.to(Dest.PLANNER) }
                QuickAction(Icons.Filled.NearMe, "Közeli\nmegállók", Color(0xFF34C759), Modifier.weight(1f)) { nav.to(Dest.NEARBY) }
                QuickAction(Icons.Filled.Star, "Kedvencek", Color(0xFFFF9500), Modifier.weight(1f)) { nav.tab(Dest.FAVORITES) }
            }
        }
        ready?.warningText()?.let { w ->
            item { InfoBanner(w, BannerKind.WARNING, Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp), "Frissítés") { nav.to(Dest.OFFLINE) } }
        }
        if (!net.online) item {
            InfoBanner("Offline mód: a menetrend, a megállók, a tervezés és a kedvencek működnek. Élő járműadatok és forgalmi hírek internettel érhetők el.",
                BannerKind.OFFLINE, Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp))
        }
        val shownJourneys = if (ap.shows(HomeBlock.JOURNEYS)) journeys.filter { it.favorite || it.useCount >= 2 }.take(5) else emptyList()
        if (shownJourneys.isNotEmpty()) {
            item { SectionHeader("Gyakori és kedvenc útvonalak") }
            items(shownJourneys, key = { "j" + it.id }) { j -> JourneyShortcut(j) { planner.prefill(j.fromPlace(), j.toPlace()); planner.plan(); nav.to(Dest.PLANNER) } }
        }
        if (ready != null) {
            val groups = if (ap.shows(HomeBlock.STOPS)) favStops.mapNotNull { ready.index.resolve(it) } else emptyList()
            if (groups.isNotEmpty()) {
                item { SectionHeader("Kedvenc megállók", action = { TextButton(onClick = { nav.tab(Dest.FAVORITES) }) { Text("Összes") } }) }
                items(groups.take(4), key = { "s" + it.key }) { g -> FavoriteStopCard(nav, ready, g) }
            } else if (loaded && shownJourneys.isEmpty() && ap.shows(HomeBlock.STOPS)) {
                item {
                    InfoBanner("Tipp: a megállók és vonalak oldalán a ☆ gombbal adhatsz hozzá kedvenceket — itt jelennek meg a következő indulásokkal.",
                        BannerKind.INFO, Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp))
                }
            }
        }
        if (ap.shows(HomeBlock.OFFLINE)) item {
            ListCard(onClick = { nav.to(Dest.OFFLINE) }, Modifier.padding(top = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Outlined.CloudDownload, Color(0xFF5AC8FA), 34.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Offline csomag", style = MaterialTheme.typography.titleSmall)
                        Text(ready?.let { "Érvényes: ${hu.bkkmenetrend.util.Fmt.date(it.meta.endDay)}-ig" } ?: "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = MaterialTheme.colorScheme.outline)
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.heightIn(min = 100.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            IconTile(icon, tint, 36.dp)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun JourneyShortcut(j: SavedJourney, onClick: () -> Unit) {
    ListCard(onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(if (j.favorite) Icons.Filled.Star else Icons.Filled.Directions, if (j.favorite) Color(0xFFFF9500) else MaterialTheme.colorScheme.primary, 34.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(j.fromName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("→ ${j.toName}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun FavoriteStopCard(nav: Nav, tt: TimetableState.Ready, g: StopGroup) {
    val board = rememberDepartureBoard(tt, g, windowMin = 60, limit = 12)
    val now = nowTicker(15_000)
    val deps = board.departures.filter { board.effectiveTime(it) >= now - 30 }.sortedBy { board.effectiveTime(it) }.take(3)
    Surface(
        shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Column {
            Row(Modifier.fillMaxWidth().clickableItem { nav.to(Dest.stop(g.key)) }.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(g.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, "Megálló megnyitása", tint = MaterialTheme.colorScheme.outline)
            }
            if (deps.isEmpty()) Text("Nincs indulás a következő órában", Modifier.padding(16.dp, 4.dp, 16.dp, 12.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            deps.forEachIndexed { i, d ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 80.dp), color = MaterialTheme.colorScheme.outlineVariant)
                DepartureRow(tt.index.tt, d, board, now) { nav.to(Dest.trip(d.tripId, d.pos, d.serviceDay)) }
            }
        }
    }
}

