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
import hu.bkkmenetrend.ui.components.GroupedCard
import hu.bkkmenetrend.ui.components.GroupedRow
import hu.bkkmenetrend.ui.components.Hairline
import hu.bkkmenetrend.ui.components.PrimaryButton
import hu.bkkmenetrend.ui.components.SwitchRow
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.automirrored.filled.Accessible
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.ViewInAr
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
            GroupedCard {
                GroupedRow("Megjelenés és színek", "Téma, kiemelőszín, betűméret, főoldal", Icons.Filled.Palette, Color(0xFFFF2D55),
                    onClick = { nav.to(Dest.APPEARANCE) }, trailing = { Chevron() })
                Hairline(62.dp)
                SwitchRow("3D térképnézet", "Döntött nézet 3D épületekkel; gyengébb készüléken kikapcsolva gyorsabb.", settings.map3d,
                    icon = Icons.Filled.ViewInAr, iconTint = Color(0xFF5856D6)) { v -> scope.launch { c.settings.update { it.copy(map3d = v) } } }
            }

            SectionHeader("Járművek a térképen")
            GroupedCard {
                SwitchRow("Becsült járműpozíciók",
                    "Ha nincs élő adat (nincs API-kulcs vagy internet), a járművek helyzetét a menetrendből számoljuk, és folyamatosan mozognak a térképen — 3D-ben is. Mindig „becslés”-ként jelöljük.",
                    settings.estimatedVehicles, icon = Icons.Filled.Route, iconTint = Color(0xFF34C759)) { v ->
                    scope.launch { c.settings.update { it.copy(estimatedVehicles = v) } }
                }
            }

            SectionHeader("Utazás")
            GroupedCard {
                SwitchRow("Lépcsőmentes útvonalak alapból", "Csak akadálymentesnek jelölt megállók és járművek (ha az adat elérhető).", settings.wheelchair,
                    icon = Icons.AutoMirrored.Filled.Accessible, iconTint = Color(0xFF007AFF)) { v -> scope.launch { c.settings.update { it.copy(wheelchair = v) } } }
                Hairline(62.dp)
                SwitchRow("Forgalmi változások értesítése", "Kedvenc vonalaidat és megállóidat kb. félóránként figyeljük, ha van internet.", settings.alertNotifications,
                    icon = Icons.Filled.Notifications, iconTint = Color(0xFFFF3B30)) { v ->
                    scope.launch { c.settings.update { it.copy(alertNotifications = v) }; AlertCheckWorker.schedule(c.context, v) }
                }
            }

            SectionHeader("Valós idejű adatok")
            GroupedCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Élő indulásokhoz, járműpozíciókhoz és forgalmi hírekhez saját, ingyenes BKK API-kulcs kell (opendata.bkk.hu). A kulcs csak ezen a telefonon tárolódik.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (BuildConfig.BKK_API_KEY.isNotBlank()) Text("Az alkalmazás tartalmaz build-időben megadott kulcsot; az itt megadott felülírja.",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        key, { key = it; test = null }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("BKK API-kulcs") }, shape = MaterialTheme.shapes.small,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (showKey) "Kulcs elrejtése" else "Kulcs megjelenítése")
                            }
                        },
                    )
                    PrimaryButton("Mentés és ellenőrzés", onClick = {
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
                    })
                    if (settings.userApiKey.isNotBlank()) TextButton(onClick = { key = ""; scope.launch { c.settings.update { it.copy(userApiKey = "") } } }) { Text("Kulcs törlése") }
                    test?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }

            SectionHeader("Adatok")
            GroupedCard {
                GroupedRow("Offline csomag", "Menetrend frissítése, térképi adatok", Icons.Filled.CloudDownload, Color(0xFF5AC8FA),
                    onClick = { nav.to(Dest.OFFLINE) }, trailing = { Chevron() })
                Hairline(62.dp)
                GroupedRow("Adatforrások és licencek", "BKK, OpenStreetMap, OpenFreeMap, MapLibre", Icons.Filled.Info, Color(0xFF8E8E93),
                    onClick = { nav.to(Dest.ABOUT) }, trailing = { Chevron() })
                Hairline(62.dp)
                GroupedRow("Bemutató újra", "Az első indításkori útmutató", Icons.Filled.School, Color(0xFF34C759),
                    onClick = { scope.launch { c.settings.update { it.copy(onboardingDone = false) } } }, trailing = { Chevron() })
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun Chevron() = Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
