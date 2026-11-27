package hu.bkkmenetrend.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import hu.bkkmenetrend.data.DataOrigin
import hu.bkkmenetrend.data.Freshness
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.data.freshness
import hu.bkkmenetrend.ui.components.BannerKind
import hu.bkkmenetrend.ui.components.InfoBanner
import hu.bkkmenetrend.ui.components.SectionHeader
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.util.Fmt
import hu.bkkmenetrend.work.OfflinePackageWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun OfflineScreen(nav: Nav, settings: Settings) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val net by netState()
    val works by WorkManager.getInstance(c.context).getWorkInfosForUniqueWorkFlow(OfflinePackageWorker.UNIQUE)
        .collectAsStateWithLifecycle(emptyList())
    val work = works.firstOrNull()
    var mapMsg by remember { mutableStateOf<String?>(null) }

    val importMap = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            mapMsg = "Importálás…"
            val target = File(c.context.filesDir, "maps/offline.mbtiles")
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    target.parentFile?.mkdirs()
                    c.context.contentResolver.openInputStream(uri)!!.use { i -> target.outputStream().use { i.copyTo(it) } }
                    // SQLite fejléc ellenőrzése (MBTiles = SQLite adatbázis)
                    target.inputStream().use { String(it.readNBytes(15)) } == "SQLite format 3"
                }.getOrDefault(false)
            }
            if (ok) { c.settings.update { it.copy(offlineMapPath = target.absolutePath) }; mapMsg = "Offline térkép beállítva (${target.length() / 1_000_000} MB)." }
            else { target.delete(); mapMsg = "A fájl nem érvényes MBTiles térkép." }
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Offline csomag", onBack = nav::back)
        WithTimetable { tt ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                // --- Jelenlegi adatok
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val fr = tt.freshness()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (fr == Freshness.FRESH || fr == Freshness.AGING) Icons.Filled.CheckCircle else Icons.Filled.Warning, null,
                                tint = if (fr == Freshness.FRESH || fr == Freshness.AGING) MaterialTheme.colorScheme.tertiary else Color(0xFFC77700))
                            Spacer(Modifier.width(8.dp))
                            Text(when (fr) {
                                Freshness.FRESH -> "Az offline menetrend naprakész"
                                Freshness.AGING -> "Az offline menetrend használható"
                                Freshness.STALE -> "Frissítés javasolt"
                                Freshness.EXPIRED -> "Az offline menetrend lejárt"
                            }, style = MaterialTheme.typography.titleMedium)
                        }
                        Info("Forrás", if (tt.origin == DataOrigin.BUNDLED) "Alkalmazásba épített adat" else "Letöltött offline csomag")
                        Info("Utolsó frissítés", "${Fmt.dateTime(tt.meta.compiledAtMillis)} (${Fmt.ago(tt.meta.compiledAtMillis)})")
                        Info("Érvényesség", "${Fmt.date(tt.meta.startDay)} – ${Fmt.date(tt.meta.endDay)}")
                        Info("Menetrendverzió", tt.meta.feedVersion)
                        Info("Tartalom", "${tt.index.groups.size} megálló, ${tt.index.tt.routes.size} vonal, ${tt.index.tt.patterns.sumOf { it.tripCount }} járat")
                        Info("Kapcsolat", if (net.online) (if (net.unmetered) "Online (Wi-Fi)" else "Online (mobilnet)") else "Offline")
                    }
                }
                tt.warningText()?.let { InfoBanner(it, BannerKind.WARNING, Modifier.padding(horizontal = 16.dp)) }

                // --- Letöltés
                SectionHeader("Offline csomag letöltése")
                Toggle("Menetrendek, megállók, járatok", "Kötelező — ebből működik a tervezés és az indulási lista.", true, enabled = false) {}
                Toggle("Útvonal-geometriák", "A vonalak pontos rajza a térképen (kb. +0,5 MB).", settings.includeShapes) { v ->
                    scope.launch { c.settings.update { it.copy(includeShapes = v) } }
                }
                Toggle("Csak Wi-Fi-n", "A letöltés kb. 70 MB; mobilneten nem indul, amíg ez be van kapcsolva.", settings.wifiOnly) { v ->
                    scope.launch { c.settings.update { it.copy(wifiOnly = v) } }
                }
                Toggle("Automatikus heti frissítés", "Wi-Fi-n, töltés közben, a háttérben.", settings.autoUpdate) { v ->
                    scope.launch { c.settings.update { it.copy(autoUpdate = v) }; OfflinePackageWorker.scheduleAuto(c.context, v, settings.includeShapes) }
                }
                Column(Modifier.padding(16.dp)) {
                    val running = work?.state == WorkInfo.State.RUNNING
                    val enqueued = work?.state == WorkInfo.State.ENQUEUED || work?.state == WorkInfo.State.BLOCKED
                    when {
                        running -> {
                            val stage = work!!.progress.getString(OfflinePackageWorker.KEY_STAGE) ?: "Előkészítés…"
                            val f = work.progress.getFloat(OfflinePackageWorker.KEY_FRACTION, 0f)
                            Text(stage, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(progress = { f }, modifier = Modifier.fillMaxWidth())
                            TextButton(onClick = { OfflinePackageWorker.cancel(c.context) }) { Text("Megszakítás") }
                        }
                        enqueued -> {
                            Text(if (settings.wifiOnly && !net.unmetered) "Várakozás Wi-Fi kapcsolatra… A letöltés automatikusan elindul."
                                else "A letöltés hamarosan indul…", style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { OfflinePackageWorker.cancel(c.context) }) { Text("Mégse") }
                        }
                        else -> {
                            when (work?.state) {
                                WorkInfo.State.SUCCEEDED -> InfoBanner("A csomag frissítve. Az új menetrend betöltve.", BannerKind.INFO)
                                WorkInfo.State.FAILED -> InfoBanner("A frissítés nem sikerült: ${work.outputData.getString(OfflinePackageWorker.KEY_ERROR) ?: "ismeretlen hiba"}. A korábbi adatok megmaradtak.", BannerKind.WARNING)
                                else -> {}
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { OfflinePackageWorker.enqueue(c.context, settings.wifiOnly, settings.includeShapes) },
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                            ) {
                                Icon(Icons.Filled.CloudDownload, null); Spacer(Modifier.width(8.dp)); Text("Offline csomag letöltése")
                            }
                            Text("Forrás: ${hu.bkkmenetrend.BuildConfig.GTFS_URL.substringBefore("/api")} (BKK GTFS). A feldolgozás a telefonon történik, 1–3 percig tarthat.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                    if (tt.origin == DataOrigin.DOWNLOADED) {
                        TextButton(onClick = { c.timetable.resetToBundled() }) { Text("Visszaállítás a beépített adatokra") }
                    }
                }

                // --- Térkép
                SectionHeader("Térképi adatok")
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoBanner(
                        "Az alaptérkép (OpenFreeMap, OpenStreetMap-adatok) a megnézett területeket automatikusan a telefonon tárolja (legfeljebb 200 MB). " +
                            "A szolgáltatás tömeges előre letöltésre nem ad lehetőséget, ezért ezt az app nem ígéri. " +
                            "Internet nélkül a megállók és vonalak a térképen ilyenkor is megjelennek, alaptérkép nélkül.",
                        BannerKind.INFO,
                    )
                    Text("Teljes offline alaptérképhez importálhatsz saját vektoros MBTiles fájlt (OpenMapTiles séma, pl. Planetiler-rel készített Budapest-kivágat).",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { importMap.launch(arrayOf("*/*")) }) {
                            Icon(Icons.Filled.Map, null); Spacer(Modifier.width(6.dp)); Text("Térképfájl importálása")
                        }
                        if (settings.offlineMapPath.isNotBlank()) TextButton(onClick = {
                            scope.launch { File(settings.offlineMapPath).delete(); c.settings.update { it.copy(offlineMapPath = "") }; mapMsg = "Offline térkép eltávolítva." }
                        }) { Text("Eltávolítás") }
                    }
                    (mapMsg ?: settings.offlineMapPath.takeIf { it.isNotBlank() }?.let { "Használatban: saját offline térképfájl (kísérleti)." })?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun Info(label: String, value: String) {
    Row {
        Text(label, Modifier.width(130.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun Toggle(title: String, text: String?, checked: Boolean, enabled: Boolean = true, checkbox: Boolean = false, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = if (checkbox) Role.Checkbox else Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (text != null) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        if (checkbox) Checkbox(checked, null, enabled = enabled) else hu.bkkmenetrend.ui.components.IosSwitch(checked, enabled)
    }
}
