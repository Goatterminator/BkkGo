package hu.bkkmenetrend.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Accessible
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Subway
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Tram
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.core.Mode
import hu.bkkmenetrend.core.Route

fun Mode.icon(): ImageVector = when (this) {
    Mode.METRO -> Icons.Filled.Subway
    Mode.TRAM -> Icons.Filled.Tram
    Mode.TROLLEY -> Icons.Outlined.ElectricBolt
    Mode.BUS -> Icons.Filled.DirectionsBus
    Mode.NIGHT_BUS -> Icons.Filled.NightsStay
    Mode.SUBURBAN_RAIL, Mode.RAIL -> Icons.Filled.Train
    Mode.FERRY -> Icons.Filled.DirectionsBoat
    Mode.OTHER -> Icons.Filled.DirectionsBus
}

/** Vonaljelzés a hivatalos vonalszínekkel. */
@Composable
fun LineBadge(route: Route, modifier: Modifier = Modifier, large: Boolean = false) {
    LineBadge(route.shortName, route.color, route.textColor, route.mode, modifier, large)
}

@Composable
fun LineBadge(name: String, color: Int, textColor: Int, mode: Mode, modifier: Modifier = Modifier, large: Boolean = false) {
    val official = hu.bkkmenetrend.ui.theme.LocalAppearance.current.officialLineColors
    val bg = if (official) Color(color) else MaterialTheme.colorScheme.primary
    val fg = if (official) Color(textColor) else MaterialTheme.colorScheme.onPrimary
    Box(
        modifier
            .semantics { contentDescription = "${mode.labelHu} $name" }
            .clip(RoundedCornerShape(if (mode == Mode.METRO) 50 else 7))
            .background(bg)
            .widthIn(min = if (large) 44.dp else 34.dp)
            .padding(horizontal = if (large) 10.dp else 7.dp, vertical = if (large) 5.dp else 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name, color = fg, maxLines = 1,
            style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun ModeIcon(mode: Mode, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, modifier: Modifier = Modifier) {
    Icon(mode.icon(), contentDescription = mode.labelHu, tint = tint, modifier = modifier.size(20.dp))
}

/** Valós idejű adat jelölése: lüktető zöld pont. Csak friss előrejelzésnél használjuk. */
@Composable
fun LiveBadge(modifier: Modifier = Modifier, text: String = "élő") {
    val t = rememberInfiniteTransition(label = "live")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Row(
        modifier.semantics { contentDescription = "Valós idejű adat" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).alpha(a).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
    }
}

/** Menetrendi (nem valós idejű) adat jelölése. */
@Composable
fun ScheduledBadge(modifier: Modifier = Modifier) {
    Row(modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Schedule, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(3.dp))
        Text("menetrend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
fun WheelchairMark(modifier: Modifier = Modifier) {
    Icon(Icons.AutoMirrored.Filled.Accessible, "Akadálymentes", modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
}

@Composable
fun WalkIcon(modifier: Modifier = Modifier) {
    Icon(Icons.AutoMirrored.Filled.DirectionsWalk, "Gyaloglás", modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 22.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        action?.invoke()
    }
}

enum class BannerKind { INFO, WARNING, OFFLINE }

@Composable
fun InfoBanner(
    text: String,
    kind: BannerKind = BannerKind.INFO,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val (bg, fg, icon) = when (kind) {
        BannerKind.INFO -> Triple(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, Icons.Filled.Info)
        BannerKind.WARNING -> Triple(Color(0xFFFFF1D6).let { if (MaterialTheme.colorScheme.background.luminanceIsDark()) Color(0xFF4A3A12) else it },
            if (MaterialTheme.colorScheme.background.luminanceIsDark()) Color(0xFFFFE2A8) else Color(0xFF5A4300), Icons.Filled.Warning)
        BannerKind.OFFLINE -> Triple(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface, Icons.Filled.CloudOff)
    }
    Surface(color = bg, contentColor = fg, shape = MaterialTheme.shapes.medium, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (actionLabel != null && onAction != null) TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

private fun Color.luminanceIsDark() = (0.299 * red + 0.587 * green + 0.114 * blue) < 0.5

/** Kapcsolati és adatfrissességi állapot egy sorban (bárhol megjeleníthető). */
@Composable
fun StatusPill(online: Boolean, dataText: String, warn: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.semantics(mergeDescendants = true) {},
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (online) Icons.Filled.Wifi else Icons.Filled.CloudOff, null, Modifier.size(16.dp),
                tint = if (online) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.width(6.dp))
            Text(if (online) "Online" else "Offline", style = MaterialTheme.typography.labelMedium)
            Text("  ·  ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
            if (warn) {
                Icon(Icons.Filled.Warning, null, Modifier.size(14.dp), tint = Color(0xFFC77700))
                Spacer(Modifier.width(4.dp))
            }
            Text(dataText, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(14.dp)); action() }
    }
}

/** Kártya-szerű, kattintható listaelem nagy érintési felülettel. */
@Composable
fun ListCard(onClick: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(MaterialTheme.shapes.medium)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
    ) { Box(Modifier.padding(if (hu.bkkmenetrend.ui.theme.LocalAppearance.current.compact) 10.dp else 16.dp)) { content() } }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RouteBadges(routes: List<Route>, max: Int = 8, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        routes.take(max).forEach { LineBadge(it) }
        if (routes.size > max) Text("+${routes.size - max}", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
