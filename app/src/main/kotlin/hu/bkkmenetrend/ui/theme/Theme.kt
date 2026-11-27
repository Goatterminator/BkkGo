package hu.bkkmenetrend.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.data.ThemeMode

private val Light = lightColorScheme(
    primary = Color(0xFF2F5DA8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6F7),
    onPrimaryContainer = Color(0xFF0F2A57),
    secondary = Color(0xFF4B6A88),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EAF2),
    onSecondaryContainer = Color(0xFF1C3249),
    tertiary = Color(0xFF1E7F55),
    tertiaryContainer = Color(0xFFD4F1E2),
    onTertiaryContainer = Color(0xFF0A3A24),
    background = Color(0xFFF6F7FA),
    onBackground = Color(0xFF1A1C20),
    surface = Color(0xFFF6F7FA),
    onSurface = Color(0xFF1A1C20),
    surfaceVariant = Color(0xFFE6E8EE),
    onSurfaceVariant = Color(0xFF4D525C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF0F2F6),
    surfaceContainerHigh = Color(0xFFEAECF1),
    surfaceContainerHighest = Color(0xFFE3E6EC),
    outline = Color(0xFF8A909B),
    outlineVariant = Color(0xFFD5D9E0),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA9C4FF),
    onPrimary = Color(0xFF0B2A5C),
    primaryContainer = Color(0xFF23457E),
    onPrimaryContainer = Color(0xFFDCE6F7),
    secondary = Color(0xFFB4C8DE),
    onSecondary = Color(0xFF1E3348),
    secondaryContainer = Color(0xFF2E4257),
    onSecondaryContainer = Color(0xFFD7E3F0),
    tertiary = Color(0xFF7DD9A9),
    tertiaryContainer = Color(0xFF14543A),
    onTertiaryContainer = Color(0xFFCFF5E2),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE3E4E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE3E4E9),
    surfaceVariant = Color(0xFF2B2F37),
    onSurfaceVariant = Color(0xFFC1C6D0),
    surfaceContainerLowest = Color(0xFF0C0E12),
    surfaceContainerLow = Color(0xFF1A1C22),
    surfaceContainer = Color(0xFF1E2128),
    surfaceContainerHigh = Color(0xFF262A31),
    surfaceContainerHighest = Color(0xFF30343C),
    outline = Color(0xFF8B919C),
    outlineVariant = Color(0xFF3A3F48),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val base = Typography()
private val AppTypography = base.copy(
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

/** Igaz, ha sötét téma aktív (a térkép stílusválasztásához). */
val LocalDarkTheme = staticCompositionLocalOf { false }

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun BkkTheme(dark: Boolean, content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalDarkTheme provides dark) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
