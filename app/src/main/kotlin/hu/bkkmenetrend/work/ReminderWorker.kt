package hu.bkkmenetrend.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import hu.bkkmenetrend.container
import hu.bkkmenetrend.data.db.Reminder
import hu.bkkmenetrend.data.realtime.Live
import java.util.concurrent.TimeUnit
import hu.bkkmenetrend.util.htmlToPlain

/** Indulás előtti figyelmeztetés; ha van internet, a vonalakat érintő forgalmi változást is jelzi. */
class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    companion object {
        fun schedule(context: Context, r: Reminder) {
            val delay = (r.fireAt - System.currentTimeMillis()).coerceAtLeast(0)
            val req = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("id" to r.id))
                .addTag("reminder")
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("reminder_${r.id}", androidx.work.ExistingWorkPolicy.REPLACE, req)
        }

        fun cancel(context: Context, id: String) = WorkManager.getInstance(context).cancelUniqueWork("reminder_$id")
    }

    override suspend fun doWork(): Result {
        val c = applicationContext.container
        val id = inputData.getString("id") ?: return Result.success()
        val r = c.db.favorites().activeReminders(0).firstOrNull { it.id == id } ?: return Result.success()
        var text = r.text
        val routes = r.routeIds.split(',').filter { it.isNotBlank() }.toSet()
        val alerts = c.realtime.alerts()
        if (alerts is Live.Ok) {
            val hit = alerts.data.filter { a -> a.routeIds.any { it in routes } }
            if (hit.isNotEmpty()) text += "\n⚠ Forgalmi változás: " + hit.first().header.htmlToPlain()
        }
        Notifications.show(applicationContext, Notifications.CH_REMINDER, id.hashCode(), r.title, text, "favorites")
        c.db.favorites().purgeReminders(System.currentTimeMillis() - 3_600_000)
        return Result.success()
    }
}
