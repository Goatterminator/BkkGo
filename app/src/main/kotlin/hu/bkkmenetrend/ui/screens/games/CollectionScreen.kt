package hu.bkkmenetrend.ui.screens.games

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.bkkmenetrend.data.CollectResult
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.ui.components.BannerKind
import hu.bkkmenetrend.ui.components.EmptyState
import hu.bkkmenetrend.ui.components.GroupedCard
import hu.bkkmenetrend.ui.components.Hairline
import hu.bkkmenetrend.ui.components.InfoBanner
import hu.bkkmenetrend.ui.components.LineBadge
import hu.bkkmenetrend.ui.components.PrimaryButton
import hu.bkkmenetrend.ui.components.SectionHeader
import hu.bkkmenetrend.ui.map.CameraRequest
import hu.bkkmenetrend.ui.map.MapStop
import hu.bkkmenetrend.ui.map.TransitMap
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.ui.screens.AppTopBar
import hu.bkkmenetrend.ui.screens.WithTimetable
import hu.bkkmenetrend.ui.screens.appContainer
import hu.bkkmenetrend.ui.screens.clickableItem
import hu.bkkmenetrend.util.Fmt
import hu.bkkmenetrend.util.LocationHelper
import kotlinx.coroutines.launch

/** Megállógyűjtő: pecsét a közeli megállóra (GPS, offline is), térkép és vonalankénti haladás. */
@Composable
fun CollectionScreen(nav: Nav, settings: Settings) {
    val c = appContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val collected by c.games.collected.collectAsStateWithLifecycle(emptyList())
    var msg by remember { mutableStateOf<Pair<String, BannerKind>?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Megállógyűjtő", onBack = nav::back)
        WithTimetable { tt ->
            fun stamp() = scope.launch {
                busy = true
                val loc = LocationHelper.current(context)
                busy = false
                msg = if (loc == null) "Nem sikerült meghatározni a helyzetedet. Kapcsold be a helymeghatározást." to BannerKind.WARNING
                else when (val r = c.games.tryCollect(tt.index, loc.latitude, loc.longitude)) {
                    is CollectResult.New -> "🎉 Új pecsét: ${r.name}!" to BannerKind.INFO
                    is CollectResult.Again -> "${r.name} már megvan (${r.visits}. látogatás)." to BannerKind.INFO
                    is CollectResult.TooFar -> (if (r.nearestName != null) "Túl messze vagy: a legközelebbi megálló (${r.nearestName}) ${r.meters} m-re van. 80 m-en belül kell lenned."
                        else "Nincs BKK megálló a közelben.") to BannerKind.WARNING
                }
            }
            val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
                if (r.values.any { it }) stamp() else msg = "A pecsételéshez helymeghatározási engedély kell." to BannerKind.WARNING
            }
            val keys = remember(collected) { collected.map { it.key }.toSet() }
            val progress = remember(keys, tt) { c.games.lineProgress(tt.index, keys).take(8) }
            val total = tt.index.groups.count { it.routes.isNotEmpty() }

            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    TransitMap(
                        Modifier.fillMaxWidth().height(220.dp),
                        camera = collected.firstOrNull()?.let { CameraRequest(it.lat, it.lon, 13.0, token = 1,
                            bounds = collected.take(200).map { s -> s.lat to s.lon }.takeIf { b -> b.size >= 2 }) }
                            ?: CameraRequest(47.4979, 19.0402, 11.5, token = 0),
                        stops = collected.map { MapStop(it.key, it.name, it.lat, it.lon, 0xFFFFB300.toInt(), selected = true) },
                        enable3d = false, offlineMapPath = settings.offlineMapPath,
                        onStopClick = { key -> nav.to(Dest.stop(key)) },
                    )
                }
                item {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("${collected.size}", style = MaterialTheme.typography.headlineLarge, color = Color(0xFFFF9500))
                            Text(" / $total megálló", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { collected.size / total.toFloat() }, Modifier.fillMaxWidth(), color = Color(0xFFFF9500))
                        Spacer(Modifier.height(14.dp))
                        PrimaryButton(if (busy) "Helyzet keresése…" else "Pecsételés itt", {
                            if (LocationHelper.hasPermission(context)) stamp()
                            else perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }, enabled = !busy, icon = Icons.Filled.Verified)
                        msg?.let { (t, k) -> Spacer(Modifier.height(10.dp)); InfoBanner(t, k) }
                        Spacer(Modifier.height(6.dp))
                        Text("Akkor kapsz pecsétet, ha 80 méteren belül vagy egy megállótól. A Térkép és a Közeli megállók megnyitásakor automatikusan is gyűjtünk.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (progress.isNotEmpty()) {
                    item { SectionHeader("Vonalak haladása") }
                    item {
                        GroupedCard {
                            progress.forEachIndexed { i, (r, got, all) ->
                                if (i > 0) Hairline()
                                Row(Modifier.fillMaxWidth().clickableItem { nav.to(Dest.route(tt.index.tt.routes[r].id)) }.padding(16.dp, 10.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    LineBadge(tt.index.tt.routes[r])
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        LinearProgressIndicator(progress = { got / all.toFloat() }, Modifier.fillMaxWidth())
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text("$got/$all", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                if (collected.isEmpty()) item {
                    EmptyState(Icons.Filled.Verified, "Még nincs pecséted", "Menj el egy megállóhoz, és nyomd meg a „Pecsételés itt” gombot.")
                } else {
                    item { SectionHeader("Begyűjtött megállók") }
                    items(collected, key = { it.key }) { s ->
                        Row(Modifier.fillMaxWidth().clickableItem { nav.to(Dest.stop(s.key)) }.padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("🏅")
                            Column(Modifier.weight(1f)) {
                                Text(s.name, style = MaterialTheme.typography.bodyLarge)
                                Text("Első: ${Fmt.dateTime(s.firstAt)}" + if (s.visits > 1) " · ${s.visits} látogatás" else "",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}
