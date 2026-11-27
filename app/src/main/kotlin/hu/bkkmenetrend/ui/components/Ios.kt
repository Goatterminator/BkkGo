package hu.bkkmenetrend.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.ui.theme.LocalDarkTheme

/** Vékony, iOS-szerű elválasztó vonal. */
@Composable
fun Hairline(startInset: Dp = 16.dp) {
    HorizontalDivider(Modifier.padding(start = startInset), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * Felső sáv iOS-stílusban: balra „‹ Vissza” a kiemelőszínnel, középen a cím.
 * Fő (fül) képernyőkön nagy, balra zárt címet mutat.
 */
@Composable
fun IosTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    large: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.statusBars)) {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            if (onBack != null) {
                Row(
                    Modifier.align(Alignment.CenterStart).clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onBack)
                        .semantics(mergeDescendants = true) { contentDescription = "Vissza" }
                        .padding(start = 8.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBackIos, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Vissza", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (!large) {
                Column(Modifier.align(Alignment.Center).padding(horizontal = 104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        if (large) {
            Text(title, style = MaterialTheme.typography.headlineLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 2.dp).semantics { heading() })
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp))
        }
    }
}

/** Csoportosított (inset grouped) kártya, mint az iOS Beállítások listái. */
@Composable
fun GroupedCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) { Column(content = content) }
}

/** Egy sor a csoportosított kártyában: bal ikon színes négyzetben, cím, alcím, jobb oldali tartalom. */
@Composable
fun GroupedRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val compact = hu.bkkmenetrend.ui.theme.LocalAppearance.current.compact
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (compact) 44.dp else 52.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = if (compact) 6.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(iconTint), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(18.dp), tint = Color.White)
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) { Spacer(Modifier.width(10.dp)); trailing() }
    }
}

/** iOS-szerű kapcsoló (zöld, ha be van kapcsolva). */
@Composable
fun IosSwitch(checked: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val dark = LocalDarkTheme.current
    val track by animateColorAsState(
        if (checked) (if (dark) Color(0xFF30D158) else Color(0xFF34C759)) else MaterialTheme.colorScheme.surfaceContainerHighest,
        label = "track",
    )
    val x by animateDpAsState(if (checked) 22.dp else 2.dp, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "x")
    Box(modifier.size(51.dp, 31.dp).clip(CircleShape).background(track.copy(alpha = if (enabled) 1f else 0.4f))) {
        Box(Modifier.offset(x = x, y = 2.dp).size(27.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White))
    }
}

/** Sor kapcsolóval; az egész sor érinthető (nagy érintési felület). */
@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, icon: ImageVector? = null,
              iconTint: Color = MaterialTheme.colorScheme.primary, onChange: (Boolean) -> Unit) {
    Box(Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)) {
        GroupedRow(title, subtitle, icon, iconTint, trailing = { IosSwitch(checked, enabled) })
    }
}

/** iOS szegmensválasztó: szürke sín, csúszó fehér kijelölés. */
@Composable
fun <T> IosSegmented(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val dark = LocalDarkTheme.current
    BoxWithConstraints(
        modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(9.dp))
            .background(if (dark) Color(0xFF2C2C2E) else Color(0xFFE6E6EB)).padding(2.dp),
    ) {
        val w = maxWidth / options.size
        val idx = options.indexOf(selected).coerceAtLeast(0)
        val x by animateDpAsState(w * idx, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium), label = "seg")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().shadow(1.5.dp, RoundedCornerShape(7.dp))
            .clip(RoundedCornerShape(7.dp)).background(if (dark) Color(0xFF636366) else Color.White))
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEach { o ->
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(o == selected, role = Role.Tab, interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(o) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label(o), style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (o == selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal))
                }
            }
        }
    }
}

/** Lekerekített, szürke keresőmező (iOS search bar). Ha `onClick` adott, csak gombként viselkedik. */
@Composable
fun IosSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onClick: (() -> Unit)? = null,
) {
    val dark = LocalDarkTheme.current
    val bg = if (dark) Color(0xFF1C1C1E) else Color(0xFFE6E6EB)
    Row(
        modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(bg)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = placeholder } else Modifier)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(8.dp))
        if (onClick != null) {
            Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.outline, modifier = Modifier.weight(1f))
        } else {
            Box(Modifier.weight(1f).padding(vertical = 11.dp)) {
                if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.outline, maxLines = 1)
                BasicTextField(
                    value, onValueChange, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = placeholder }
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
                )
            }
            if (value.isNotEmpty()) Icon(Icons.Filled.Cancel, "Törlés", Modifier.size(20.dp).clip(CircleShape).clickable { onValueChange("") },
                tint = MaterialTheme.colorScheme.outline)
        }
    }
}

/** Alsó fülsáv iOS-stílusban: áttetsző háttér, vékony felső vonal, kiemelőszínű aktív ikon. */
@Composable
fun IosTabBar(items: List<Triple<String, ImageVector, ImageVector>>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f))) {
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).height(56.dp),
            horizontalArrangement = Arrangement.SpaceAround) {
            items.forEachIndexed { i, (label, icon, selIcon) ->
                val sel = i == selectedIndex
                val color by animateColorAsState(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, label = "tab")
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(sel, role = Role.Tab, interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(if (sel) selIcon else icon, null, Modifier.size(26.dp), tint = color)
                    Text(label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
                }
            }
        }
    }
}

/** Fő gomb: teli kiemelőszín, iOS-szerű lekerekítés. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    Surface(
        onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.4f),
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier.fillMaxWidth().heightIn(min = 50.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Kerek, színes ikon-csempe (főoldali gyorsgombokhoz). */
@Composable
fun IconTile(icon: ImageVector, tint: Color, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(tint), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.55f), tint = Color.White)
    }
}
