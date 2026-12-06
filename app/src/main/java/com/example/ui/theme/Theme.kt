package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ForestEmerald,
    onPrimary = Color.White,
    primaryContainer = MintContainer,
    onPrimaryContainer = OnMintContainer,
    secondary = Terracotta,
    onSecondary = Color.White,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = OnTerracottaContainer,
    tertiary = SaffronAmber,
    onTertiary = Color.White,
    tertiaryContainer = SaffronContainer,
    onTertiaryContainer = OnSaffronContainer,
    background = WarmCream,
    onBackground = EspressoInk,
    surface = WarmCream,
    onSurface = EspressoInk,
    surfaceVariant = SoftSand,
    onSurfaceVariant = MutedUmber,
    surfaceContainerLowest = CardWhite,
    surfaceContainerLow = Color(0xFFFDFBF7),
    surfaceContainer = SoftSand,
    outline = WarmOutline
)

private val DarkColorScheme = darkColorScheme(
    primary = SagePrimary,
    onPrimary = DeepPine,
    primaryContainer = SageContainer,
    onPrimaryContainer = MintContainer,
    secondary = CoralSecondary,
    onSecondary = Color(0xFF3E1208),
    secondaryContainer = CoralContainer,
    onSecondaryContainer = TerracottaContainer,
    tertiary = AmberTertiary,
    onTertiary = Color(0xFF3A1E04),
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = SaffronContainer,
    background = DarkPineBackground,
    onBackground = CreamInk,
    surface = DarkPineBackground,
    onSurface = CreamInk,
    surfaceVariant = DarkPineSurfaceHigh,
    onSurfaceVariant = MutedSageInk,
    surfaceContainerLowest = DarkPineSurface,
    surfaceContainerLow = DarkPineSurface,
    surfaceContainer = DarkPineSurfaceHigh,
    outline = Color(0xFF374C41)
)

val ShareFoodShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ShareFoodTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = ShareFoodShapes,
        content = content
    )
}
