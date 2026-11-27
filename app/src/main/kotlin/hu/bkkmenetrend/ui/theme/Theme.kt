package hu.bkkmenetrend.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import hu.bkkmenetrend.data.Appearance
import hu.bkkmenetrend.data.ThemeMode

/** Választható kiemelőszínek (világos / sötét változat), iOS rendszerszínek mintájára. */
data class Accent(val name: String, val light: Color, val dark: Color)

val AccentColors = listOf(
    Accent("Kék", Color(0xFF007AFF), Color(0xFF0A84FF)),
    Accent("Indigó", Color(0xFF5856D6), Color(0xFF5E5CE6)),
    Accent("Lila", Color(0xFFAF52DE), Color(0xFFBF5AF2)),
    Accent("Rózsa", Color(0xFFFF2D55), Color(0xFFFF375F)),
    Accent("Piros", Color(0xFFFF3B30), Color(0xFFFF453A)),
    Accent("Narancs", Color(0xFFF08A00), Color(0xFFFF9F0A)),
    Accent("Zöld", Color(0xFF28A745), Color(0xFF30D158)),
    Accent("Türkiz", Color(0xFF1C9DB5), Color(0xFF40C8E0)),
    Accent("Éjkék", Color(0xFF1F3A68), Color(0xFF7EA2E0)),
    Accent("Grafit", Color(0xFF636366), Color(0xFFAEAEB2)),
)

/** iOS-szerű, semleges felületszínek. */
private object Ios {
    val groupedBg = Color(0xFFF2F2F7)
    val card = Color.White
    val fill = Color(0xFFE9E9EE)
    val fill2 = Color(0xFFE3E3E8)
    val fill3 = Color(0xFFD1D1D6)
    val label = Color(0xFF111114)
    val secondary = Color(0xFF6C6C70)
    val gray = Color(0xFF8E8E93)
    val separator = Color(0xFFC6C6C8)
    val green = Color(0xFF248A3D)
    val darkBg = Color(0xFF000000)
    val darkBgSoft = Color(0xFF121214)
    val darkCard = Color(0xFF1C1C1E)
    val darkFill = Color(0xFF2C2C2E)
    val darkFill2 = Color(0xFF3A3A3C)
    val darkFill3 = Color(0xFF48484A)
    val darkLabel = Color(0xFFF5F5F7)
    val darkSecondary = Color(0xFFAEAEB2)
    val darkSeparator = Color(0xFF38383A)
    val darkGreen = Color(0xFF30D158)
}

private fun lightScheme(accent: Color) = lightColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = accent.copy(alpha = 0.12f).compositeOver(Color.White),
    onPrimaryContainer = accent.copy(alpha = 0.9f).compositeOver(Color.Black),
    secondary = Ios.secondary,
    onSecondary = Color.White,
    secondaryContainer = Ios.fill,
    onSecondaryContainer = Ios.label,
    tertiary = Ios.green,
    tertiaryContainer = Color(0xFFDDF5E3),
    onTertiaryContainer = Color(0xFF0B3A18),
    background = Ios.groupedBg,
    onBackground = Ios.label,
    surface = Ios.groupedBg,
    onSurface = Ios.label,
    surfaceVariant = Ios.fill,
    onSurfaceVariant = Ios.secondary,
    surfaceContainerLowest = Ios.card,
    surfaceContainerLow = Ios.card,
    surfaceContainer = Ios.fill,
    surfaceContainerHigh = Ios.fill2,
    surfaceContainerHighest = Ios.fill3,
    outline = Ios.gray,
    outlineVariant = Ios.separator,
    error = Color(0xFFD70015),
    errorContainer = Color(0xFFFFE5E7),
    onErrorContainer = Color(0xFF5C0008),
    surfaceTint = Color.Transparent,
)

