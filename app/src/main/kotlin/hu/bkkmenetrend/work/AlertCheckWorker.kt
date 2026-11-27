package hu.bkkmenetrend.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import hu.bkkmenetrend.container
import hu.bkkmenetrend.data.realtime.Live
import java.util.concurrent.TimeUnit
import hu.bkkmenetrend.util.capitalizeFirst
import hu.bkkmenetrend.util.htmlToPlain

/** Időszakos ellenőrzés: új forgalmi változás a kedvenc vonalakon/megállókban. Csak online fut. */
class AlertCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    companion object {
        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) { wm.cancelUniqueWork("alert_check"); return }
            val req = PeriodicWorkRequestBuilder<AlertCheckWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork("alert_check", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }

    override suspend fun doWork(): Result {
        val c = applicationContext.container
        val s = c.settings.get()
        if (!s.alertNotifications || !s.hasApiKey) return Result.success()
        val dao = c.db.favorites()
        val favRoutes = dao.routesNow().map { it.routeId }.toSet()
        val favStops = dao.stopsNow().flatMap { it.stopIds.split(',') }.toSet()
        val reminderRoutes = dao.activeReminders(System.currentTimeMillis()).flatMap { it.routeIds.split(',') }.toSet()
        val watchRoutes = favRoutes + reminderRoutes
        if (watchRoutes.isEmpty() && favStops.isEmpty()) return Result.success()

        val alerts = c.realtime.alerts(force = true) as? Live.Ok ?: return Result.retry()
        val seen = c.settings.seenAlerts()
        val relevant = alerts.data.filter { a -> a.routeIds.any { it in watchRoutes } || a.stopIds.any { it in favStops } }
        val fresh = relevant.filter { it.id !in seen }
        fresh.take(3).forEach { a ->
            Notifications.show(applicationContext, Notifications.CH_ALERTS, a.id.hashCode(), a.header.htmlToPlain().capitalizeFirst().ifBlank { a.effectLabel },
                a.description.htmlToPlain().take(300), "news")
        }
        c.settings.setSeenAlerts(seen + relevant.map { it.id })
        return Result.success()
    }
}
