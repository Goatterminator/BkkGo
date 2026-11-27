package hu.bkkmenetrend.ui.screens.games

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.bkkmenetrend.data.Achievement
import hu.bkkmenetrend.data.Games
import hu.bkkmenetrend.data.TimetableState
import hu.bkkmenetrend.ui.components.IconTile
import hu.bkkmenetrend.ui.components.SectionHeader
import hu.bkkmenetrend.ui.nav.Dest
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.ui.screens.AppTopBar
import hu.bkkmenetrend.ui.screens.appContainer
import hu.bkkmenetrend.ui.screens.nowTicker
import hu.bkkmenetrend.ui.screens.timetableState

/** Játékok: rövid, offline játékok várakozás közben + Megállógyűjtő. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GamesHubScreen(nav: Nav) {
    val c = appContainer()
    val stats by c.games.stats.collectAsStateWithLifecycle(emptyList())
    val collected by c.games.collected.collectAsStateWithLifecycle(emptyList())
    val tt = timetableState().value as? TimetableState.Ready
    val achievements = remember(collected, stats, tt) { c.games.achievements(tt?.index, collected, stats) }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("Játék", subtitle = "Várakozás közben, internet nélkül is", large = true)
        WaitingBanner()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(8.dp))
            GameCard(Icons.Filled.DirectionsBus, Color(0xFFFF3B30), "Éjszakai járat · 3D",
                "Száguldj busszal, villamossal vagy trolival a városban: kerüld az autókat, gyűjts jegyeket, és vedd fel az utasokat a megállókban.",
                stats.firstOrNull { it.game == Games.RUNNER }?.let { "Rekord: ${it.best} pont · ${it.plays} járat" }) { nav.to(Dest.GAME_RUNNER) }
            GameCard(Icons.Filled.Quiz, Color(0xFF5856D6), "Vonalkvíz",
                "10 kérdés a valódi BKK menetrendből: vonalak, végállomások, megállók.",
                stats.firstOrNull { it.game == Games.QUIZ }?.let { "Legjobb: ${it.best}/10 · ${it.plays} kvíz" }) { nav.to(Dest.GAME_QUIZ) }
            GameCard(Icons.Filled.Verified, Color(0xFFFF9500), "Megállógyűjtő",
                "Pecsételd be a megállókat, ahol jártál, és teljesíts vonalakat. A gyűjtés GPS-szel, offline is működik.",
                "${collected.size} megálló begyűjtve") { nav.to(Dest.COLLECTION) }

            SectionHeader("Kitüntetések · ${achievements.count { it.unlocked }}/${achievements.size}")
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 3) {
                achievements.forEach { a -> AchievementTile(a, Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun GameCard(icon: ImageVector, tint: Color, title: String, text: String, stat: String?, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, tint, 48.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (stat != null) Text(stat, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
fun AchievementTile(a: Achievement, modifier: Modifier = Modifier) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                .background(if (a.unlocked) Color(0xFFFFB300) else MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center) {
                Icon(if (a.unlocked) Icons.Filled.EmojiEvents else Icons.Filled.Lock, null,
                    tint = if (a.unlocked) Color.White else MaterialTheme.colorScheme.outline, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(a.title, style = MaterialTheme.typography.labelMedium, maxLines = 2,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text(if (a.unlocked) "Megszerezve" else if (a.progress > 0f) "${(a.progress * 100).toInt()}%" else a.text,
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/**
 * Visszaszámlálás a várt járat indulásáig. 1 perccel indulás előtt rezgéssel figyelmeztet.
 * Csak akkor látszik, ha a megálló/útvonal oldaláról indítottad a játékot.
 */
@Composable
fun WaitingBanner() {
    val c = appContainer()
    val w by c.games.waiting.collectAsStateWithLifecycle()
    val target = w ?: return
    val now = nowTicker(1_000)
    val left = target.epochSec - now
    val haptic = LocalHapticFeedback.current
    var warned by remember(target) { mutableStateOf(false) }
    LaunchedEffect(left <= 60) {
        if (left in 1..60 && !warned) { warned = true; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
    if (left < -120) { LaunchedEffect(Unit) { c.games.waiting.value = null }; return }
    val urgent = left <= 60
    Surface(
        color = if (urgent) Color(0xFFFF9500) else MaterialTheme.colorScheme.primaryContainer,
        contentColor = if (urgent) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Timer, null)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(target.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                Text(
                    when {
                        left <= 0 -> "Indul! Siess a megállóba."
                        urgent -> "Indulj a megállóhoz! ${left} mp"
                        else -> "Indulásig: ${left / 60}:${"%02d".format(left % 60)}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            IconButton(onClick = { c.games.waiting.value = null }) { Icon(Icons.Filled.Close, "Visszaszámlálás bezárása") }
        }
    }
}
