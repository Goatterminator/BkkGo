package hu.bkkmenetrend.data

import hu.bkkmenetrend.core.BUDAPEST
import hu.bkkmenetrend.core.Mode
import hu.bkkmenetrend.core.TransitIndex
import hu.bkkmenetrend.data.db.AppDatabase
import hu.bkkmenetrend.data.db.CollectedStop
import hu.bkkmenetrend.data.db.GameStat
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant

/** Amire várunk: a játék tetején visszaszámlálás látszik. */
data class WaitTarget(val label: String, val epochSec: Long)

sealed interface CollectResult {
    data class New(val name: String, val total: Int) : CollectResult
    data class Again(val name: String, val visits: Int) : CollectResult
    data class TooFar(val nearestName: String?, val meters: Int?) : CollectResult
}

data class Achievement(val id: String, val title: String, val text: String, val unlocked: Boolean, val progress: Float = if (unlocked) 1f else 0f)

object Games {
    const val RUNNER = "night_runner"
    const val QUIZ = "line_quiz"
}

/** Játékok és Megállógyűjtő: minden adat helyben, offline is működik. */
class GameRepository(db: AppDatabase) {
    private val dao = db.games()
    val collected = dao.collected()
    val stats = dao.stats()
    val waiting = MutableStateFlow<WaitTarget?>(null)

    companion object {
        /** Ennyi méteren belül számít „ott voltál”-nak egy megálló. */
        const val COLLECT_RADIUS_M = 80.0
        private const val REVISIT_MIN_MS = 3_600_000L
    }

    suspend fun tryCollect(idx: TransitIndex, lat: Double, lon: Double): CollectResult {
        val near = idx.nearbyGroups(lat, lon, COLLECT_RADIUS_M, 1).firstOrNull()
            ?: return idx.nearbyGroups(lat, lon, 1500.0, 1).firstOrNull()
                .let { CollectResult.TooFar(it?.first?.name, it?.second?.toInt()) }
        val g = near.first
        val now = System.currentTimeMillis()
        val old = dao.collectedByKey(g.key)
        if (old != null) {
            val again = if (now - old.lastAt > REVISIT_MIN_MS) old.copy(lastAt = now, visits = old.visits + 1) else old
            dao.putCollected(again)
            return CollectResult.Again(g.name, again.visits)
        }
        dao.putCollected(
            CollectedStop(
                key = g.key, name = g.name, lat = g.lat, lon = g.lon,
                modes = g.modes.joinToString(",") { it.name },
                routeIds = g.routes.joinToString(",") { idx.tt.routes[it].id },
                firstAt = now, lastAt = now, visits = 1,
            ),
        )
        return CollectResult.New(g.name, -1)
    }

    /** Csendes begyűjtés (térkép/közeli megállók megnyitásakor), csak új megállót jelez. */
    suspend fun collectQuietly(idx: TransitIndex, lat: Double, lon: Double): String? =
        (tryCollect(idx, lat, lon) as? CollectResult.New)?.name

    suspend fun recordGame(game: String, score: Int, perfects: Int = 0) {
        val old = dao.stat(game)
        dao.putStat(GameStat(game, maxOf(old?.best ?: 0, score), (old?.plays ?: 0) + 1, (old?.perfects ?: 0) + perfects, System.currentTimeMillis()))
    }

    /** Vonalankénti haladás: a vonal összes megállócsoportjából mennyi van begyűjtve. */
    fun lineProgress(idx: TransitIndex, collectedKeys: Set<String>): List<Triple<Int, Int, Int>> {
        val tt = idx.tt
        val perRoute = HashMap<Int, HashSet<String>>()
        tt.patterns.forEach { p -> val set = perRoute.getOrPut(p.routeIndex) { HashSet() }; p.stops.forEach { set += idx.groupOf(it).key } }
        return perRoute.map { (r, keys) -> Triple(r, keys.count { it in collectedKeys }, keys.size) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Triple<Int, Int, Int>> { it.second.toFloat() / it.third }.thenByDescending { it.second })
    }

    fun achievements(idx: TransitIndex?, collected: List<CollectedStop>, stats: List<GameStat>): List<Achievement> {
        val n = collected.size
        val modes = collected.flatMap { it.modes.split(',') }.toSet()
        val routeIds = collected.flatMap { it.routeIds.split(',') }.toSet()
        val metros = listOf("5100", "5200", "5300", "5400")
        val metroCount = idx?.let { i -> metros.count { id -> i.tt.routeIndexById[id]?.let { i.tt.routes[it].id in routeIds } == true } }
            ?: metros.count { it in routeIds }
        val night = collected.any { c -> Instant.ofEpochMilli(c.firstAt).atZone(BUDAPEST).hour in 0..3 }
        val lineDone = idx != null && lineProgress(idx, collected.map { it.key }.toSet()).any { it.second == it.third && it.third >= 5 }
        val run = stats.firstOrNull { it.game == Games.RUNNER }
        val quiz = stats.firstOrNull { it.game == Games.QUIZ }
        fun count(id: String, title: String, text: String, goal: Int) = Achievement(id, title, text, n >= goal, (n.toFloat() / goal).coerceAtMost(1f))
        return listOf(
            count("first", "Első pecsét", "Gyűjts be egy megállót.", 1),
            count("explorer", "Felfedező", "10 különböző megálló.", 10),
            count("citywalker", "Városjáró", "50 különböző megálló.", 50),
            count("expert", "Városismerő", "200 különböző megálló.", 200),
            Achievement("metro", "Metróvadász", "Mind a 4 metróvonal egy-egy megállója.", metroCount == 4, metroCount / 4f),
            Achievement("hev", "HÉV-utas", "Gyűjts be egy HÉV-megállót.", Mode.SUBURBAN_RAIL.name in modes),
            Achievement("ferry", "Hajós", "Gyűjts be egy hajóállomást.", Mode.FERRY.name in modes),
            Achievement("owl", "Éjjeli bagoly", "Pecsételj éjfél és hajnali 4 között.", night),
            Achievement("line", "Vonalbajnok", "Egy teljes vonal minden megállója (min. 5).", lineDone),
            Achievement("driver", "Éjszakai sofőr", "Legalább 1000 pont az Éjszakai járatban.", (run?.best ?: 0) >= 1000, ((run?.best ?: 0) / 1000f).coerceAtMost(1f)),
            Achievement("pro", "Profi pilóta", "Legalább 5000 pont az Éjszakai járatban.", (run?.best ?: 0) >= 5000, ((run?.best ?: 0) / 5000f).coerceAtMost(1f)),
            Achievement("quiz", "Kvízmester", "10/10 a Vonalkvízben.", (quiz?.best ?: 0) >= 10, ((quiz?.best ?: 0) / 10f).coerceAtMost(1f)),
        )
    }
}
