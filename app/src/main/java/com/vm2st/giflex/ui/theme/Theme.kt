package com.vm2st.giflex.ui.theme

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Фирменное трио тем студии. */
enum class ThemeMode(val label: String) {
    DARK("Тёмная"),
    LIGHT("Светлая"),
    BORDEAUX("Бордовая");

    companion object {
        fun fromName(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: DARK
    }
}

data class GifPalette(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceSunken: Color,
    val outline: Color,
    val primary: Color,
    val primarySoft: Color,
    val onPrimary: Color,
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val danger: Color,
    val onDanger: Color,
    val checkerA: Color,
    val checkerB: Color,
    val isDark: Boolean,
)

private val brandBurgundy = Color(0xFF892929)

fun paletteOf(mode: ThemeMode): GifPalette = when (mode) {
    ThemeMode.LIGHT -> GifPalette(
        background = Color(0xFFFAF6F5),
        surface = Color(0xFFFFFFFF),
        surfaceHigh = Color(0xFFF4E9E7),
        surfaceSunken = Color(0xFFEDDFDD),
        outline = Color(0xFFE0CFCD),
        primary = brandBurgundy,
        primarySoft = Color(0xFFF7E4E1),
        onPrimary = Color(0xFFFFFFFF),
        text = Color(0xFF221A1A),
        textSecondary = Color(0xFF6E595A),
        textMuted = Color(0xFF9B8586),
        danger = Color(0xFFA83232),
        onDanger = Color(0xFFFFFFFF),
        checkerA = Color(0xFFEDE5E4),
        checkerB = Color(0xFFF8F2F1),
        isDark = false,
    )

    ThemeMode.DARK -> GifPalette(
        background = Color(0xFF140B0B),
        surface = Color(0xFF1E1213),
        surfaceHigh = Color(0xFF2A191A),
        surfaceSunken = Color(0xFF0D0708),
        outline = Color(0xFF3A2425),
        primary = Color(0xFFA94545),
        primarySoft = Color(0xFF431E20),
        onPrimary = Color(0xFFFFF3F0),
        text = Color(0xFFF6EDEA),
        textSecondary = Color(0xFFC99A9A),
        textMuted = Color(0xFF8E6E6F),
        danger = Color(0xFFC25B5B),
        onDanger = Color(0xFFFFF3F0),
        checkerA = Color(0xFF0F0808),
        checkerB = Color(0xFF181011),
        isDark = true,
    )

    ThemeMode.BORDEAUX -> GifPalette(
        background = Color(0xFF0B0607),
        surface = Color(0xFF170A0C),
        surfaceHigh = Color(0xFF241012),
        surfaceSunken = Color(0xFF070203),
        outline = Color(0xFF3B1C1E),
        primary = Color(0xFFB94F4F),
        primarySoft = Color(0xFF3D1517),
        onPrimary = Color(0xFFFFF0EA),
        text = Color(0xFFF5E6E2),
        textSecondary = Color(0xFFC98F8F),
        textMuted = Color(0xFF8B6062),
        danger = Color(0xFFD05A5A),
        onDanger = Color(0xFFFFF0EA),
        checkerA = Color(0xFF080404),
        checkerB = Color(0xFF110708),
        isDark = true,
    )
}

val LocalGifPalette = staticCompositionLocalOf { paletteOf(ThemeMode.DARK) }

val GifTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 46.sp,
        letterSpacing = (-1.4).sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.7).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.2).sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.7.sp,
    ),
)

val GifShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(30.dp),
)

@Composable
fun GiflexTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val p = paletteOf(mode)
    val scheme = if (p.isDark) {
        darkColorScheme(
            primary = p.primary,
            onPrimary = p.onPrimary,
            primaryContainer = p.primarySoft,
            onPrimaryContainer = p.text,
            secondary = p.primary,
            onSecondary = p.onPrimary,
            background = p.background,
            onBackground = p.text,
            surface = p.surface,
            onSurface = p.text,
            surfaceVariant = p.surfaceHigh,
            onSurfaceVariant = p.textSecondary,
            outline = p.outline,
            outlineVariant = p.outline,
            error = p.danger,
            onError = p.onDanger,
            scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = p.primary,
            onPrimary = p.onPrimary,
            primaryContainer = p.primarySoft,
            onPrimaryContainer = p.text,
            secondary = p.primary,
            onSecondary = p.onPrimary,
            background = p.background,
            onBackground = p.text,
            surface = p.surface,
            onSurface = p.text,
            surfaceVariant = p.surfaceHigh,
            onSurfaceVariant = p.textSecondary,
            outline = p.outline,
            outlineVariant = p.outline,
            error = p.danger,
            onError = p.onDanger,
            scrim = Color.Black,
        )
    }

    CompositionLocalProvider(LocalGifPalette provides p) {
        MaterialTheme(
            colorScheme = scheme,
            typography = GifTypography,
            shapes = GifShapes,
            content = content,
        )
    }
}
