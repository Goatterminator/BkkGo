package hu.bkkmenetrend.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.data.realtime.Live
import hu.bkkmenetrend.data.realtime.ServiceAlert
import hu.bkkmenetrend.ui.components.EmptyState
import hu.bkkmenetrend.ui.components.ListCard
import hu.bkkmenetrend.ui.components.LiveBadge
import hu.bkkmenetrend.ui.components.RouteBadges
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.util.Fmt
import hu.bkkmenetrend.util.capitalizeFirst
import hu.bkkmenetrend.util.htmlToAnnotated
import hu.bkkmenetrend.util.htmlToPlain
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch

/** Forgalmi hírek és szolgáltatási változások (GTFS-Realtime Alerts). Csak online jelennek meg. */
@Composable
fun NewsScreen(nav: Nav, settings: Settings) {
    val c = appContainer()
    val net by netState()
    val context = LocalContext.current
    var result by remember { mutableStateOf<Live<List<ServiceAlert>>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var onlyFav by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val favRoutes by c.favorites.routes.collectAsStateWithLifecycle(emptyList())

    produceTicking(listOf(net.online, settings.apiKey, refresh), 120_000) {
        loading = true
        result = c.realtime.alerts(force = refresh > 0)
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Forgalmi hírek", large = true, subtitle = (result as? Live.Ok)?.let { "Frissítve: ${Fmt.ago(it.fetchedAt)}" }) {
            IconButton(onClick = { refresh++ }, enabled = net.online) { Icon(Icons.Filled.Refresh, "Frissítés") }
        }
        if (loading) LinearProgressIndicator(Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        when (val r = result) {
            null -> {}
            Live.Offline -> EmptyState(Icons.Filled.CloudOff, "Nincs internetkapcsolat",
                "A forgalmi változások csak online jelennek meg, hogy ne láss elavult információt. A menetrend és a tervezés offline is működik.")
            Live.NoKey -> EmptyState(Icons.Filled.Key, "BKK API-kulcs szükséges",
                "A forgalmi hírek a BKK nyílt adatforrásából érkeznek, amihez ingyenes kulcs kell (opendata.bkk.hu).") {
                Button(onClick = { nav.to(Dest.SETTINGS) }) { Text("Kulcs megadása") }
            }
            is Live.Error -> EmptyState(Icons.Filled.Newspaper, "A hírek nem tölthetők be", r.message) {
                TextButton(onClick = { refresh++ }) { Text("Újra") }
            }
            is Live.Ok -> WithTimetable { tt ->
                val favIds = favRoutes.map { it.routeId }.toSet()
                val now = System.currentTimeMillis() / 1000
                val list = r.data.filter { !onlyFav || it.routeIds.any { id -> id in favIds } }
                    .sortedWith(compareBy<ServiceAlert> { !it.activeAt(now) }.thenByDescending { it.start })
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !onlyFav, onClick = { onlyFav = false }, label = { Text("Összes (${r.data.size})") })
                            FilterChip(selected = onlyFav, onClick = { onlyFav = true }, label = { Text("Kedvenc vonalaim") })
                        }
                    }
                    if (list.isEmpty()) item { EmptyState(Icons.Filled.Newspaper, "Nincs aktuális változás", "Jelenleg nincs a szűrésnek megfelelő forgalmi hír.") }
                    items(list, key = { it.id }) { a -> AlertCard(a, now, tt.index.tt) { u -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } }
                    item {
                        Text("Forrás: BKK FUTÁR / GTFS-Realtime szolgáltatási értesítések.", Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertCard(a: ServiceAlert, now: Long, t: hu.bkkmenetrend.core.Timetable, open: (String) -> Unit) {
    var expanded by remember(a.id) { mutableStateOf(false) }
    val desc = remember(a.description) { a.description.htmlToAnnotated() }
    val title = remember(a.header) { a.header.htmlToPlain().capitalizeFirst() }
    ListCard(onClick = { expanded = !expanded }) {
        Column(Modifier.animateContentSize()) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                if (a.activeAt(now)) LiveBadge(text = "érvényben") else
                    Text("Tervezett", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text("  ·  ${a.effectLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            Text(title.ifBlank { a.effectLabel }, style = MaterialTheme.typography.titleMedium)
            val routes = a.routeIds.mapNotNull { t.routeIndexById[it] }.map { t.routes[it] }
            if (routes.isNotEmpty()) { Spacer(Modifier.height(8.dp)); RouteBadges(routes, max = 12) }
            if (desc.isNotEmpty() && desc.text != title) {
                Spacer(Modifier.height(8.dp))
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis)
                if (!expanded && desc.text.length > 160) Text("Tovább olvasom", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
            }
            val period = listOfNotNull(a.start.takeIf { it > 0 }?.let { Fmt.dateTime(it * 1000) }, a.end.takeIf { it > 0 }?.let { Fmt.dateTime(it * 1000) })
            if (period.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(period.joinToString(" – "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            if (expanded && a.url.startsWith("http")) TextButton(onClick = { open(a.url) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text("Részletek a bkk.hu-n")
            }
        }
    }
}
