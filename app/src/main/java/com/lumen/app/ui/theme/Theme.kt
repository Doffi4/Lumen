package com.lumen.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.lumen.app.R

val ManropeFamily = FontFamily(
    Font(R.font.manrope_400, FontWeight.Normal),
    Font(R.font.manrope_500, FontWeight.Medium),
    Font(R.font.manrope_600, FontWeight.SemiBold),
    Font(R.font.manrope_700, FontWeight.Bold),
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono_400, FontWeight.Normal),
    Font(R.font.jetbrains_mono_500, FontWeight.Medium),
)

object LumenColors {
    // v2 Calm Native palette
    val OnAccentDark = Color(0xFFE5BA6B)
    val OnAccentLight = Color(0xFF9A6818)
    val OnTintDark = Color(0xFF2E2A22)
    val OnTintLight = Color(0xFFF6EFE2)

    val OffAccentDark = Color(0xFFD57C74)
    val OffAccentLight = Color(0xFFB1473F)
    val OffBlockDark = Color(0xFFC26B64)
    val OffBlockLight = Color(0xFFC96057)
    val OffTintDark = Color(0xFF2F2222)
    val OffTintLight = Color(0xFFF9EAE8)
}

private val CalmDarkScheme = darkColorScheme(
    primary = LumenColors.OnAccentDark,
    onPrimary = Color(0xFF1A150B),
    primaryContainer = Color(0xFF2E2A22),
    onPrimaryContainer = Color(0xFFF5E6C8),
    secondary = Color(0xFF94989F),
    secondaryContainer = Color(0xFF282A2E),
    onSecondaryContainer = Color(0xFFEEEFF1),
    background = Color(0xFF121315),
    onBackground = Color(0xFFEEEFF1),
    surface = Color(0xFF121315),
    onSurface = Color(0xFFEEEFF1),
    surfaceContainerLow = Color(0xFF1D1E21),
    surfaceContainer = Color(0xFF1D1E21),
    surfaceContainerHigh = Color(0xFF282A2E),
    surfaceContainerHighest = Color(0xFF282A2E),
    onSurfaceVariant = Color(0xFF94989F),
    outlineVariant = Color(0xFF2E3034),
    error = LumenColors.OffAccentDark,
    errorContainer = LumenColors.OffTintDark,
    onErrorContainer = Color(0xFFF4CECB),
)

private val CalmLightScheme = lightColorScheme(
    primary = LumenColors.OnAccentLight,
    onPrimary = Color.White,
    primaryContainer = LumenColors.OnTintLight,
    onPrimaryContainer = Color(0xFF422C08),
    secondary = Color(0xFF5D626B),
    secondaryContainer = Color(0xFFE7E9EE),
    onSecondaryContainer = Color(0xFF1B1D21),
    background = Color(0xFFF6F7F9),
    onBackground = Color(0xFF16181C),
    surface = Color(0xFFF6F7F9),
    onSurface = Color(0xFF16181C),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFECEEF2),
    surfaceContainerHighest = Color(0xFFE6E8ED),
    onSurfaceVariant = Color(0xFF666B73),
    outlineVariant = Color(0xFFE2E4E9),
    error = LumenColors.OffAccentLight,
    errorContainer = LumenColors.OffTintLight,
    onErrorContainer = Color(0xFF5B1A15),
)

private fun buildTypography(): Typography {
    val base = Typography()
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = ManropeFamily),
        displayMedium = base.displayMedium.copy(fontFamily = ManropeFamily),
        displaySmall = base.displaySmall.copy(fontFamily = ManropeFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = ManropeFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = ManropeFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = ManropeFamily),
        titleLarge = base.titleLarge.copy(fontFamily = ManropeFamily),
        titleMedium = base.titleMedium.copy(fontFamily = ManropeFamily),
        titleSmall = base.titleSmall.copy(fontFamily = ManropeFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = ManropeFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = ManropeFamily),
        bodySmall = base.bodySmall.copy(fontFamily = ManropeFamily),
        labelLarge = base.labelLarge.copy(fontFamily = ManropeFamily),
        labelMedium = base.labelMedium.copy(fontFamily = ManropeFamily),
        labelSmall = base.labelSmall.copy(fontFamily = ManropeFamily),
    )
}

@Composable
fun LumenTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) CalmDarkScheme else CalmLightScheme,
        typography = buildTypography(),
        content = content,
    )
}
