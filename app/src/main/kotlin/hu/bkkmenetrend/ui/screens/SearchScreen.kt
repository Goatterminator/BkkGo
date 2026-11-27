package hu.bkkmenetrend.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.ui.components.EmptyState
import hu.bkkmenetrend.ui.components.LineBadge
import hu.bkkmenetrend.ui.components.SectionHeader
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav

/** Megálló- és járatkereső (offline). */
@Composable
fun SearchScreen(nav: Nav) {
    var q by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Keresés", onBack = nav::back)
        OutlinedTextField(
            q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
            placeholder = { Text("Megálló neve vagy járatszám (pl. 4-6, M3, 7E)") }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) }, shape = MaterialTheme.shapes.medium,
            trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Filled.Close, "Törlés") } },
        )
        WithTimetable { tt ->
            val t = tt.index.tt
            val routes = remember(q, tt) { tt.index.searchRoutes(q) }
            val stops = remember(q, tt) { tt.index.searchStops(q) }
            LazyColumn(Modifier.fillMaxSize()) {
                if (q.isBlank()) item {
                    EmptyState(Icons.Filled.Search, "Keress megállót vagy járatot", "A keresés internet nélkül is működik.")
                }
                if (routes.isNotEmpty()) {
                    item { SectionHeader("Járatok") }
                    items(routes, key = { "r$it" }) { ri ->
                        val r = t.routes[ri]
                        ListItem(
                            headlineContent = { Text(r.longName, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(r.mode.labelHu) },
                            leadingContent = { LineBadge(r, Modifier.width(56.dp)) },
                            modifier = Modifier.clickableItem { nav.to(Dest.route(r.id)) },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                        )
                    }
                }
                if (stops.isNotEmpty()) {
                    item { SectionHeader("Megállók") }
                    items(stops, key = { "s" + it.key }) { g -> StopItem(t, g, null) { nav.to(Dest.stop(g.key)) } }
                }
                if (q.isNotBlank() && routes.isEmpty() && stops.isEmpty()) item {
                    EmptyState(Icons.Filled.Search, "Nincs találat", "Próbáld rövidebb vagy ékezet nélküli kifejezéssel.")
                }
                item { Spacer(Modifier.padding(12.dp)) }
            }
        }
    }
}
