package hu.bkkmenetrend.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.bkkmenetrend.core.Mode
import hu.bkkmenetrend.data.fromPlace
import hu.bkkmenetrend.data.resolve
import hu.bkkmenetrend.data.toPlace
import hu.bkkmenetrend.ui.components.EmptyState
import hu.bkkmenetrend.ui.components.LineBadge
import hu.bkkmenetrend.ui.components.ListCard
import hu.bkkmenetrend.ui.components.SectionHeader
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.util.Fmt
import hu.bkkmenetrend.work.ReminderWorker
import kotlinx.coroutines.launch

@Composable
fun FavoritesScreen(nav: Nav, planner: PlannerViewModel) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val stops by c.favorites.stops.collectAsStateWithLifecycle(emptyList())
    val routes by c.favorites.routes.collectAsStateWithLifecycle(emptyList())
    val journeys by c.favorites.journeys.collectAsStateWithLifecycle(emptyList())
    val reminders by c.favorites.reminders.collectAsStateWithLifecycle(emptyList())
    val now = nowTicker()

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        AppTopBar("Kedvencek", subtitle = "Offline is elérhetők")
        WithTimetable { tt ->
            val favJourneys = journeys.filter { it.favorite }
            val activeReminders = reminders.filter { it.fireAt > now * 1000 }
            if (stops.isEmpty() && routes.isEmpty() && favJourneys.isEmpty() && activeReminders.isEmpty()) {
                EmptyState(Icons.Filled.StarOutline, "Még nincsenek kedvenceid",
                    "Megállót és vonalat a ☆ gombbal, útvonalat a tervező tetején menthetsz el.")
                return@WithTimetable
            }
            LazyColumn(Modifier.fillMaxSize()) {
                if (activeReminders.isNotEmpty()) {
                    item { SectionHeader("Emlékeztetők") }
                    items(activeReminders, key = { "rem" + it.id }) { r ->
                        ListCard(null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(r.title, style = MaterialTheme.typography.titleSmall)
                                    Text("Értesítés: ${Fmt.clock(r.fireAt / 1000)}", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { scope.launch { c.db.favorites().removeReminder(r.id); ReminderWorker.cancel(c.context, r.id) } }) {
                                    Icon(Icons.Filled.Delete, "Emlékeztető törlése")
                                }
                            }
                        }
                    }
                }
                if (favJourneys.isNotEmpty()) {
                    item { SectionHeader("Útvonalak") }
                    items(favJourneys, key = { "j" + it.id }) { j ->
                        ListCard({ planner.prefill(j.fromPlace(), j.toPlace()); planner.plan(); nav.to(Dest.PLANNER) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Directions, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(j.fromName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("→ ${j.toName}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { scope.launch { c.favorites.removeJourney(j.id) } }) { Icon(Icons.Filled.Delete, "Útvonal törlése") }
                            }
                        }
                    }
                }
                val groups = stops.mapNotNull { tt.index.resolve(it) }
                if (groups.isNotEmpty()) {
                    item { SectionHeader("Megállók") }
                    items(groups, key = { "s" + it.key }) { g -> FavoriteStopCard(nav, tt, g) }
                }
                if (routes.isNotEmpty()) {
                    item { SectionHeader("Vonalak") }
                    items(routes, key = { "r" + it.routeId }) { r ->
                        ListCard({ nav.to(Dest.route(r.routeId)) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LineBadge(r.shortName, r.color, r.textColor, runCatching { Mode.valueOf(r.mode) }.getOrDefault(Mode.BUS))
                                Spacer(Modifier.width(12.dp))
                                Text(r.description, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis)
                                if (tt.index.tt.routeIndexById[r.routeId] == null)
                                    Text("nem található", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.padding(12.dp)) }
            }
        }
    }
}
