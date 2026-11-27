package hu.bkkmenetrend.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.data.TimetableState
import hu.bkkmenetrend.util.Fmt
import kotlinx.coroutines.launch

/** Első indítás: rövid bemutató, offline adatok magyarázata és engedélyek kérése. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    var page by remember { mutableIntStateOf(0) }
    val st by timetableState()
    var locGranted by remember { mutableStateOf(hu.bkkmenetrend.util.LocationHelper.hasPermission(c.context)) }
    var notifAsked by remember { mutableStateOf(false) }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> locGranted = r.values.any { it } }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifAsked = true }

    fun finish() = scope.launch {
        c.settings.update { it.copy(onboardingDone = true) }
        hu.bkkmenetrend.work.AlertCheckWorker.schedule(c.context, true)
        hu.bkkmenetrend.work.OfflinePackageWorker.scheduleAuto(c.context, true, true)
        // A navigáció csak a fő szálon történhet (a DataStore más szálon térhet vissza).
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { onDone() }
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (page < 2) TextButton(onClick = { finish() }) { Text("Kihagyás") }
        }
        AnimatedContent(page, Modifier.weight(1f), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "onb") { p ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                when (p) {
                    0 -> {
                        Hero(Icons.Filled.Directions)
                        Title("Üdv a BKK Menetrendben!")
                        Body("Tervezd meg az utad Budapesten metróval, villamossal, busszal, trolival, HÉV-vel és éjszakai járatokkal.")
                        Feature(Icons.Filled.Directions, "Útvonaltervezés", "Indulási vagy érkezési időre, átszállásokkal és gyaloglással.")
                        Feature(Icons.Filled.Star, "Kedvencek", "Megállók, vonalak és gyakori útvonalak egy érintésre.")
                        Feature(Icons.Filled.Sensors, "Élő adatok", "Valós idejű indulások és járműpozíciók, ha van internet — mindig jelölve.")
                    }
                    1 -> {
                        Hero(Icons.Filled.CloudOff)
                        Title("Internet nélkül is működik")
                        Body("A teljes BKK menetrend már a telefonodon van, így megállók, indulások, útvonaltervezés és kedvencek offline is elérhetők.")
                        val ready = st as? TimetableState.Ready
                        if (ready != null) Body("Jelenlegi adatok: ${Fmt.date(ready.meta.startDay)} – ${Fmt.date(ready.meta.endDay)} (forrás: BKK GTFS).")
                        Body("Az adatokat a „Offline csomag” menüben Wi-Fi-n frissítheted; hetente automatikusan is frissülnek töltés közben.")
                        Body("Élő járműadatok és forgalmi hírek csak internetkapcsolattal jelennek meg.")
                    }
                    else -> {
                        Hero(Icons.Filled.MyLocation)
                        Title("Két engedély a kényelemért")
                        Body("Mindkettő opcionális, később is megadható.")
                        Spacer(Modifier.height(12.dp))
                        PermissionRow(Icons.Filled.MyLocation, "Helymeghatározás", "Közeli megállókhoz és „Jelenlegi helyzet” indulási ponthoz.",
                            done = locGranted) {
                            locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                        if (Build.VERSION.SDK_INT >= 33) {
                            PermissionRow(Icons.Filled.Notifications, "Értesítések", "Indulás előtti emlékeztetőkhöz és forgalmi változásokhoz.",
                                done = notifAsked) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i ->
                    Box(Modifier.size(if (i == page) 10.dp else 8.dp).clip(CircleShape)
                        .background(if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
                }
            }
            Button(onClick = { if (page < 2) page++ else finish() }, modifier = Modifier.height(52.dp)) {
                Text(if (page < 2) "Tovább" else "Kezdés")
            }
        }
    }
}

@Composable private fun Hero(icon: ImageVector) {
    Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
    Spacer(Modifier.height(20.dp))
}

@Composable private fun Title(t: String) {
    Text(t, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
    Spacer(Modifier.height(12.dp))
}

@Composable private fun Body(t: String) {
    Text(t, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
}

@Composable private fun Feature(icon: ImageVector, title: String, text: String) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun PermissionRow(icon: ImageVector, title: String, text: String, done: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = onClick, enabled = !done) { Text(if (done) "Kész" else "Engedélyezés") }
    }
}
