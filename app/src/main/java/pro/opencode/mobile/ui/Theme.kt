package pro.opencode.mobile.ui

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pro.opencode.mobile.R

val LocalIsDark = staticCompositionLocalOf { true }

// ---------------------------------------------------------------------------
// "Signal console" palette: neutral graphite (or pure black for AMOLED), one
// amber signal colour, muted status hues. Light theme is warm paper.
// ---------------------------------------------------------------------------

val AccentAmber = Color(0xFFE59A1A)
val AccentGreen = Color(0xFF8FB35E)
val AccentRed = Color(0xFFE0654E)
val AccentBlue = Color(0xFF7BA7BE)
val AccentViolet = Color(0xFFB395C9)
val AccentCyan = Color(0xFF7BA7BE)

/** Named appearance options shown in Settings. */
data class ThemeOption(
    val key: String,
    val title: String,
    val subtitle: String,
    val background: Color?,
    val surface: Color?,
    val accent: Color?,
)

val ThemeOptions = listOf(
    ThemeOption("system", "Системная", "как в системе", null, null, null),
    ThemeOption("dark", "Тёмная", "графит · #101113", Color(0xFF101113), Color(0xFF181A1E), Color(0xFFFFB000)),
    ThemeOption("gray", "Серая", "тёмно-серая · #1B1D20", Color(0xFF1B1D20), Color(0xFF26292D), Color(0xFFFFB000)),
    ThemeOption("amoled", "AMOLED", "чистый чёрный · #000000", Color(0xFF000000), Color(0xFF0C0C0D), Color(0xFFFFB000)),
    ThemeOption("light", "Светлая", "тёплая бумага · #F4F0E7", Color(0xFFF4F0E7), Color(0xFFFBF8F1), Color(0xFF9A5F00)),
)

// Three roles: Barlow for reading, Barlow Condensed for display, JetBrains Mono for data.
val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_semibold, FontWeight.Bold),
)
val BarlowCondensed = FontFamily(
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
)
val Mono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_medium, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_medium, FontWeight.Bold),
)
val Condensed = BarlowCondensed

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFFFB000),
    onPrimary = Color(0xFF1C1200),
    primaryContainer = Color(0xFF3B2A07),
    onPrimaryContainer = Color(0xFFFFDDA1),
    inversePrimary = Color(0xFF9A6A00),
    secondary = Color(0xFFC9CBD0),
    onSecondary = Color(0xFF1D1E21),
    secondaryContainer = Color(0xFF2A2C31),
    onSecondaryContainer = Color(0xFFE8E9EC),
    tertiary = Color(0xFF9BC46A),
    onTertiary = Color(0xFF10200A),
    tertiaryContainer = Color(0xFF223018),
    onTertiaryContainer = Color(0xFFD7EFBF),
    background = Color(0xFF101113),
    onBackground = Color(0xFFECEDEF),
    surface = Color(0xFF16171A),
    onSurface = Color(0xFFECEDEF),
    surfaceVariant = Color(0xFF1E2024),
    onSurfaceVariant = Color(0xFF9A9DA5),
    surfaceTint = Color(0xFFFFB000),
    inverseSurface = Color(0xFFECEDEF),
    inverseOnSurface = Color(0xFF101113),
    outline = Color(0xFF383B42),
    outlineVariant = Color(0xFF25272C),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2E3138),
    surfaceDim = Color(0xFF101113),
    surfaceContainerLowest = Color(0xFF0B0C0E),
    surfaceContainerLow = Color(0xFF131417),
    surfaceContainer = Color(0xFF181A1E),
    surfaceContainerHigh = Color(0xFF1F2126),
    surfaceContainerHighest = Color(0xFF272A30),
    error = Color(0xFFE0654E),
    onError = Color(0xFF2E0A05),
    errorContainer = Color(0xFF3A1711),
    onErrorContainer = Color(0xFFFFD9D0),
)

