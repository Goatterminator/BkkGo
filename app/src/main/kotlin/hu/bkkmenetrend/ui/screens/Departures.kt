package hu.bkkmenetrend.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.core.Departure
import hu.bkkmenetrend.core.StopGroup
import hu.bkkmenetrend.core.Timetable
import hu.bkkmenetrend.data.TimetableState
import hu.bkkmenetrend.data.realtime.Live
import hu.bkkmenetrend.data.realtime.RealtimeRepository
import hu.bkkmenetrend.data.realtime.RtStopTime
import hu.bkkmenetrend.ui.components.LineBadge
import hu.bkkmenetrend.ui.components.LiveBadge
import hu.bkkmenetrend.ui.components.ScheduledBadge
import hu.bkkmenetrend.ui.components.WheelchairMark
import hu.bkkmenetrend.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Indulási lista állapota: menetrend + (ha friss) valós idejű előrejelzés. */
class DepartureBoard(
    val departures: List<Departure> = emptyList(),
    val live: Map<String, RtStopTime> = emptyMap(),
    val liveFetchedAt: Long = 0,
    val liveStatus: Live<*>? = null,
) {
    /** Csak friss (2 percnél nem régebbi) előrejelzést tekintünk valós idejűnek. */
    val liveFresh get() = liveFetchedAt > 0 && System.currentTimeMillis() - liveFetchedAt < RealtimeRepository.PREDICTION_MAX_AGE_MS
    fun liveFor(d: Departure): RtStopTime? = if (liveFresh) live[d.tripId]?.takeIf { it.predictedDeparture != null } else null
    fun effectiveTime(d: Departure): Long = liveFor(d)?.predictedDeparture ?: d.epochSec
}

/** Indulások betöltése; a valós idejű lekérés hibája nem akadályozza a menetrendi adatokat. */
@Composable
fun rememberDepartureBoard(tt: TimetableState.Ready, group: StopGroup?, windowMin: Int = 90, routeFilter: Int = -1, limit: Int = 60): DepartureBoard {
    val c = appContainer()
    val net by netState()
    var board by remember(group, routeFilter) { mutableStateOf(DepartureBoard()) }
    produceTicking(listOf(group?.key, routeFilter, net.online, tt), 30_000) {
        if (group == null) return@produceTicking
        val now = System.currentTimeMillis() / 1000
        val deps = withContext(Dispatchers.Default) {
            tt.index.departures(group.members, now - 60, windowMin * 60, limit, routeFilter)
        }
        board = DepartureBoard(deps, board.live, board.liveFetchedAt, board.liveStatus)
        val ids = group.members.map { tt.index.tt.stops.ids[it] }
        val live = c.realtime.arrivals(ids, windowMin)
        board = when (live) {
            is Live.Ok -> DepartureBoard(deps, live.data, live.fetchedAt, live)
            else -> DepartureBoard(deps, emptyMap(), 0, live)
        }
    }
    return board
}

@Composable
fun DepartureRow(t: Timetable, d: Departure, board: DepartureBoard, now: Long, showStopName: Boolean = false, onClick: () -> Unit) {
    val route = t.routes[d.routeIndex]
    val live = board.liveFor(d)
    val time = live?.predictedDeparture ?: d.epochSec
    val delayMin = live?.predictedDeparture?.let { ((it - d.epochSec) / 60).toInt() } ?: 0
    val desc = "${route.mode.labelHu} ${route.shortName}, ${d.headsign} felé, " +
        (if (live != null) "valós idejű előrejelzés szerint " else "menetrend szerint ") + Fmt.countdown(time, now)
    Row(
        Modifier.fillMaxWidth().clickableItem(onClick).padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineBadge(route, Modifier.width(52.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.headsign, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                if (d.wheelchair.toInt() == 1) { Spacer(Modifier.width(4.dp)); WheelchairMark() }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (live != null) LiveBadge(text = when {
                    delayMin > 1 -> "élő · +$delayMin perc"
                    delayMin < -1 -> "élő · ${-delayMin} perccel korábban"
                    else -> "élő"
                }) else ScheduledBadge()
                if (showStopName) {
                    Text("  ·  ${t.stops.names[d.stop]}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(Fmt.countdown(time, now), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End,
                color = if (live != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface)
            if (time - now in 60..3599) Text(Fmt.clock(time), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Rövid szöveges magyarázat, miért nincs valós idejű adat. */
fun liveStatusText(status: Live<*>?, online: Boolean): String? = when {
    !online -> "Offline: menetrend szerinti indulások. Élő adatok internetkapcsolattal érhetők el."
    status is Live.NoKey -> "Valós idejű adatokhoz BKK API-kulcs szükséges (Beállítások)."
    status is Live.Error -> "Valós idejű adat nem érhető el (${status.message}). Menetrend szerinti időpontok láthatók."
    else -> null
}
