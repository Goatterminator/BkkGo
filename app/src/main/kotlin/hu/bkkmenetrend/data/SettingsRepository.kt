package hu.bkkmenetrend.data

import android.app.ActivityManager
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import hu.bkkmenetrend.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Személyre szabható megjelenés. */
data class Appearance(
    /** Kiemelőszín azonosítója (lásd AccentColors). */
    val accent: Int = DEFAULT_ACCENT,
    /** Sötét módban valódi fekete háttér (OLED). */
    val trueBlack: Boolean = true,
    /** Sarkok: 0 = szögletesebb, 1 = közepes, 2 = kerek. */
    val corners: Int = 1,
    /** Alkalmazáson belüli betűméret-szorzó (a rendszerbeállításon felül). */
    val textScale: Float = 1f,
    val compact: Boolean = false,
    /** Hivatalos BKK vonalszínek, vagy egységes kiemelőszín. */
    val officialLineColors: Boolean = true,
    /** Elrejtett főoldali blokkok. */
    val hiddenHomeBlocks: Set<String> = emptySet(),
) {
    fun shows(block: HomeBlock) = block.name !in hiddenHomeBlocks
    companion object { const val DEFAULT_ACCENT = 0 }
}

enum class HomeBlock(val label: String) {
    QUICK("Gyorsgombok"), JOURNEYS("Gyakori útvonalak"), STOPS("Kedvenc megállók"), STATUS("Kapcsolat és adatállapot"), OFFLINE("Offline csomag kártya")
}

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
    /** Menetrend alapján becsült járműpozíciók, ha nincs élő adat (offline / kulcs nélkül). */
    val estimatedVehicles: Boolean = true,
    val offlineMapPath: String = "",
    val lastAlertCheck: Long = 0,
    val appearance: Appearance = Appearance(),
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
        val est = booleanPreferencesKey("estimated_vehicles")
        val mapPath = stringPreferencesKey("offline_map_path")
        val lastAlertCheck = longPreferencesKey("last_alert_check")
        val seenAlerts = stringSetPreferencesKey("seen_alerts")
        val accent = intPreferencesKey("ap_accent")
        val trueBlack = booleanPreferencesKey("ap_true_black")
        val corners = intPreferencesKey("ap_corners")
        val textScale = floatPreferencesKey("ap_text_scale")
        val compact = booleanPreferencesKey("ap_compact")
        val officialColors = booleanPreferencesKey("ap_official_colors")
        val hiddenHome = stringSetPreferencesKey("ap_hidden_home")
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
        estimatedVehicles = this[K.est] ?: true,
        offlineMapPath = this[K.mapPath] ?: "",
        lastAlertCheck = this[K.lastAlertCheck] ?: 0,
        appearance = Appearance(
            accent = this[K.accent] ?: Appearance.DEFAULT_ACCENT,
            trueBlack = this[K.trueBlack] ?: true,
            corners = this[K.corners] ?: 1,
            textScale = this[K.textScale] ?: 1f,
            compact = this[K.compact] ?: false,
            officialLineColors = this[K.officialColors] ?: true,
            hiddenHomeBlocks = this[K.hiddenHome] ?: emptySet(),
        ),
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
            p[K.est] = n.estimatedVehicles
            p[K.mapPath] = n.offlineMapPath
            p[K.lastAlertCheck] = n.lastAlertCheck
            p[K.accent] = n.appearance.accent
            p[K.trueBlack] = n.appearance.trueBlack
            p[K.corners] = n.appearance.corners
            p[K.textScale] = n.appearance.textScale
            p[K.compact] = n.appearance.compact
            p[K.officialColors] = n.appearance.officialLineColors
            p[K.hiddenHome] = n.appearance.hiddenHomeBlocks
        }
    }

    suspend fun seenAlerts(): Set<String> = context.dataStore.data.first()[K.seenAlerts] ?: emptySet()
    suspend fun setSeenAlerts(ids: Set<String>) { context.dataStore.edit { it[K.seenAlerts] = ids.take(500).toSet() } }
}
