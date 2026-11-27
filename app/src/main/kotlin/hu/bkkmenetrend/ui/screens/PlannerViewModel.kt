package hu.bkkmenetrend.ui.screens

import android.app.Application
import android.location.Geocoder
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import hu.bkkmenetrend.container
import hu.bkkmenetrend.core.Journey
import hu.bkkmenetrend.core.Place
import hu.bkkmenetrend.core.RoutingRequest
import hu.bkkmenetrend.core.TransitLeg
import hu.bkkmenetrend.core.nowServiceTime
import hu.bkkmenetrend.data.db.Reminder
import hu.bkkmenetrend.util.Fmt
import hu.bkkmenetrend.work.ReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class TimeMode(val label: String) { NOW("Most"), DEPART("Indulás"), ARRIVE("Érkezés") }
enum class PlaceField { FROM, TO }

sealed interface PlanState {
    data object Idle : PlanState
    data object Loading : PlanState
    data class Done(val journeys: List<Journey>, val request: RoutingRequest, val plannedAtMillis: Long) : PlanState
    data class Error(val message: String) : PlanState
}

data class PlannerUi(
    val from: Place? = null,
    val to: Place? = null,
    val mode: TimeMode = TimeMode.NOW,
    val day: Int = nowServiceTime().first,
    val sec: Int = nowServiceTime().second,
    val wheelchair: Boolean = false,
    val state: PlanState = PlanState.Idle,
)

const val CURRENT_LOCATION = "Jelenlegi helyzet"

class PlannerViewModel(app: Application) : AndroidViewModel(app) {
    private val c = app.container
    private val _ui = MutableStateFlow(PlannerUi())
    val ui: StateFlow<PlannerUi> = _ui
    private var job: Job? = null

    init {
        viewModelScope.launch { _ui.update { it.copy(wheelchair = c.settings.get().wheelchair) } }
    }

    fun setPlace(field: PlaceField, p: Place?) = _ui.update {
        (if (field == PlaceField.FROM) it.copy(from = p) else it.copy(to = p)).copy(state = PlanState.Idle)
    }
    fun swap() = _ui.update { it.copy(from = it.to, to = it.from, state = PlanState.Idle) }
    fun setMode(m: TimeMode) = _ui.update {
        if (m == TimeMode.NOW) { val (d, s) = nowServiceTime(); it.copy(mode = m, day = d, sec = s) } else it.copy(mode = m)
    }
    fun setDateTime(day: Int, sec: Int) = _ui.update { it.copy(day = day, sec = sec, mode = if (it.mode == TimeMode.NOW) TimeMode.DEPART else it.mode) }
    fun setWheelchair(v: Boolean) = _ui.update { it.copy(wheelchair = v) }

    fun prefill(from: Place, to: Place) = _ui.update { it.copy(from = from, to = to, mode = TimeMode.NOW, state = PlanState.Idle) }

    fun plan() {
        val u = _ui.value
        val from = u.from ?: return _ui.update { it.copy(state = PlanState.Error("Add meg az indulási helyet.")) }
        val to = u.to ?: return _ui.update { it.copy(state = PlanState.Error("Add meg az úti célt.")) }
        job?.cancel()
        job = viewModelScope.launch {
            _ui.update { it.copy(state = PlanState.Loading) }
            val tt = c.timetable.ready()
            val (day, sec) = if (u.mode == TimeMode.NOW) nowServiceTime() else u.day to u.sec
            if (!tt.index.coversDay(day)) {
                _ui.update {
                    it.copy(state = PlanState.Error(
                        "A letöltött menetrend ${Fmt.date(tt.meta.startDay)} és ${Fmt.date(tt.meta.endDay)} között érvényes. " +
                            "Válassz ebbe eső napot, vagy frissítsd az offline csomagot.",
                    ))
                }
                return@launch
            }
            val req = RoutingRequest(from, to, day, sec, arriveBy = u.mode == TimeMode.ARRIVE, wheelchair = u.wheelchair)
            val res = withContext(Dispatchers.Default) { runCatching { tt.router.plan(req) } }
            res.onSuccess { list ->
                _ui.update { it.copy(state = PlanState.Done(list, req, System.currentTimeMillis())) }
                if (from.name != CURRENT_LOCATION && to.name != CURRENT_LOCATION) c.favorites.recordJourney(from, to)
            }.onFailure { e ->
                _ui.update { it.copy(state = PlanState.Error("Hiba a tervezés közben: ${e.message}")) }
            }
        }
    }

    fun journey(i: Int): Journey? = (_ui.value.state as? PlanState.Done)?.journeys?.getOrNull(i)

    suspend fun saveFavorite(fav: Boolean) {
        val u = _ui.value
        if (u.from != null && u.to != null) c.favorites.setJourneyFavorite(u.from, u.to, fav)
    }

    suspend fun isFavorite(): Boolean {
        val u = _ui.value
        return u.from != null && u.to != null && c.favorites.dao.findJourney(u.from.name, u.to.name)?.favorite == true
    }

    /** Indulás előtti értesítés ütemezése. Visszaadja az értesítés időpontját vagy null-t, ha már késő. */
    suspend fun remind(j: Journey, minutesBefore: Int): Long? {
        val tt = c.timetable.current ?: return null
        val first = j.transitLegs.firstOrNull() ?: return null
        val leaveAt = Fmt.epoch(j.day, j.depSec) * 1000
        val fireAt = leaveAt - minutesBefore * 60_000L
        if (fireAt < System.currentTimeMillis()) return null
        val route = tt.index.tt.routes[first.routeIndex]
        val r = Reminder(
            id = "${j.signature.hashCode()}_${j.depSec}_${j.day}",
            title = "Indulj $minutesBefore perc múlva: ${route.shortName} ${Fmt.clock(j.day, first.depSec)}",
            text = "${tt.index.tt.stops.names[first.boardStop]} → ${first.headsign}. " +
                "Érkezés: ${Fmt.clock(j.day, j.arrSec)} (${_ui.value.to?.name ?: ""})",
            fireAt = fireAt,
            tripIds = j.transitLegs.joinToString(",") { it.tripId },
            routeIds = j.transitLegs.joinToString(",") { tt.index.tt.routes[it.routeIndex].id },
        )
        c.db.favorites().addReminder(r)
        ReminderWorker.schedule(getApplication(), r)
        return fireAt
    }

    /** Címkeresés (online, a rendszer Geocoder szolgáltatásával), Budapest környékére szűrve. */
    suspend fun geocode(query: String): List<Place> = withContext(Dispatchers.IO) {
        if (!c.connectivity.isOnline || !Geocoder.isPresent() || query.length < 3) return@withContext emptyList()
        runCatching {
            @Suppress("DEPRECATION")
            Geocoder(getApplication(), Locale("hu", "HU"))
                .getFromLocationName(query, 5, 47.30, 18.85, 47.70, 19.35)
                .orEmpty()
                .map { a ->
                    val name = listOfNotNull(a.thoroughfare?.let { t -> t + (a.subThoroughfare?.let { " $it" } ?: "") }, a.locality)
                        .joinToString(", ").ifBlank { a.getAddressLine(0) ?: query }
                    Place(name, a.latitude, a.longitude)
                }
        }.getOrDefault(emptyList())
    }

    fun firstTransit(j: Journey): TransitLeg? = j.transitLegs.firstOrNull()
}
