package hu.bkkmenetrend.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Accessible
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.core.Journey
import hu.bkkmenetrend.core.TransitLeg
import hu.bkkmenetrend.core.WalkLeg
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.data.TimetableState
import hu.bkkmenetrend.data.realtime.Live
import hu.bkkmenetrend.data.realtime.RealtimeRepository
import hu.bkkmenetrend.data.realtime.RtStopTime
import hu.bkkmenetrend.data.realtime.ServiceAlert
import hu.bkkmenetrend.ui.components.BannerKind
import hu.bkkmenetrend.ui.components.InfoBanner
import hu.bkkmenetrend.ui.components.LineBadge
import hu.bkkmenetrend.ui.components.LiveBadge
import hu.bkkmenetrend.ui.components.ScheduledBadge
import hu.bkkmenetrend.ui.components.WalkIcon
import hu.bkkmenetrend.ui.map.CameraRequest
import hu.bkkmenetrend.ui.map.MapLine
import hu.bkkmenetrend.ui.map.MapStop
import hu.bkkmenetrend.ui.map.TransitMap
import hu.bkkmenetrend.ui.map.patternPath
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.util.Fmt
import hu.bkkmenetrend.util.capitalizeFirst
import hu.bkkmenetrend.util.htmlToPlain
import kotlinx.coroutines.launch

@Composable
fun JourneyDetailScreen(nav: Nav, vm: PlannerViewModel, settings: Settings, index: Int) {
    val j = vm.journey(index)
    Column(Modifier.fillMaxSize()) {
        AppTopBar(
            "Útvonal részletei", onBack = nav::back,
            subtitle = j?.let { "${Fmt.clock(it.day, it.depSec)} – ${Fmt.clock(it.day, it.arrSec)} · ${Fmt.duration(it.durationSec)}" },
        )
        if (j == null) {
            Text("Az útvonalterv már nem elérhető. Tervezz újra.", Modifier.padding(20.dp)); return
        }
        WithTimetable { tt -> JourneyBody(nav, vm, settings, tt, j) }
    }
}

