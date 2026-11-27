package hu.bkkmenetrend.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Accessible
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.bkkmenetrend.core.Journey
import hu.bkkmenetrend.core.Place
import hu.bkkmenetrend.core.TransitLeg
import hu.bkkmenetrend.core.WalkLeg
import hu.bkkmenetrend.core.nowServiceTime
import hu.bkkmenetrend.core.Timetable
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.ui.components.BannerKind
import hu.bkkmenetrend.ui.components.EmptyState
import hu.bkkmenetrend.ui.components.InfoBanner
import hu.bkkmenetrend.ui.components.LineBadge
import hu.bkkmenetrend.ui.components.ListCard
import hu.bkkmenetrend.ui.components.ScheduledBadge
import hu.bkkmenetrend.ui.components.WalkIcon
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.util.Fmt
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun PlannerScreen(nav: Nav, vm: PlannerViewModel, settings: Settings) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val net by netState()
    val scope = rememberCoroutineScope()
    var fav by remember(ui.from, ui.to) { mutableStateOf(false) }
    LaunchedEffect(ui.from, ui.to) { fav = vm.isFavorite() }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Útvonaltervezés", onBack = nav::back) {
            if (ui.from != null && ui.to != null) IconButton(onClick = {
                scope.launch { vm.saveFavorite(!fav); fav = !fav }
            }) {
                Icon(if (fav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    if (fav) "Eltávolítás a kedvenc útvonalak közül" else "Mentés kedvenc útvonalként")
            }
        }
        WithTimetable { tt ->
            LazyColumn(Modifier.fillMaxSize()) {
                item { PlannerForm(nav, vm, ui) }
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        tt.warningText()?.let {
                            Spacer(Modifier.height(8.dp))
                            InfoBanner(it, BannerKind.WARNING, actionLabel = "Frissítés", onAction = { nav.to(Dest.OFFLINE) })
                        }
                        if (!net.online) {
                            Spacer(Modifier.height(8.dp))
                            InfoBanner(
                                "Offline tervezés a letöltött menetrend alapján (${Fmt.date(tt.meta.startDay)} – ${Fmt.date(tt.meta.endDay)}). Valós idejű késések nem láthatók.",
                                BannerKind.OFFLINE,
                            )
                        }
                    }
                }
                when (val s = ui.state) {
                    PlanState.Idle -> {}
                    PlanState.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
                    is PlanState.Error -> item { InfoBanner(s.message, BannerKind.WARNING, Modifier.padding(16.dp)) }
                    is PlanState.Done -> {
                        if (s.journeys.isEmpty()) item {
                            EmptyState(Icons.Filled.Search, "Nincs találat",
                                "Ebben az időpontban nem találtunk útvonalat. Próbálj másik időpontot" +
                                    if (s.request.wheelchair) ", vagy kapcsold ki a lépcsőmentes szűrőt." else ".")
                        } else {
                            item {
                                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text("${s.journeys.size} javaslat", style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f))
                                    ScheduledBadge()
                                }
                            }
                            itemsIndexed(s.journeys) { i, j ->
                                JourneyCard(tt.index.tt, j) { nav.to(Dest.journey(i)) }
                            }
                            item {
                                Text(
                                    "A tervek a BKK menetrendi adatain alapulnak (${tt.meta.feedVersion}). " +
                                        if (s.request.wheelchair) "Lépcsőmentes szűrő: csak akadálymentesnek jelölt megállók és járművek." else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PlannerForm(nav: Nav, vm: PlannerViewModel, ui: PlannerUi) {
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    PlaceRow(Icons.Filled.TripOrigin, "Honnan", ui.from) { nav.to(Dest.place(PlaceField.FROM)) }
                    HorizontalDivider(Modifier.padding(start = 44.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    PlaceRow(Icons.Filled.Place, "Hová", ui.to) { nav.to(Dest.place(PlaceField.TO)) }
                }
                IconButton(onClick = vm::swap) { Icon(Icons.Filled.SwapVert, "Indulási és érkezési hely felcserélése") }
            }
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                TimeMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = ui.mode == m, onClick = { vm.setMode(m) },
                        shape = SegmentedButtonDefaults.itemShape(i, TimeMode.entries.size),
                    ) { Text(m.label) }
                }
            }
            AnimatedVisibility(ui.mode != TimeMode.NOW) {
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = true, onClick = { showDate = true }, label = { Text(Fmt.dayName(ui.day)) },
                        leadingIcon = { Icon(Icons.Filled.CalendarMonth, null, Modifier.size(18.dp)) })
                    FilterChip(selected = true, onClick = { showTime = true }, label = { Text(Fmt.clock(ui.day, ui.sec)) },
                        leadingIcon = { Icon(Icons.Filled.Schedule, null, Modifier.size(18.dp)) })
                }
            }
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = ui.wheelchair, onClick = { vm.setWheelchair(!ui.wheelchair) },
                    label = { Text("Lépcsőmentes") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Accessible, null, Modifier.size(18.dp)) },
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = vm::plan, modifier = Modifier.fillMaxWidth().height(52.dp), enabled = ui.state != PlanState.Loading) {
                Icon(Icons.Filled.Search, null); Spacer(Modifier.width(8.dp)); Text("Útvonal keresése")
            }
        }
    }

    if (showDate) {
        val st = rememberDatePickerState(initialSelectedDateMillis = LocalDate.ofEpochDay(ui.day.toLong()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { ms ->
                        vm.setDateTime(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay().toInt(), ui.sec)
                    }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Mégse") } },
        ) { DatePicker(st) }
    }
    if (showTime) {
        val st = rememberTimePickerState(ui.sec / 3600 % 24, ui.sec / 60 % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = { TextButton(onClick = { vm.setDateTime(ui.day, st.hour * 3600 + st.minute * 60); showTime = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("Mégse") } },
            text = { TimePicker(st) },
        )
    }
}

@Composable
private fun PlaceRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, place: Place?, onClick: () -> Unit) {
    Surface(onClick = onClick, color = androidx.compose.ui.graphics.Color.Transparent, shape = MaterialTheme.shapes.small) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (place?.name == CURRENT_LOCATION) Icons.Filled.MyLocation else icon, null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(place?.name ?: "Megálló, cím vagy jelenlegi helyzet", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (place == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** Egy útvonalterv összefoglaló kártyája. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JourneyCard(tt: Timetable, j: Journey, onClick: () -> Unit) {
    val now = nowTicker()
    val leave = Fmt.epoch(j.day, j.depSec)
    val desc = "Indulás ${Fmt.clock(j.day, j.depSec)}, érkezés ${Fmt.clock(j.day, j.arrSec)}, ${Fmt.duration(j.durationSec)}, ${j.transfers} átszállás"
    ListCard(onClick, Modifier.semantics(mergeDescendants = true) { contentDescription = desc }) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${Fmt.clock(j.day, j.depSec)} – ${Fmt.clock(j.day, j.arrSec)}",
                    style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text(Fmt.duration(j.durationSec), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                j.legs.forEachIndexed { i, l ->
                    if (i > 0) Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(14.dp).align(Alignment.CenterVertically),
                        tint = MaterialTheme.colorScheme.outline)
                    when (l) {
                        is WalkLeg -> Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
                            WalkIcon(); Text("${(l.durationSec + 59) / 60}", style = MaterialTheme.typography.labelMedium)
                        }
                        is TransitLeg -> LineBadge(tt.routes[l.routeIndex])
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            val first = j.transitLegs.firstOrNull()
            val parts = buildList {
                val mins = ((leave - now) / 60).toInt()
                add(if (mins in 0..90) (if (mins <= 0) "Indulj most" else "Indulj $mins perc múlva") else "Indulás ${Fmt.clock(leave)}")
                if (first != null) add("${tt.stops.names[first.boardStop]}")
                add(if (j.transfers == 0) "átszállás nélkül" else "${j.transfers} átszállás")
                if (j.walkSec > 0) add("${(j.walkSec + 59) / 60} p gyalog")
                if (j.waitSec >= 120) add("${j.waitSec / 60} p várakozás")
            }
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
