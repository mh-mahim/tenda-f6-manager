package com.tendaf6.manager.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.tendaf6.manager.data.ThemeMode

// Stitch Design System — "Tenda F6 Soft Pastel Bento"
val StitchSurface = Color(0xFFF6F7FB)
val StitchSurfaceCard = Color(0xFFFFFFFF)
val StitchSurfaceMuted = Color(0xFFEEF0F5)
val StitchOnSurface = Color(0xFF15161A)
val StitchOnSurfaceMuted = Color(0xFF5A5E69)
val StitchOnPastelMuted = Color(0xFF2C303A)
val StitchSlateLabel = Color(0xFF6B6F7A)
val StitchPrimary = Color(0xFF434466)
val StitchStatusOnline = Color(0xFF16A34A)
val StitchStatusAlert = Color(0xFFDC2626)

val SoftLavender = Color(0xFFD1D0FA)
val SoftBlushPink = Color(0xFFF2CECE)
val SoftPeachCream = Color(0xFFFDE4CE)
val SoftMintAqua = Color(0xFFC4EBE6)
val SoftCoral = Color(0xFFF5A3A1)

@Immutable
data class PastelPalette(
    val lavender: Color,
    val blushPink: Color,
    val peachCream: Color,
    val mintAqua: Color,
    val coral: Color,
    val onPastel: Color,
    val onPastelMuted: Color,
    val surfaceMuted: Color,
    val slateLabel: Color,
    val statusOnline: Color,
    val statusAlert: Color,
    val primaryRing: Color,
    val isDark: Boolean,
)

private val LightPastelPalette = PastelPalette(
    lavender = SoftLavender,
    blushPink = SoftBlushPink,
    peachCream = SoftPeachCream,
    mintAqua = SoftMintAqua,
    coral = SoftCoral,
    onPastel = StitchOnSurface,
    onPastelMuted = StitchOnPastelMuted,
    surfaceMuted = StitchSurfaceMuted,
    slateLabel = StitchSlateLabel,
    statusOnline = StitchStatusOnline,
    statusAlert = StitchStatusAlert,
    primaryRing = StitchPrimary,
    isDark = false,
)

private val DarkPastelPalette = PastelPalette(
    lavender = Color(0xFF3A3960),
    blushPink = Color(0xFF4F3437),
    peachCream = Color(0xFF4D3B2C),
    mintAqua = Color(0xFF264440),
    coral = Color(0xFF573031),
    onPastel = Color(0xFFF2F3F7),
    onPastelMuted = Color(0xFFC7CBD6),
    surfaceMuted = Color(0xFF242834),
    slateLabel = Color(0xFF9AA0AE),
    statusOnline = Color(0xFF22C55E),
    statusAlert = Color(0xFFEF4444),
    primaryRing = Color(0xFFA9A8F5),
    isDark = true,
)

val LocalPastels = staticCompositionLocalOf { LightPastelPalette }

val AppPastels: PastelPalette
    @Composable get() = LocalPastels.current

private val LightColorScheme = lightColorScheme(
    primary = StitchPrimary,
    onPrimary = Color.White,
    primaryContainer = SoftLavender,
    onPrimaryContainer = StitchOnSurface,
    secondary = StitchPrimary,
    onSecondary = Color.White,
    secondaryContainer = SoftMintAqua,
    onSecondaryContainer = StitchOnSurface,
    tertiary = Color(0xFFD97706),
    background = StitchSurface,
    onBackground = StitchOnSurface,
    surface = StitchSurface,
    onSurface = StitchOnSurface,
    surfaceVariant = StitchSurfaceMuted,
    onSurfaceVariant = StitchOnSurfaceMuted,
    surfaceContainerLowest = StitchSurfaceCard,
    surfaceContainerLow = StitchSurfaceCard,
    surfaceContainer = StitchSurfaceCard,
    surfaceContainerHigh = StitchSurfaceMuted,
    surfaceContainerHighest = Color(0xFFE4E7EE),
    outline = Color(0xFFD8DCE5),
    outlineVariant = StitchSurfaceMuted,
    error = StitchStatusAlert,
    onError = Color.White,
    errorContainer = SoftCoral,
    onErrorContainer = StitchOnSurface,
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFA9A8F5),
    onPrimary = Color(0xFF15161A),
    primaryContainer = Color(0xFF3A3960),
    onPrimaryContainer = Color(0xFFF2F3F7),
    secondary = Color(0xFF8CD5CC),
    onSecondary = Color(0xFF10221F),
    secondaryContainer = Color(0xFF264440),
    onSecondaryContainer = Color(0xFFE3F5F2),
    tertiary = Color(0xFFF2BE92),
    background = Color(0xFF101218),
    onBackground = Color(0xFFF2F3F7),
    surface = Color(0xFF101218),
    onSurface = Color(0xFFF2F3F7),
    surfaceVariant = Color(0xFF1E222D),
    onSurfaceVariant = Color(0xFFA1A7B5),
    surfaceContainerLowest = Color(0xFF0B0D12),
    surfaceContainerLow = Color(0xFF161922),
    surfaceContainer = Color(0xFF181C26),
    surfaceContainerHigh = Color(0xFF212633),
    surfaceContainerHighest = Color(0xFF2A3040),
    outline = Color(0xFF343A4B),
    outlineVariant = Color(0xFF252A37),
    error = Color(0xFFEF4444),
    onError = Color.White,
    errorContainer = Color(0xFF573031),
    onErrorContainer = Color(0xFFFFD6D6),
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp, letterSpacing = (-0.2).sp),
    titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp, letterSpacing = (-0.1).sp),
    bodyLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp, letterSpacing = 0.1.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp, letterSpacing = 0.1.sp),
)

val MonoTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 12.sp,
    fontWeight = FontWeight.Medium,
    lineHeight = 16.sp,
    fontFeatureSettings = "tnum",
)

@Composable
fun TendaF6Theme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }
    CompositionLocalProvider(LocalPastels provides if (isDark) DarkPastelPalette else LightPastelPalette) {
        MaterialTheme(
            colorScheme = if (isDark) DarkColorScheme else LightColorScheme,
            typography = AppTypography,
            content = content,
        )
    }
}
