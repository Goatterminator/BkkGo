package hu.bkkmenetrend.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.core.Mode
import hu.bkkmenetrend.data.Appearance
import hu.bkkmenetrend.data.HomeBlock
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.data.ThemeMode
import hu.bkkmenetrend.ui.components.GroupedCard
import hu.bkkmenetrend.ui.components.Hairline
import hu.bkkmenetrend.ui.components.IosSegmented
import hu.bkkmenetrend.ui.components.LineBadge
import hu.bkkmenetrend.ui.components.LiveBadge
import hu.bkkmenetrend.ui.components.ScheduledBadge
import hu.bkkmenetrend.ui.components.SectionHeader
import hu.bkkmenetrend.ui.components.SwitchRow
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.ui.theme.AccentColors
import hu.bkkmenetrend.ui.theme.LocalDarkTheme
import kotlinx.coroutines.launch

/** Megjelenés személyre szabása élő előnézettel. Minden változás azonnal érvényes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(nav: Nav, settings: Settings) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val ap = settings.appearance
    fun set(block: (Appearance) -> Appearance) = scope.launch { c.settings.update { it.copy(appearance = block(it.appearance)) } }
    val dark = LocalDarkTheme.current

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Megjelenés", onBack = nav::back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // --- Élő előnézet
            SectionHeader("Előnézet")
            GroupedCard {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("20:30 – 20:41", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        Text("11 perc", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        LineBadge("M2", 0xFFE41F18.toInt(), 0xFFFFFFFF.toInt(), Mode.METRO)
                        LineBadge("4-6", 0xFFFFD800.toInt(), 0xFF000000.toInt(), Mode.TRAM)
                        LineBadge("7E", 0xFF009EE3.toInt(), 0xFFFFFFFF.toInt(), Mode.BUS)
                        Spacer(Modifier.width(4.dp))
                        LiveBadge(text = "élő")
                        Spacer(Modifier.width(4.dp))
                        ScheduledBadge()
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Indulj 3 perc múlva · Deák Ferenc tér · átszállás nélkül", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // --- Téma
            SectionHeader("Téma")
            GroupedCard {
                Column(Modifier.padding(16.dp)) {
                    IosSegmented(ThemeMode.entries, settings.theme, { it.label }) { m -> scope.launch { c.settings.update { it.copy(theme = m) } } }
                }
                Hairline()
                SwitchRow("Valódi fekete sötét mód", "OLED kijelzőn takarékosabb, nagyobb kontraszt.", ap.trueBlack,
                    icon = Icons.Filled.DarkMode, iconTint = Color(0xFF5856D6)) { v -> set { it.copy(trueBlack = v) } }
            }

            // --- Kiemelőszín
            SectionHeader("Kiemelőszín")
            GroupedCard {
                FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    AccentColors.forEachIndexed { i, a ->
                        val color = if (dark) a.dark else a.light
                        val sel = ap.accent == i
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.selectable(sel, role = Role.RadioButton) { set { it.copy(accent = i) } }
                                .semantics { contentDescription = "Kiemelőszín: ${a.name}" }) {
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(color)
                                    .then(if (sel) Modifier.border(3.dp, MaterialTheme.colorScheme.surfaceContainerLow, CircleShape) else Modifier),
                                contentAlignment = Alignment.Center,
                            ) { if (sel) Icon(Icons.Filled.Check, null, tint = Color.White) }
                            Text(a.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Hairline()
                SwitchRow("Hivatalos BKK vonalszínek", "Kikapcsolva minden vonaljelzés a kiemelőszínt használja.", ap.officialLineColors,
                    icon = Icons.Filled.Palette, iconTint = Color(0xFFFF9500)) { v -> set { it.copy(officialLineColors = v) } }
            }

            // --- Forma és méret
            SectionHeader("Forma és méret")
            GroupedCard {
                Column(Modifier.padding(16.dp)) {
                    Text("Sarkok", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    IosSegmented(listOf(0, 1, 2), ap.corners, { listOf("Szögletes", "Közepes", "Kerek")[it] }) { v -> set { it.copy(corners = v) } }
                }
                Hairline()
                var scale by remember(ap.textScale) { mutableFloatStateOf(ap.textScale) }
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.FormatSize, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("Betűméret az alkalmazásban", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text("${(scale * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Slider(scale, { scale = it }, valueRange = 0.85f..1.3f, steps = 8,
                        onValueChangeFinished = { set { it.copy(textScale = scale) } },
                        modifier = Modifier.semantics { contentDescription = "Betűméret" })
                    Text("A rendszer betűméret-beállítását is figyelembe vesszük.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Hairline()
                SwitchRow("Kompakt elrendezés", "Több tartalom fér el egy képernyőn.", ap.compact,
                    icon = Icons.Filled.ViewAgenda, iconTint = Color(0xFF8E8E93)) { v -> set { it.copy(compact = v) } }
            }

            // --- Főoldal
            SectionHeader("Főoldal blokkjai")
            GroupedCard {
                HomeBlock.entries.forEachIndexed { i, b ->
                    if (i > 0) Hairline()
                    SwitchRow(b.label, null, ap.shows(b)) { v ->
                        set { it.copy(hiddenHomeBlocks = if (v) it.hiddenHomeBlocks - b.name else it.hiddenHomeBlocks + b.name) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { set { Appearance() } }) { Text("Alapértelmezett megjelenés visszaállítása") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
