package hu.bkkmenetrend.data.realtime

import hu.bkkmenetrend.BuildConfig
import hu.bkkmenetrend.data.ConnectivityMonitor
import hu.bkkmenetrend.data.SettingsRepository
import hu.bkkmenetrend.data.TimetableRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/** Valós idejű lekérdezés eredménye — a hiány okát is megnevezzük a felületen. */
sealed interface Live<out T> {
    data class Ok<T>(val data: T, val fetchedAt: Long) : Live<T>
    data object NoKey : Live<Nothing>
    data object Offline : Live<Nothing>
    data class Error(val message: String) : Live<Nothing>
}

/** Előrejelzett indulás egy megállóban (FUTÁR). */
data class RtStopTime(
    val tripId: String,
    val stopId: String,
    val scheduledDeparture: Long,
    val predictedDeparture: Long?,
    val predictedArrival: Long?,
    val uncertain: Boolean,
)

class RealtimeRepository(
    private val http: OkHttpClient,
    private val settings: SettingsRepository,
    private val connectivity: ConnectivityMonitor,
    private val timetable: TimetableRepository,
) {
    companion object {
        /** Ennél régebbi járműpozíciót nem mutatunk élőként. */
        const val VEHICLE_MAX_AGE_SEC = 180
        /** Ennél régebbi előrejelzést nem jelölünk valós idejűnek. */
        const val PREDICTION_MAX_AGE_MS = 120_000L
        private const val VEHICLE_CACHE_MS = 12_000L
        private const val ALERT_CACHE_MS = 120_000L
    }

    private val base = BuildConfig.BKK_API_BASE
    private val mutex = Mutex()
    private var vehicleCache: Live.Ok<List<Vehicle>>? = null
    private var alertCache: Live.Ok<List<ServiceAlert>>? = null

    private suspend fun key(): String? = settings.get().apiKey.takeIf { it.isNotBlank() }

    private suspend fun fetchBytes(url: String): ByteArray = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            val body = r.body?.bytes() ?: throw IOException("Üres válasz")
            if (r.code == 401 || r.code == 403 || (body.size < 200 && String(body).contains("API key", true)))
                throw IOException("Érvénytelen BKK API-kulcs")
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            body
        }
    }

    private inline fun <T> guard(block: () -> Live<T>): Live<T> = try { block() } catch (e: Exception) {
        Live.Error(e.message ?: "Hálózati hiba")
    }

    /** Protobuf válasz előkészítése: gzip kicsomagolás, és érthető hiba, ha nem protobuf jött. */
    private fun protobufBody(bytes: ByteArray): ByteArray {
        if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte())
            return java.util.zip.GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
        val head = String(bytes, 0, minOf(bytes.size, 80), Charsets.UTF_8).trimStart()
        if (head.startsWith("{") || head.startsWith("<")) throw IOException("Váratlan válasz a szervertől: ${head.take(60)}")
        return bytes
    }

    private fun <T> parseOrExplain(bytes: ByteArray, parse: (ByteArray) -> T): T = try { parse(bytes) } catch (e: Exception) {
        val hex = bytes.take(8).joinToString(" ") { "%02x".format(it) }
        throw IOException("Nem értelmezhető válasz (${bytes.size} bájt, eleje: $hex)")
    }

    suspend fun vehicles(force: Boolean = false): Live<List<Vehicle>> = mutex.withLock {
        if (!connectivity.isOnline) return Live.Offline
        val k = key() ?: return Live.NoKey
        vehicleCache?.let { if (!force && System.currentTimeMillis() - it.fetchedAt < VEHICLE_CACHE_MS) return it }
        guard {
            val bytes = fetchBytes("$base/gtfs-rt/full/VehiclePositions.pb?key=$k")
            val feed = withContext(Dispatchers.Default) { parseOrExplain(protobufBody(bytes), GtfsRealtimeParser::parseVehicles) }
            val now = System.currentTimeMillis() / 1000
            // Elavult pozíciókat kiszűrjük: ezek nem jelenhetnek meg „élő”-ként.
            val fresh = feed.items.filter { v ->
                val ts = if (v.timestamp > 0) v.timestamp else feed.headerTimestamp
                ts > 0 && now - ts <= VEHICLE_MAX_AGE_SEC
            }
            Live.Ok(fresh, System.currentTimeMillis()).also { vehicleCache = it }
        }
    }

    suspend fun alerts(force: Boolean = false): Live<List<ServiceAlert>> = mutex.withLock {
        if (!connectivity.isOnline) return Live.Offline
        val k = key() ?: return Live.NoKey
        alertCache?.let { if (!force && System.currentTimeMillis() - it.fetchedAt < ALERT_CACHE_MS) return it }
        guard {
            val bytes = fetchBytes("$base/gtfs-rt/full/Alerts.pb?key=$k")
            val feed = withContext(Dispatchers.Default) { parseOrExplain(protobufBody(bytes), GtfsRealtimeParser::parseAlerts) }
            val now = System.currentTimeMillis() / 1000
            Live.Ok(feed.items.filter { it.activeAt(now) || it.start > now }, System.currentTimeMillis())
                .also { alertCache = it }
        }
    }

    /** Előrejelzett indulások a megadott megállókhoz (GTFS stop_id-k). */
    suspend fun arrivals(stopIds: List<String>, minutesAfter: Int = 60): Live<Map<String, RtStopTime>> {
        if (!connectivity.isOnline) return Live.Offline
        val k = key() ?: return Live.NoKey
        return guard {
            val maps = coroutineScope {
                stopIds.take(10).map { sid -> async { arrivalsForStop(k, sid, minutesAfter) } }.awaitAll()
            }
            val merged = HashMap<String, RtStopTime>()
            maps.forEach { merged.putAll(it) }
            Live.Ok(merged, System.currentTimeMillis())
        }
    }

    private suspend fun arrivalsForStop(key: String, stopId: String, minutesAfter: Int): Map<String, RtStopTime> {
        val url = "$base/otp/api/where/arrivals-and-departures-for-stop.json".toHttpUrl().newBuilder()
            .addQueryParameter("key", key)
            .addQueryParameter("stopId", "BKK_$stopId")
            .addQueryParameter("minutesBefore", "0")
            .addQueryParameter("minutesAfter", minutesAfter.toString())
            .addQueryParameter("includeReferences", "false")
            .build().toString()
        val text = String(fetchBytes(url), Charsets.UTF_8)
        return withContext(Dispatchers.Default) { parseArrivals(text, stopId) }
    }

    /** Toleráns JSON feldolgozás: csak a szükséges mezőket olvassuk, a hiányzókat kihagyjuk. */
    internal fun parseArrivals(json: String, stopId: String): Map<String, RtStopTime> {
        val root = JSONObject(json)
        val code = root.optInt("code", 200)
        if (code != 200) throw IOException(root.optString("text", "FUTÁR hiba ($code)"))
        val entry = root.optJSONObject("data")?.optJSONObject("entry") ?: return emptyMap()
        val arr = entry.optJSONArray("stopTimes") ?: return emptyMap()
        val out = HashMap<String, RtStopTime>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val trip = o.optString("tripId").removePrefix("BKK_")
            if (trip.isEmpty()) continue
            fun t(name: String): Long? = if (o.has(name) && !o.isNull(name)) o.optLong(name).takeIf { it > 0 } else null
            out[trip] = RtStopTime(
                tripId = trip,
                stopId = o.optString("stopId", stopId).removePrefix("BKK_"),
                scheduledDeparture = t("departureTime") ?: t("arrivalTime") ?: 0,
                predictedDeparture = t("predictedDepartureTime"),
                predictedArrival = t("predictedArrivalTime"),
                uncertain = o.optBoolean("uncertain", false),
            )
        }
        return out
    }
}
