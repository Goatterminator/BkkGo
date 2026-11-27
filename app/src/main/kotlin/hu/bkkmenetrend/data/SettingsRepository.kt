package hu.bkkmenetrend.data

import android.app.ActivityManager
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import hu.bkkmenetrend.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) { SYSTEM("Rendszer szerint"), LIGHT("Világos"), DARK("Sötét") }

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val map3d: Boolean = false,
    val userApiKey: String = "",
    val onboardingDone: Boolean = false,
    val wheelchair: Boolean = false,
    val reminderMinutes: Int = 5,
    val alertNotifications: Boolean = true,
    val wifiOnly: Boolean = true,
    val includeShapes: Boolean = true,
    val autoUpdate: Boolean = true,
    val offlineMapPath: String = "",
    val lastAlertCheck: Long = 0,
) {
    /** A felhasználó által megadott kulcs elsőbbséget élvez a build-időben megadottal szemben. */
    val apiKey: String get() = userApiKey.ifBlank { BuildConfig.BKK_API_KEY }
    val hasApiKey: Boolean get() = apiKey.isNotBlank()
}

private val Context.dataStore by preferencesDataStore("settings")

class SettingsRepository(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val map3d = booleanPreferencesKey("map3d")
        val apiKey = stringPreferencesKey("bkk_api_key")
        val onboarding = booleanPreferencesKey("onboarding_done")
        val wheelchair = booleanPreferencesKey("wheelchair")
        val reminder = intPreferencesKey("reminder_minutes")
        val alerts = booleanPreferencesKey("alert_notifications")
        val wifiOnly = booleanPreferencesKey("wifi_only")
        val shapes = booleanPreferencesKey("include_shapes")
        val auto = booleanPreferencesKey("auto_update")
        val mapPath = stringPreferencesKey("offline_map_path")
        val lastAlertCheck = longPreferencesKey("last_alert_check")
        val seenAlerts = stringSetPreferencesKey("seen_alerts")
    }

    /** Gyengébb készüléken alapból kikapcsolt 3D. */
    private val default3d: Boolean = !(context.getSystemService(ActivityManager::class.java)?.isLowRamDevice ?: true)

    val flow: Flow<Settings> = context.dataStore.data.map { p -> p.toSettings() }

    private fun Preferences.toSettings() = Settings(
        theme = runCatching { ThemeMode.valueOf(this[K.theme] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
        map3d = this[K.map3d] ?: default3d,
        userApiKey = this[K.apiKey] ?: "",
        onboardingDone = this[K.onboarding] ?: false,
        wheelchair = this[K.wheelchair] ?: false,
        reminderMinutes = this[K.reminder] ?: 5,
        alertNotifications = this[K.alerts] ?: true,
        wifiOnly = this[K.wifiOnly] ?: true,
        includeShapes = this[K.shapes] ?: true,
        autoUpdate = this[K.auto] ?: true,
        offlineMapPath = this[K.mapPath] ?: "",
        lastAlertCheck = this[K.lastAlertCheck] ?: 0,
    )

    suspend fun get(): Settings = flow.first()

    suspend fun update(block: (Settings) -> Settings) {
        context.dataStore.edit { p ->
            val n = block(p.toSettings())
            p[K.theme] = n.theme.name
            p[K.map3d] = n.map3d
            p[K.apiKey] = n.userApiKey.trim()
            p[K.onboarding] = n.onboardingDone
            p[K.wheelchair] = n.wheelchair
            p[K.reminder] = n.reminderMinutes
            p[K.alerts] = n.alertNotifications
            p[K.wifiOnly] = n.wifiOnly
            p[K.shapes] = n.includeShapes
            p[K.auto] = n.autoUpdate
            p[K.mapPath] = n.offlineMapPath
            p[K.lastAlertCheck] = n.lastAlertCheck
        }
    }

    suspend fun seenAlerts(): Set<String> = context.dataStore.data.first()[K.seenAlerts] ?: emptySet()
    suspend fun setSeenAlerts(ids: Set<String>) { context.dataStore.edit { it[K.seenAlerts] = ids.take(500).toSet() } }
}