@Composable
private fun JourneyBody(nav: Nav, vm: PlannerViewModel, settings: Settings, tt: TimetableState.Ready, j: Journey) {
    val c = appContainer()
    val net by netState()
    val scope = rememberCoroutineScope()
    val t = tt.index.tt
    var alerts by remember { mutableStateOf<List<ServiceAlert>>(emptyList()) }
    var firstLive by remember { mutableStateOf<RtStopTime?>(null) }
    var liveFetchedAt by remember { mutableStateOf(0L) }
    var reminderMsg by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }

    // Útvonalváltozás-jelzés: a tervben szereplő vonalakat érintő forgalmi hírek (csak online).
    LaunchedEffect(net.online) {
        if (!net.online) { alerts = emptyList(); firstLive = null; return@LaunchedEffect }
        val routeIds = j.transitLegs.map { t.routes[it.routeIndex].id }.toSet()
        val stopIds = j.transitLegs.flatMap { listOf(t.stops.ids[it.boardStop], t.stops.ids[it.alightStop]) }.toSet()
        (c.realtime.alerts() as? Live.Ok)?.let { ok ->
            alerts = ok.data.filter { a -> a.routeIds.any { it in routeIds } || a.stopIds.any { it in stopIds } }
        }
        j.transitLegs.firstOrNull()?.let { leg ->
            val r = c.realtime.arrivals(listOf(t.stops.ids[leg.boardStop]), 120)
            if (r is Live.Ok) { firstLive = r.data[leg.tripId]; liveFetchedAt = r.fetchedAt }
        }
    }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val lines = remember(j) {
        j.legs.map { l ->
            when (l) {
                is TransitLeg -> patternPath(t, l.pattern, l.boardPos, l.alightPos)
                is WalkLeg -> MapLine(0xFF8A909B.toInt(), doubleArrayOf(l.fromLat, l.toLat), doubleArrayOf(l.fromLon, l.toLon), dashed = true)
            }
        }
    }
    val stops = remember(j) {
        j.transitLegs.flatMap { l ->
            val color = t.routes[l.routeIndex].color
            listOf(l.boardStop, l.alightStop).map { s -> MapStop(t.stops.ids[s], t.stops.names[s], t.stops.lat[s], t.stops.lon[s], color, selected = true) }
        }
    }
    val bounds = remember(j) { lines.flatMap { l -> l.lats.indices.map { l.lats[it] to l.lons[it] } } }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            TransitMap(
                Modifier.fillMaxWidth().height(230.dp),
                camera = CameraRequest(bounds.first().first, bounds.first().second, 13.0, token = j.hashCode(), bounds = bounds),
                stops = stops, lines = lines, enable3d = false, offlineMapPath = settings.offlineMapPath,
                onStopClick = { id -> tt.index.stopIndexOrNullSafe(id)?.let { nav.to(Dest.stop(tt.index.groupOf(it).key)) } },
            )
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                alerts.take(3).forEach { a ->
                    InfoBanner("Forgalmi változás: ${a.header.htmlToPlain().capitalizeFirst().ifBlank { a.effectLabel }}", BannerKind.WARNING,
                        actionLabel = "Részletek", onAction = { nav.tab(Dest.NEWS) })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box {
                        FilledTonalButton(onClick = { menu = true }) {
                            Icon(Icons.Filled.NotificationsActive, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Emlékeztető")
                        }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                            listOf(2, 5, 10, 15).forEach { m ->
                                DropdownMenuItem(text = { Text("$m perccel indulás előtt") }, onClick = {
                                    menu = false
                                    if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    scope.launch {
                                        val at = vm.remind(j, m)
                                        reminderMsg = if (at != null) "Értesítünk ${Fmt.clock(at / 1000)}-kor." else "Ehhez már túl késő."
                                    }
                                })
                            }
                        }
                    }
                    j.transitLegs.firstOrNull()?.let { leg ->
                        FilledTonalButton(onClick = {
                            c.games.waiting.value = hu.bkkmenetrend.data.WaitTarget(
                                "${t.routes[leg.routeIndex].shortName} → ${leg.headsign} · ${t.stops.names[leg.boardStop]}",
                                Fmt.epoch(j.day, leg.depSec))
                            nav.tab(Dest.GAMES)
                        }) { Icon(Icons.Filled.SportsEsports, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Játék") }
                    }
                }
                Row {
                    reminderMsg?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        itemsIndexed(j.legs) { i, leg ->
            if (i > 0) {
                val wait = leg.depSec - j.legs[i - 1].arrSec
                if (wait >= 60) WaitRow(wait)
            }
            when (leg) {
                is WalkLeg -> WalkRow(j, leg)
                is TransitLeg -> TransitRow(nav, tt, j, leg, if (leg === j.transitLegs.firstOrNull()) firstLive?.takeIf {
                    System.currentTimeMillis() - liveFetchedAt < RealtimeRepository.PREDICTION_MAX_AGE_MS
                } else null)
            }
        }
        item {
            Text(
                "Menetrend szerinti időpontok (BKK GTFS ${tt.meta.feedVersion}). " +
                    if (net.online) "Valós idejű előrejelzés csak az első járatnál, ha elérhető." else "Offline módban valós idejű adat nem érhető el.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
            )
        }
    }
}

private fun hu.bkkmenetrend.core.TransitIndex.stopIndexOrNullSafe(id: String): Int? = tt.stopIndexById[id]

@Composable
private fun TimeCol(text: String, bold: Boolean = true) {
    Text(text, Modifier.width(56.dp), style = MaterialTheme.typography.titleSmall,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
}

@Composable
private fun Rail(color: Color, dashed: Boolean = false) {
    Box(Modifier.width(24.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.width(if (dashed) 3.dp else 5.dp).fillMaxHeight().clip(CircleShape).background(if (dashed) color.copy(alpha = 0.5f) else color))
    }
}

@Composable
private fun WalkRow(j: Journey, l: WalkLeg) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp, vertical = 2.dp)) {
        TimeCol(Fmt.clock(j.day, l.depSec), bold = false)
        Rail(MaterialTheme.colorScheme.outline, dashed = true)
        Row(Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            WalkIcon()
            Spacer(Modifier.width(8.dp))
            Column {
                Text("Gyaloglás ${Fmt.duration(l.durationSec)} · ${Fmt.meters(l.meters)}", style = MaterialTheme.typography.bodyMedium)
                Text("→ ${l.toName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun WaitRow(sec: Int) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp + 56.dp + 24.dp + 10.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.HourglassEmpty, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(6.dp))
        Text("Várakozás ${Fmt.duration(sec)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TransitRow(nav: Nav, tt: TimetableState.Ready, j: Journey, l: TransitLeg, live: RtStopTime?) {
    val t = tt.index.tt
    val route = t.routes[l.routeIndex]
    val p = t.patterns[l.pattern]
    var expanded by remember { mutableStateOf(false) }
    val color = Color(route.color)
    Column(Modifier.animateContentSize()) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp)) {
            Column(Modifier.width(56.dp)) {
                TimeCol(Fmt.clock(j.day, l.depSec))
                live?.predictedDeparture?.let { pd ->
                    val sched = Fmt.epoch(j.day, l.depSec)
                    val delay = ((pd - sched) / 60).toInt()
                    Text(Fmt.clock(pd), style = MaterialTheme.typography.labelMedium,
                        color = if (delay > 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary)
                }
            }
            Rail(color)
            Column(Modifier.padding(start = 10.dp, top = 2.dp, bottom = 6.dp).weight(1f)) {
                Text(t.stops.names[l.boardStop], style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineBadge(route)
                    Spacer(Modifier.width(8.dp))
                    Text("→ ${l.headsign}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (t.patterns[l.pattern].tripWheelchair[l.trip].toInt() == 1)
                        Icon(Icons.AutoMirrored.Filled.Accessible, "Akadálymentes jármű", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    if (live?.predictedDeparture != null) {
                        val delay = ((live.predictedDeparture - Fmt.epoch(j.day, l.depSec)) / 60).toInt()
                        LiveBadge(text = when { delay > 1 -> "élő · +$delay perc"; delay < -1 -> "élő · ${-delay} perccel korábban"; else -> "élő · pontos" })
                    } else ScheduledBadge()
                }
                TextButton(onClick = { expanded = !expanded }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("${l.stopCount} megálló · ${Fmt.duration(l.durationSec)}")
                    Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (expanded) "Megállók elrejtése" else "Megállók mutatása")
                }
                if (expanded) {
                    for (pos in l.boardPos + 1 until l.alightPos) {
                        val s = p.stops[pos]
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text(Fmt.clock(l.serviceDay, t.tripDep(p, l.trip, pos)), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(48.dp))
                            Text(t.stops.names[s], style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    TextButton(onClick = { nav.to(Dest.trip(l.tripId, l.boardPos, l.serviceDay)) }) { Text("Teljes járat megnyitása") }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            TimeCol(Fmt.clock(j.day, l.arrSec))
            Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(color))
            }
            Text(t.stops.names[l.alightStop], style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 10.dp, bottom = 8.dp))
        }
    }
}
