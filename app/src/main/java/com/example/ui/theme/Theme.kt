package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SolarSemanticColors(
    val solarAmber: Color,
    val solarAmberContainer: Color,
    val economyEmerald: Color,
    val economyEmeraldContainer: Color,
    val fioBCoral: Color,
    val fioBCoralContainer: Color,
    val infoBlue: Color,
    val infoBlueContainer: Color,
    val whatsappGreen: Color,
    val chartGrid: Color,
    val cardBorder: Color,
    val heroStart: Color,
    val heroEnd: Color
)

private val LightSemanticColors = SolarSemanticColors(
    solarAmber = AmberSecondary,
    solarAmberContainer = Color(0xFFFFF1D6),
    economyEmerald = EmeraldTertiary,
    economyEmeraldContainer = Color(0xFFE0F7EC),
    fioBCoral = FioBLight,
    fioBCoralContainer = Color(0xFFFFECE5),
    infoBlue = InfoBlueLight,
    infoBlueContainer = Color(0xFFE0F2FE),
    whatsappGreen = WhatsAppGreen,
    chartGrid = Color(0xFFE2EBEF),
    cardBorder = Color(0xFFDCE6EA),
    heroStart = Color(0xFF0F4C5C),
    heroEnd = Color(0xFF0B323E)
)

private val DarkSemanticColors = SolarSemanticColors(
    solarAmber = AmberSecondaryDark,
    solarAmberContainer = Color(0xFF3A2A08),
    economyEmerald = EmeraldTertiaryDark,
    economyEmeraldContainer = Color(0xFF0E3828),
    fioBCoral = FioBDark,
    fioBCoralContainer = Color(0xFF3F1D0E),
    infoBlue = InfoBlueDark,
    infoBlueContainer = Color(0xFF0E2F44),
    whatsappGreen = WhatsAppGreenDark,
    chartGrid = Color(0xFF223640),
    cardBorder = Color(0xFF253942),
    heroStart = Color(0xFF145263),
    heroEnd = Color(0xFF0D252D)
)

val LocalSolarSemanticColors = staticCompositionLocalOf { LightSemanticColors }

object SolarTheme {
    val colors: SolarSemanticColors
        @Composable get() = LocalSolarSemanticColors.current
}

private val LightColorScheme = lightColorScheme(
    primary = PetrolPrimary,
    onPrimary = PetrolOnPrimary,
    primaryContainer = PetrolPrimaryContainer,
    onPrimaryContainer = PetrolOnPrimaryContainer,
    secondary = AmberSecondary,
    onSecondary = AmberOnSecondary,
    secondaryContainer = AmberSecondaryContainer,
    onSecondaryContainer = AmberOnSecondaryContainer,
    tertiary = EmeraldTertiary,
    onTertiary = EmeraldOnTertiary,
    tertiaryContainer = EmeraldTertiaryContainer,
    onTertiaryContainer = EmeraldOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = PetrolPrimaryDark,
    onPrimary = PetrolOnPrimaryDark,
    primaryContainer = PetrolPrimaryContainerDark,
    onPrimaryContainer = PetrolOnPrimaryContainerDark,
    secondary = AmberSecondaryDark,
    onSecondary = AmberOnSecondaryDark,
    secondaryContainer = AmberSecondaryContainerDark,
    onSecondaryContainer = AmberOnSecondaryContainerDark,
    tertiary = EmeraldTertiaryDark,
    onTertiary = EmeraldOnTertiaryDark,
    tertiaryContainer = EmeraldTertiaryContainerDark,
    onTertiaryContainer = EmeraldOnTertiaryContainerDark,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

val SolarShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SolarControlTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSolarSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = SolarShapes,
            content = content
        )
    }
}
