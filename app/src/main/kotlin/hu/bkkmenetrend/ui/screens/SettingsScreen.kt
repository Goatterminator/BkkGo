package hu.bkkmenetrend.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.BuildConfig
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.data.ThemeMode
import hu.bkkmenetrend.data.realtime.Live
import hu.bkkmenetrend.ui.components.SectionHeader
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.work.AlertCheckWorker
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(nav: Nav, settings: Settings) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(settings.userApiKey) }
    var showKey by remember { mutableStateOf(false) }
    var test by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Beállítások", onBack = nav::back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader("Megjelenés")
            ThemeMode.entries.forEach { m ->
                Row(
                    Modifier.fillMaxWidth().selectable(settings.theme == m, role = Role.RadioButton) {
                        scope.launch { c.settings.update { it.copy(theme = m) } }
                    }.padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(settings.theme == m, null)
                    Text(m.label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Toggle("3D térképnézet", "Döntött nézet 3D épületekkel. Gyengébb készüléken kikapcsolva gyorsabb.", settings.map3d) { v ->
                scope.launch { c.settings.update { it.copy(map3d = v) } }
            }
            Text("A betűméret a rendszer beállításait követi.", Modifier.padding(horizontal = 20.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionHeader("Akadálymentesség")
            Toggle("Lépcsőmentes útvonalak alapból", "Csak akadálymentesnek jelölt megállók és járművek a tervezésben (ha az adat elérhető).", settings.wheelchair) { v ->
                scope.launch { c.settings.update { it.copy(wheelchair = v) } }
            }

            SectionHeader("Értesítések")
            Toggle("Forgalmi változások a kedvenceimen", "Kb. félóránként ellenőrizzük, ha van internet és API-kulcs.", settings.alertNotifications) { v ->
                scope.launch { c.settings.update { it.copy(alertNotifications = v) }; AlertCheckWorker.schedule(c.context, v) }
            }

            SectionHeader("Valós idejű adatok (BKK FUTÁR)")
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Élő indulásokhoz, járműpozíciókhoz és forgalmi hírekhez saját, ingyenes BKK API-kulcs kell: regisztrálj az opendata.bkk.hu oldalon, majd másold ide a kulcsot. " +
                        "A kulcs csak ezen a telefonon tárolódik.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (BuildConfig.BKK_API_KEY.isNotBlank()) Text("Az alkalmazás tartalmaz build-időben megadott kulcsot; az itt megadott kulcs felülírja.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    key, { key = it; test = null }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("BKK API-kulcs") },
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (showKey) "Kulcs elrejtése" else "Kulcs megjelenítése")
                        }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = {
                        scope.launch {
                            c.settings.update { it.copy(userApiKey = key) }
                            test = "Ellenőrzés…"
                            test = when (val r = c.realtime.alerts(force = true)) {
                                is Live.Ok -> "✓ A kulcs működik (${r.data.size} forgalmi hír)."
                                Live.NoKey -> "Nincs megadva kulcs."
                                Live.Offline -> "Mentve. Ellenőrzéshez internet kell."
                                is Live.Error -> "Hiba: ${r.message}"
                            }
                        }
                    }) { Text("Mentés és ellenőrzés") }
                    if (settings.userApiKey.isNotBlank()) TextButton(onClick = { key = ""; scope.launch { c.settings.update { it.copy(userApiKey = "") } } }) { Text("Törlés") }
                }
                test?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }

            SectionHeader("Adatok")
            NavRow("Offline csomag", "Menetrend frissítése, térképi adatok") { nav.to(Dest.OFFLINE) }
            NavRow("Adatforrások és licencek", "BKK, OpenStreetMap, OpenFreeMap, MapLibre") { nav.to(Dest.ABOUT) }
            NavRow("Bemutató újra", "Az első indításkori útmutató") {
                scope.launch { c.settings.update { it.copy(onboardingDone = false) } }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun NavRow(title: String, sub: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) }, supportingContent = { Text(sub) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.ArrowForward, null) },
        modifier = Modifier.clickableItem(onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
    )
}
