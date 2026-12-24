package com.pocketledger

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class AppColors(
    val expense: Color,
    val income: Color,
    val warning: Color,
    val savings: Color,
    val special: Color,
    val categoryPalette: List<Color>,
)

private val LightApp = AppColors(
    expense = Color(0xFFAC452F), income = Color(0xFF297052), warning = Color(0xFF9C541C),
    savings = Color(0xFF79559A), special = Color(0xFF366796),
    categoryPalette = listOf(
        Color(0xFFC44C3C), Color(0xFF3976AE), Color(0xFFA76D2D), Color(0xFF8959A6), Color(0xFF337D66),
    ),
)
private val DarkApp = AppColors(
    expense = Color(0xFFF89984), income = Color(0xFF88D9AB), warning = Color(0xFFF1B568),
    savings = Color(0xFFC3AAF7), special = Color(0xFF85C5F3),
    categoryPalette = listOf(
        Color(0xFFF39380), Color(0xFF88B8F2), Color(0xFFE8B56D), Color(0xFFC2A8F3), Color(0xFF82D2B9),
    ),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF805B1F), onPrimary = Color.White,
    primaryContainer = Color(0xFFF9E6B8), onPrimaryContainer = Color(0xFF513809),
    secondary = Color(0xFF686050), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0E7D6), onSecondaryContainer = Color(0xFF463B29),
    background = Color(0xFFFFFDF8), onBackground = Color(0xFF2D2922),
    surface = Color(0xFFFFFDF8), onSurface = Color(0xFF2D2922),
    surfaceVariant = Color(0xFFEAE2D2), onSurfaceVariant = Color(0xFF686050),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFBF7EF),
    surfaceContainer = Color(0xFFF8F1E5), surfaceContainerHigh = Color(0xFFF6EEDF),
    surfaceContainerHighest = Color(0xFFEFE6D6),
    outline = Color(0xFF857B69), outlineVariant = Color(0xFFE3DBCE),
    error = LightApp.expense,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF0D391), onPrimary = Color(0xFF382C12),
    primaryContainer = Color(0xFF55482C), onPrimaryContainer = Color(0xFFFBEAC5),
    secondary = Color(0xFFCBC3B5), onSecondary = Color(0xFF332D23),
    secondaryContainer = Color(0xFF4E493D), onSecondaryContainer = Color(0xFFF7EFDB),
    background = Color(0xFF2A2825), onBackground = Color(0xFFF6F0E4),
    surface = Color(0xFF2A2825), onSurface = Color(0xFFF6F0E4),
    surfaceVariant = Color(0xFF4E4A42), onSurfaceVariant = Color(0xFFCBC3B5),
    surfaceContainerLowest = Color(0xFF22201E), surfaceContainerLow = Color(0xFF302E29),
    surfaceContainer = Color(0xFF383530), surfaceContainerHigh = Color(0xFF3E3B35),
    surfaceContainerHighest = Color(0xFF4A463E),
    outline = Color(0xFFA79E8D), outlineVariant = Color(0xFF504B43),
    error = DarkApp.expense,
)

private val LocalAppColors = staticCompositionLocalOf { LightApp }

@Composable
fun ledgerAppColors(): AppColors = LocalAppColors.current

@Composable
fun LedgerTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppColors provides if (dark) DarkApp else LightApp) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            shapes = Shapes(medium = RoundedCornerShape(10.dp), extraLarge = RoundedCornerShape(18.dp)),
            content = content,
        )
    }
}
