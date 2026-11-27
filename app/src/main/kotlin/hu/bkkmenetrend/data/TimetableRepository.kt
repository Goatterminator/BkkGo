package hu.bkkmenetrend.data

import android.content.Context
import hu.bkkmenetrend.core.FeedMeta
import hu.bkkmenetrend.core.Router
import hu.bkkmenetrend.core.TimetableIO
import hu.bkkmenetrend.core.TransitIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

/** Honnan származik a betöltött menetrend. */
enum class DataOrigin { BUNDLED, DOWNLOADED }

sealed interface TimetableState {
    data object Loading : TimetableState
    data class Ready(
        val index: TransitIndex,
        val router: Router,
        val origin: DataOrigin,
        val fileUpdatedMillis: Long,
    ) : TimetableState {
        val meta: FeedMeta get() = index.tt.meta
    }
    data class Failed(val message: String) : TimetableState
}

/** Adatfrissesség a felhasználó felé. */
enum class Freshness { FRESH, AGING, STALE, EXPIRED }

fun TimetableState.Ready.freshness(today: Int = LocalDate.now().toEpochDay().toInt()): Freshness {
    val ageDays = (System.currentTimeMillis() - meta.compiledAtMillis) / 86_400_000L
    return when {
        today > meta.endDay -> Freshness.EXPIRED
        meta.endDay - today < 3 || ageDays > 14 -> Freshness.STALE
        ageDays > 7 -> Freshness.AGING
        else -> Freshness.FRESH
    }
}

/**
 * Az offline menetrend betöltése: elsőként a letöltött csomag (filesDir/timetable.bin),
 * ennek hiányában vagy hibája esetén az APK-ba csomagolt alapadat.
 */
class TimetableRepository(private val context: Context, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<TimetableState>(TimetableState.Loading)
    val state: StateFlow<TimetableState> = _state

    val downloadedFile: File get() = File(context.filesDir, "timetable.bin")

    suspend fun ready(): TimetableState.Ready = state.filterIsInstance<TimetableState.Ready>().first()
    val current: TimetableState.Ready? get() = state.value as? TimetableState.Ready

    fun load() {
        scope.launch {
            _state.value = try { loadBest() } catch (e: Throwable) {
                TimetableState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun bundledMeta(): FeedMeta = context.assets.open("timetable.bin").use { TimetableIO.readMeta(it) }

    private fun loadBest(): TimetableState.Ready {
        val f = downloadedFile
        if (f.exists()) {
            try {
                val dl = f.inputStream().use { TimetableIO.readMeta(it) }
                // A csomagolt adat lehet frissebb (pl. alkalmazásfrissítés után).
                val bundled = runCatching { bundledMeta() }.getOrNull()
                if (bundled == null || dl.compiledAtMillis >= bundled.compiledAtMillis) {
                    val tt = f.inputStream().use { TimetableIO.read(it) }
                    return ready(tt, DataOrigin.DOWNLOADED, f.lastModified())
                }
            } catch (_: Throwable) {
                f.delete() // sérült letöltés: visszaesünk az alapadatra
            }
        }
        val tt = context.assets.open("timetable.bin").use { TimetableIO.read(it) }
        return ready(tt, DataOrigin.BUNDLED, tt.meta.compiledAtMillis)
    }

    private fun ready(tt: hu.bkkmenetrend.core.Timetable, origin: DataOrigin, updated: Long): TimetableState.Ready {
        val idx = TransitIndex(tt)
        idx.groups // indexek előkészítése a háttérszálon
        return TimetableState.Ready(idx, Router(idx), origin, updated)
    }

    /** Új csomag telepítése (atomikus csere), majd újratöltés. */
    fun install(newFile: File) {
        val target = downloadedFile
        val tmp = File(target.path + ".new")
        newFile.copyTo(tmp, overwrite = true)
        if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
        load()
    }

    fun resetToBundled() {
        downloadedFile.delete()
        load()
    }
}
