package hu.bkkmenetrend.data

import hu.bkkmenetrend.core.Place
import hu.bkkmenetrend.core.Route
import hu.bkkmenetrend.core.StopGroup
import hu.bkkmenetrend.core.TransitIndex
import hu.bkkmenetrend.data.db.AppDatabase
import hu.bkkmenetrend.data.db.FavoriteRoute
import hu.bkkmenetrend.data.db.FavoriteStop
import hu.bkkmenetrend.data.db.SavedJourney

class FavoritesRepository(db: AppDatabase) {
    val dao = db.favorites()
    val stops = dao.stops()
    val routes = dao.routes()
    val journeys = dao.journeys()
    val reminders = dao.reminders()

    suspend fun toggleStop(idx: TransitIndex, g: StopGroup, isFav: Boolean) {
        if (isFav) dao.removeStop(g.key)
        else dao.addStop(FavoriteStop(g.key, g.name, g.lat, g.lon, g.members.joinToString(",") { idx.tt.stops.ids[it] }))
    }

    suspend fun toggleRoute(r: Route, isFav: Boolean) {
        if (isFav) dao.removeRoute(r.id)
        else dao.addRoute(FavoriteRoute(r.id, r.shortName, r.longName, r.color, r.textColor, r.mode.name))
    }

    /** Útvonalkeresés naplózása: a gyakori útvonalak a főoldalon jelennek meg. */
    suspend fun recordJourney(from: Place, to: Place) {
        val old = dao.findJourney(from.name, to.name)
        dao.putJourney(
            old?.copy(useCount = old.useCount + 1, lastUsed = System.currentTimeMillis())
                ?: SavedJourney(
                    fromName = from.name, fromLat = from.lat, fromLon = from.lon, fromKey = from.stopGroupKey,
                    toName = to.name, toLat = to.lat, toLon = to.lon, toKey = to.stopGroupKey,
                ),
        )
    }

    suspend fun setJourneyFavorite(from: Place, to: Place, favorite: Boolean) {
        recordJourney(from, to)
        dao.findJourney(from.name, to.name)?.let { dao.putJourney(it.copy(favorite = favorite)) }
    }

    suspend fun removeJourney(id: Long) = dao.removeJourney(id)
}

/** Kedvenc megálló visszakeresése az aktuális menetrendben (adatfrissítés után is). */
fun TransitIndex.resolve(f: FavoriteStop): StopGroup? {
    groupByKey[f.key]?.let { return it }
    val ids = f.stopIds.split(',').toSet()
    for (id in ids) stopIndexOrNull(id)?.let { return groupOf(it) }
    return groups.firstOrNull { it.name == f.name }
}

fun TransitIndex.stopIndexOrNull(id: String): Int? = tt.stopIndexById[id]

fun SavedJourney.fromPlace() = Place(fromName, fromLat, fromLon, fromKey)
fun SavedJourney.toPlace() = Place(toName, toLat, toLon, toKey)
