package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM
}

private val LightColorScheme = lightColorScheme(
    primary = PrimaryBlue,
    onPrimary = PureWhite,
    primaryContainer = PrimaryBlueContainer,
    onPrimaryContainer = NavyInk,
    secondary = BrandYellow,
    onSecondary = NavyInk,
    secondaryContainer = BrandYellowSoft,
    onSecondaryContainer = NavyInk,
    tertiary = ProfitEmerald,
    onTertiary = PureWhite,
    tertiaryContainer = ProfitEmeraldSoft,
    onTertiaryContainer = ProfitEmerald,
    background = BackgroundLight,
    onBackground = TextPrimaryLight,
    surface = CardSurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = BackgroundLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = DividerLight,
    error = ExpenseCoral,
    onError = PureWhite,
    errorContainer = ExpenseCoralSoft,
    onErrorContainer = ExpenseCoral
)

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryBlueBright,
    onPrimary = PureWhite,
    primaryContainer = NavyInk,
    onPrimaryContainer = PrimaryBlueContainer,
    secondary = BrandYellow,
    onSecondary = NavyInk,
    secondaryContainer = BrandYellowDark,
    onSecondaryContainer = NavyInk,
    tertiary = ProfitEmerald,
    onTertiary = PureWhite,
    background = BackgroundDark,
    onBackground = TextPrimaryDark,
    surface = SurfaceDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = DividerDark,
    error = ExpenseCoral,
    onError = PureWhite,
    errorContainer = ExpenseCoralSoft,
    onErrorContainer = ExpenseCoral
)

val MrShopShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MrShopTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = MrShopTypography,
        shapes = MrShopShapes,
        content = content
    )
}
