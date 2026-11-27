package hu.bkkmenetrend.work

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import hu.bkkmenetrend.BuildConfig
import hu.bkkmenetrend.container
import hu.bkkmenetrend.core.GtfsCompiler
import hu.bkkmenetrend.core.TimetableIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * „Offline csomag letöltése”: a hivatalos BKK GTFS letöltése és helyi feldolgozása.
 * Hiba esetén a korábbi adatok változatlanul megmaradnak.
 */
class OfflinePackageWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    companion object {
        const val UNIQUE = "offline_package"
        const val UNIQUE_AUTO = "offline_package_auto"
        const val KEY_STAGE = "stage"
        const val KEY_FRACTION = "fraction"
        const val KEY_ERROR = "error"
        const val KEY_SHAPES = "shapes"
        private const val NOTIF_ID = 4201

        fun enqueue(context: Context, wifiOnly: Boolean, includeShapes: Boolean) {
            val req = OneTimeWorkRequestBuilder<OfflinePackageWorker>()
                .setConstraints(constraints(wifiOnly, charging = false))
                .setInputData(workDataOf(KEY_SHAPES to includeShapes))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE, ExistingWorkPolicy.REPLACE, req)
        }

        fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(UNIQUE)

        /** Heti automatikus frissítés Wi-Fi-n, töltés közben. */
        fun scheduleAuto(context: Context, enabled: Boolean, includeShapes: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) { wm.cancelUniqueWork(UNIQUE_AUTO); return }
            val req = PeriodicWorkRequestBuilder<OfflinePackageWorker>(7, TimeUnit.DAYS)
                .setConstraints(constraints(wifiOnly = true, charging = true))
                .setInputData(workDataOf(KEY_SHAPES to includeShapes))
                .build()
            wm.enqueueUniquePeriodicWork(UNIQUE_AUTO, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        private fun constraints(wifiOnly: Boolean, charging: Boolean) = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresStorageNotLow(true)
            .setRequiresCharging(charging)
            .build()
    }

    private suspend fun report(stage: String, fraction: Float) {
        setProgress(workDataOf(KEY_STAGE to stage, KEY_FRACTION to fraction))
        runCatching { setForeground(foreground(stage, fraction)) }
    }

    private fun foreground(stage: String, fraction: Float): ForegroundInfo {
        val n = Notifications.progress(applicationContext, "Offline csomag frissítése", stage, fraction)
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(NOTIF_ID, n)
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foreground("Előkészítés…", 0f)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext.container
        val zip = File(applicationContext.cacheDir, "budapest_gtfs.zip")
        val out = File(applicationContext.cacheDir, "timetable.compiled.bin")
        try {
            report("Letöltés…", 0f)
            download(c, zip)
            report("Feldolgozás…", 0.5f)
            var lastReport = 0L
            val tt = GtfsCompiler(
                sourceUrl = BuildConfig.GTFS_URL,
                includeShapes = inputData.getBoolean(KEY_SHAPES, true),
                progress = { stage, f ->
                    val now = System.currentTimeMillis()
                    if (now - lastReport > 700) {
                        lastReport = now
                        setProgressAsync(workDataOf(KEY_STAGE to stage, KEY_FRACTION to 0.5f + f * 0.45f))
                    }
                },
                isCancelled = { isStopped },
            ).compile(zip)
            report("Mentés…", 0.96f)
            out.outputStream().use { TimetableIO.write(tt, it) }
            // ellenőrzés visszaolvasással, csak ezután cseréljük le a régit
            out.inputStream().use { TimetableIO.readMeta(it) }
            c.timetable.install(out)
            Result.success()
        } catch (e: GtfsCompiler.CancelledException) {
            Result.failure(workDataOf(KEY_ERROR to "Megszakítva"))
        } catch (e: Throwable) {
            if (runAttemptCount < 2 && e is IOException) Result.retry()
            else Result.failure(workDataOf(KEY_ERROR to (e.message ?: e.javaClass.simpleName)))
        } finally {
            zip.delete(); out.delete()
        }
    }

    private suspend fun download(c: hu.bkkmenetrend.AppContainer, target: File) {
        val client = c.http.newBuilder().readTimeout(60, TimeUnit.SECONDS).cache(null).build()
        client.newCall(Request.Builder().url(BuildConfig.GTFS_URL).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Letöltési hiba: HTTP ${r.code}")
            val body = r.body ?: throw IOException("Üres válasz")
            val total = body.contentLength().takeIf { it > 0 } ?: 70_000_000L
            var read = 0L; var last = 0L
            body.byteStream().use { input ->
                target.outputStream().use { o ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        if (isStopped) throw GtfsCompiler.CancelledException()
                        val n = input.read(buf); if (n < 0) break
                        o.write(buf, 0, n); read += n
                        if (read - last > 1_000_000) {
                            last = read
                            report("Letöltés: ${read / 1_000_000} / ${total / 1_000_000} MB", 0.5f * read / total)
                        }
                    }
                }
            }
        }
    }
}
