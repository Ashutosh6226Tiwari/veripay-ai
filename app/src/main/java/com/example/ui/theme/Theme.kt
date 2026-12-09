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
data class VeriPaySemanticColors(
    val safe: Color,
    val onSafe: Color,
    val safeContainer: Color,
    val onSafeContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val caution: Color,
    val onCaution: Color,
    val cautionContainer: Color,
    val onCautionContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val onHero: Color
)

private val LightSemanticColors = VeriPaySemanticColors(
    safe = EmeraldSafe,
    onSafe = Color.White,
    safeContainer = EmeraldContainerLight,
    onSafeContainer = OnEmeraldContainerLight,
    danger = CrimsonAlert,
    onDanger = Color.White,
    dangerContainer = CrimsonContainerLight,
    onDangerContainer = OnCrimsonContainerLight,
    caution = SaffronCaution,
    onCaution = Color.White,
    cautionContainer = SaffronContainerLight,
    onCautionContainer = OnSaffronContainerLight,
    heroStart = TrustNavy,
    heroEnd = Color(0xFF144263),
    onHero = Color.White
)

private val DarkSemanticColors = VeriPaySemanticColors(
    safe = Color(0xFF10B981),
    onSafe = Color(0xFF022C22),
    safeContainer = EmeraldContainerDark,
    onSafeContainer = OnEmeraldContainerDark,
    danger = CrimsonAlertBright,
    onDanger = Color.White,
    dangerContainer = CrimsonContainerDark,
    onDangerContainer = OnCrimsonContainerDark,
    caution = Color(0xFFF59E0B),
    onCaution = Color(0xFF291803),
    cautionContainer = SaffronContainerDark,
    onCautionContainer = OnSaffronContainerDark,
    heroStart = Color(0xFF0E263D),
    heroEnd = Color(0xFF163B5A),
    onHero = Color(0xFFF8FAFC)
)

val LocalVeriPayColors = staticCompositionLocalOf { LightSemanticColors }

private val LightColorScheme = lightColorScheme(
    primary = TrustNavy,
    onPrimary = Color.White,
    primaryContainer = TrustNavyContainer,
    onPrimaryContainer = OnTrustNavyContainer,
    secondary = EmeraldSafe,
    onSecondary = Color.White,
    secondaryContainer = EmeraldContainerLight,
    onSecondaryContainer = OnEmeraldContainerLight,
    tertiary = SaffronCaution,
    onTertiary = Color.White,
    tertiaryContainer = SaffronContainerLight,
    onTertiaryContainer = OnSaffronContainerLight,
    error = CrimsonAlert,
    onError = Color.White,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = OnCrimsonContainerLight,
    background = AlabasterCanvas,
    onBackground = InkPrimary,
    surface = PureSurface,
    onSurface = InkPrimary,
    surfaceVariant = SoftSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    outline = NeutralOutline,
    outlineVariant = Color(0xFFDDE6E1)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF071B30),
    primaryContainer = Color(0xFF173A5E),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = EmeraldContainerDark,
    onSecondaryContainer = OnEmeraldContainerDark,
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF291803),
    tertiaryContainer = SaffronContainerDark,
    onTertiaryContainer = OnSaffronContainerDark,
    error = CrimsonAlertBright,
    onError = Color.White,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = OnCrimsonContainerDark,
    background = SlateDarkCanvas,
    onBackground = LightInkPrimary,
    surface = SlateDarkSurface,
    onSurface = LightInkPrimary,
    surfaceVariant = SlateDarkSurfaceVariant,
    onSurfaceVariant = LightInkSecondary,
    outline = SlateDarkOutline,
    outlineVariant = Color(0xFF223548)
)

private val VeriPayShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VeriPayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isHindi: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalVeriPayColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = veriPayTypography(isHindi = isHindi),
            shapes = VeriPayShapes,
            content = content
        )
    }
}