private fun darkScheme(accent: Color, trueBlack: Boolean) = darkColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = accent.copy(alpha = 0.22f).compositeOver(Ios.darkCard),
    onPrimaryContainer = accent.copy(alpha = 0.85f).compositeOver(Color.White),
    secondary = Ios.darkSecondary,
    onSecondary = Color.Black,
    secondaryContainer = Ios.darkFill,
    onSecondaryContainer = Ios.darkLabel,
    tertiary = Ios.darkGreen,
    tertiaryContainer = Color(0xFF0F3D1D),
    onTertiaryContainer = Color(0xFFC9F5D5),
    background = if (trueBlack) Ios.darkBg else Ios.darkBgSoft,
    onBackground = Ios.darkLabel,
    surface = if (trueBlack) Ios.darkBg else Ios.darkBgSoft,
    onSurface = Ios.darkLabel,
    surfaceVariant = Ios.darkFill,
    onSurfaceVariant = Ios.darkSecondary,
    surfaceContainerLowest = Ios.darkBg,
    surfaceContainerLow = Ios.darkCard,
    surfaceContainer = Ios.darkFill,
    surfaceContainerHigh = Ios.darkFill2,
    surfaceContainerHighest = Ios.darkFill3,
    outline = Color(0xFF8E8E93),
    outlineVariant = Ios.darkSeparator,
    error = Color(0xFFFF453A),
    errorContainer = Color(0xFF4A1210),
    onErrorContainer = Color(0xFFFFDAD6),
    surfaceTint = Color.Transparent,
)

/** iOS-hoz hasonló tipográfia: nagy, félkövér címek, 17 sp törzsszöveg, enyhén szűkebb betűköz. */
private fun iosTypography(): Typography {
    val b = Typography()
    fun TextStyle.t(size: Int, weight: FontWeight, line: Int, spacing: Double = -0.01) =
        copy(fontSize = size.sp, fontWeight = weight, lineHeight = line.sp, letterSpacing = spacing.em)
    return b.copy(
        displaySmall = b.displaySmall.t(34, FontWeight.Bold, 41, -0.02),
        headlineLarge = b.headlineLarge.t(34, FontWeight.Bold, 41, -0.02),
        headlineMedium = b.headlineMedium.t(28, FontWeight.Bold, 34, -0.02),
        headlineSmall = b.headlineSmall.t(22, FontWeight.Bold, 28, -0.015),
        titleLarge = b.titleLarge.t(20, FontWeight.SemiBold, 25, -0.015),
        titleMedium = b.titleMedium.t(17, FontWeight.SemiBold, 22),
        titleSmall = b.titleSmall.t(15, FontWeight.SemiBold, 20),
        bodyLarge = b.bodyLarge.t(17, FontWeight.Normal, 22),
        bodyMedium = b.bodyMedium.t(15, FontWeight.Normal, 20),
        bodySmall = b.bodySmall.t(13, FontWeight.Normal, 18, 0.0),
        labelLarge = b.labelLarge.t(15, FontWeight.SemiBold, 20),
        labelMedium = b.labelMedium.t(13, FontWeight.Medium, 18, 0.0),
        labelSmall = b.labelSmall.t(11, FontWeight.Medium, 13, 0.01),
    )
}

private fun shapesFor(corners: Int): Shapes {
    val (s, m, l) = when (corners) { 0 -> Triple(6, 8, 12); 2 -> Triple(14, 22, 30); else -> Triple(10, 14, 22) }
    return Shapes(
        extraSmall = RoundedCornerShape((s - 2).coerceAtLeast(4).dp),
        small = RoundedCornerShape(s.dp),
        medium = RoundedCornerShape(m.dp),
        large = RoundedCornerShape(l.dp),
        extraLarge = RoundedCornerShape((l + 6).dp),
    )
}

/** Igaz, ha sötét téma aktív (a térkép stílusválasztásához). */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** Az aktuális megjelenési beállítások (sűrűség, vonalszínek stb.) a komponensek számára. */
val LocalAppearance = staticCompositionLocalOf { Appearance() }

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

fun accentOf(a: Appearance, dark: Boolean): Color =
    AccentColors.getOrElse(a.accent) { AccentColors[0] }.let { if (dark) it.dark else it.light }

@Composable
fun BkkTheme(dark: Boolean, appearance: Appearance = Appearance(), content: @Composable () -> Unit) {
    val accent = accentOf(appearance, dark)
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDarkTheme provides dark,
        LocalAppearance provides appearance,
        LocalDensity provides Density(density.density, density.fontScale * appearance.textScale.coerceIn(0.8f, 1.5f)),
    ) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme(accent, appearance.trueBlack) else lightScheme(accent),
            typography = iosTypography(),
            shapes = shapesFor(appearance.corners),
            content = content,
        )
    }
}
