package hu.bkkmenetrend

import android.app.Application
import androidx.work.Configuration
import hu.bkkmenetrend.work.Notifications
import org.maplibre.android.MapLibre

class BkkApp : Application(), Configuration.Provider {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // A MapLibre natív könyvtár hiánya (pl. tesztkörnyezet) ne akadályozza az indulást.
        runCatching {
            MapLibre.getInstance(this)
            org.maplibre.android.offline.OfflineManager.getInstance(this)
                .setMaximumAmbientCacheSize(200L * 1024 * 1024, null)
        }
        Notifications.createChannels(this)
        container.start()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setMinimumLoggingLevel(android.util.Log.WARN).build()
}