private val GrayScheme = darkColorScheme(
    primary = Color(0xFFFFB000),
    onPrimary = Color(0xFF1C1200),
    primaryContainer = Color(0xFF47350C),
    onPrimaryContainer = Color(0xFFFFDDA1),
    inversePrimary = Color(0xFF9A6A00),
    secondary = Color(0xFFC9CBD0),
    onSecondary = Color(0xFF1D1E21),
    secondaryContainer = Color(0xFF34383D),
    onSecondaryContainer = Color(0xFFE8E9EC),
    tertiary = Color(0xFF9BC46A),
    onTertiary = Color(0xFF10200A),
    tertiaryContainer = Color(0xFF2A3A1E),
    onTertiaryContainer = Color(0xFFD7EFBF),
    background = Color(0xFF1B1D20),
    onBackground = Color(0xFFECEEF0),
    surface = Color(0xFF232629),
    onSurface = Color(0xFFECEEF0),
    surfaceVariant = Color(0xFF2B2F33),
    onSurfaceVariant = Color(0xFFA7ACB3),
    surfaceTint = Color(0xFFFFB000),
    inverseSurface = Color(0xFFECEEF0),
    inverseOnSurface = Color(0xFF1B1D20),
    outline = Color(0xFF4A4F56),
    outlineVariant = Color(0xFF34383D),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF3C4148),
    surfaceDim = Color(0xFF1B1D20),
    surfaceContainerLowest = Color(0xFF17191C),
    surfaceContainerLow = Color(0xFF202326),
    surfaceContainer = Color(0xFF26292D),
    surfaceContainerHigh = Color(0xFF2D3136),
    surfaceContainerHighest = Color(0xFF363B41),
    error = Color(0xFFE0654E),
    onError = Color(0xFF2E0A05),
    errorContainer = Color(0xFF47201A),
    onErrorContainer = Color(0xFFFFD9D0),
)

private val AmoledScheme = darkColorScheme(
    primary = Color(0xFFFFB000),
    onPrimary = Color(0xFF1C1200),
    primaryContainer = Color(0xFF33250A),
    onPrimaryContainer = Color(0xFFFFDDA1),
    inversePrimary = Color(0xFF9A6A00),
    secondary = Color(0xFFC9CBD0),
    onSecondary = Color(0xFF1D1E21),
    secondaryContainer = Color(0xFF1E1E20),
    onSecondaryContainer = Color(0xFFE8E9EC),
    tertiary = Color(0xFF9BC46A),
    onTertiary = Color(0xFF10200A),
    tertiaryContainer = Color(0xFF1A2612),
    onTertiaryContainer = Color(0xFFD7EFBF),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF0F0F0),
    surface = Color(0xFF050505),
    onSurface = Color(0xFFF0F0F0),
    surfaceVariant = Color(0xFF0F0F10),
    onSurfaceVariant = Color(0xFF9A9DA3),
    surfaceTint = Color(0xFFFFB000),
    inverseSurface = Color(0xFFF0F0F0),
    inverseOnSurface = Color(0xFF000000),
    outline = Color(0xFF2E2E31),
    outlineVariant = Color(0xFF1A1A1C),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF222224),
    surfaceDim = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF070707),
    surfaceContainer = Color(0xFF0C0C0D),
    surfaceContainerHigh = Color(0xFF141415),
    surfaceContainerHighest = Color(0xFF1C1C1E),
    error = Color(0xFFE0654E),
    onError = Color(0xFF2E0A05),
    errorContainer = Color(0xFF35140F),
    onErrorContainer = Color(0xFFFFD9D0),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF9A5F00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE0AB),
    onPrimaryContainer = Color(0xFF2F1D00),
    secondary = Color(0xFF5E584D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE7E0D3),
    onSecondaryContainer = Color(0xFF1D1A14),
    tertiary = Color(0xFF4D7427),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD6EBC1),
    onTertiaryContainer = Color(0xFF17270B),
    background = Color(0xFFF4F0E7),
    onBackground = Color(0xFF1B1813),
    surface = Color(0xFFFBF8F1),
    onSurface = Color(0xFF1B1813),
    surfaceVariant = Color(0xFFEAE4D8),
    onSurfaceVariant = Color(0xFF625A4D),
    surfaceTint = Color(0xFF9A5F00),
    inverseSurface = Color(0xFF1B1813),
    inverseOnSurface = Color(0xFFF4F0E7),
    outline = Color(0xFFC8BFB0),
    outlineVariant = Color(0xFFDED7CA),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE5DFD3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F5EE),
    surfaceContainer = Color(0xFFFBF8F1),
    surfaceContainerHigh = Color(0xFFEFE9DE),
    surfaceContainerHighest = Color(0xFFE7E0D3),
    error = Color(0xFFB83A28),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD3),
    onErrorContainer = Color(0xFF410A02),
)

// Condensed display headings + monospace data labels + neutral reading text.
private val AppTypography = Typography(
    displaySmall = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-0.3).sp),
    headlineMedium = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.2).sp),
    headlineSmall = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 27.sp),
    titleMedium = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
    bodyLarge = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = 15.5.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 15.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 10.5.sp, lineHeight = 14.sp, letterSpacing = 0.6.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

@Composable
fun OpenCodeTheme(themeMode: String, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        "light" -> false
        "system" -> systemDark
        else -> true
    }
    val scheme = when (themeMode) {
        "light" -> LightScheme
        "gray" -> GrayScheme
        "amoled" -> AmoledScheme
        "dark" -> DarkScheme
        else -> if (systemDark) DarkScheme else LightScheme
    }
    CompositionLocalProvider(LocalIsDark provides dark) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
