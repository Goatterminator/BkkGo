package hu.bkkmenetrend

import android.content.Context
import hu.bkkmenetrend.data.ConnectivityMonitor
import hu.bkkmenetrend.data.FavoritesRepository
import hu.bkkmenetrend.data.SettingsRepository
import hu.bkkmenetrend.data.TimetableRepository
import hu.bkkmenetrend.data.db.AppDatabase
import hu.bkkmenetrend.data.realtime.RealtimeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** Egyszerű, kézi függőségkezelés: az alkalmazás összes megosztott szolgáltatása. */
class AppContainer(val context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .cache(Cache(File(context.cacheDir, "http"), 10L * 1024 * 1024))
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", "BKKMenetrend-Android/${BuildConfig.VERSION_NAME}").build())
        }
        .build()

    val settings = SettingsRepository(context)
    val connectivity = ConnectivityMonitor(context)
    val db = AppDatabase.create(context)
    val favorites = FavoritesRepository(db)
    val games = hu.bkkmenetrend.data.GameRepository(db)
    val timetable = TimetableRepository(context, appScope)
    val realtime = RealtimeRepository(http, settings, connectivity, timetable)

    fun start() {
        connectivity.start()
        timetable.load()
    }
}

val Context.container: AppContainer get() = (applicationContext as BkkApp).container
