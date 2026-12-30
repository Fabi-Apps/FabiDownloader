package com.fabian.downloader.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import android.app.Activity
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalContext

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

import com.fabian.downloader.configs.Config

// ---------------------------------------------------------------------------
// FabiColors System
// ---------------------------------------------------------------------------

data class FabiColors(
    val background: Color,
    val card: Color,
    val cardSecondary: Color,
    val border: Color,
    val accent: Color,
    val accentDim: Color,
    val accentGlow: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textDisabled: Color,
    val error: Color,
    val errorDim: Color,
    val success: Color,
    val amber: Color,
    val sheet: Color,
)

private val DarkFabiColors = FabiColors(
    background = Bg,
    card = Card,
    cardSecondary = Card2,
    border = Border,
    accent = Accent,
    accentDim = AccentDim,
    accentGlow = AccentGlow,
    textPrimary = White,
    textSecondary = Gray1,
    textMuted = Gray2,
    textDisabled = Gray3,
    error = Red,
    errorDim = RedDim,
    success = Green,
    amber = Amber,
    sheet = Sheet,
)

private val LightFabiColors = FabiColors(
    background = Color(0xFFF8FAFC),
    card = Color(0xFFFFFFFF),
    cardSecondary = Color(0xFFF1F5F9),
    border = Color(0xFFE2E8F0),
    accent = Color(0xFF007B8F),
    accentDim = Color(0xFF007B8F).copy(alpha = 0.12f),
    accentGlow = Color(0xFF007B8F).copy(alpha = 0.24f),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    textDisabled = Color(0xFF94A3B8),
    error = Red,
    errorDim = RedDim,
    success = Green,
    amber = Amber,
    sheet = Color(0xFFFFFFFF),
) 

val LocalFabiColors = staticCompositionLocalOf { DarkFabiColors }

val MaterialTheme.fabiColors: FabiColors
    @Composable
    @ReadOnlyComposable
    get() = LocalFabiColors.current

private val DarkColorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Bg,
    primaryContainer = AccentDim,
    onPrimaryContainer = Accent,
    secondary = Accent,
    onSecondary = Bg,
    background = Bg,
    onBackground = White,
    surface = Card,
    onSurface = White,
    surfaceVariant = Card2,
    onSurfaceVariant = Gray1,
    outline = Border,
    error = Red,
    onError = White,
    errorContainer = RedDim,
    onErrorContainer = Red
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF007B8F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF007B8F).copy(alpha = 0.14f),
    onPrimaryContainer = Color(0xFF005C6B),
    secondary = Color(0xFF1D4ED8),
    onSecondary = Color.White,
    tertiary = Color(0xFF0F766E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Red,
    onError = Color.White,
    errorContainer = Red.copy(alpha = 0.12f),
    onErrorContainer = Color(0xFF991B1B)
)

@Composable
fun MyApplicationTheme(
    themePreference: String = com.fabian.downloader.configs.Config.THEME_SYSTEM,
    dynamicColor: Boolean = true,
    accentColorName: String = com.fabian.downloader.configs.Config.ACCENT_ELECTRIC_BLUE,
    amoledMode: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // FIX: la preferencia se guarda con claves canónicas ("light"/"dark"/"system").
    // Antes sólo se comparaban los literales legados en español ("Claro"/"Oscuro"),
    // de modo que el modo elegido en Ajustes nunca se aplicaba.
    val darkTheme = when (themePreference) {
        com.fabian.downloader.configs.Config.THEME_LIGHT, "Claro" -> false
        com.fabian.downloader.configs.Config.THEME_DARK, "Oscuro" -> true
        else -> isSystemInDarkTheme()
    }
    
    // Choose accent base
    val selectedAccent = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        null // Will use dynamic
    } else {
        when (accentColorName) {
            Config.ACCENT_EMERALD_GREEN, "emerald_green", "Verde Esmeralda", "Изумрудно-зеленый" -> AccentGreen
            Config.ACCENT_ROYAL_PURPLE, "royal_purple", "Púrpura Real", "Королевский пурпурный" -> AccentPurple
            Config.ACCENT_SUNSET_ORANGE, "sunset_orange", "Naranja Sunset", "Закатно-оранжевый" -> AccentOrange
            Config.ACCENT_HOT_PINK, "hot_pink", "Rosa Hot", "Ярко-розовый" -> AccentPink
            Config.ACCENT_STEEL_GRAY, "steel_gray", "Gris Acero", "Стальной серый" -> AccentSteel
            Config.ACCENT_ELECTRIC_BLUE, "electric_blue", "Azul Eléctrico", "Электрический синий" -> AccentBlue
            else -> AccentBlue
        }
    }

    var colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> {
            if (selectedAccent != null) {
                val onAccent = if (selectedAccent.luminance() > 0.5f) Color(0xFF0A0A0C) else Color.White
                DarkColorScheme.copy(
                    primary = selectedAccent,
                    onPrimary = onAccent,
                    secondary = selectedAccent,
                    onSecondary = onAccent,
                    primaryContainer = selectedAccent.copy(alpha = 0.16f),
                    onPrimaryContainer = selectedAccent
                )
            } else DarkColorScheme
        }
        else -> {
            if (selectedAccent != null) {
                val lightAccent = if (selectedAccent.luminance() > 0.55f) {
                    Color(
                        red = selectedAccent.red * 0.62f,
                        green = selectedAccent.green * 0.62f,
                        blue = selectedAccent.blue * 0.62f,
                        alpha = 1f
                    )
                } else {
                    selectedAccent
                }
                val onAccent = if (lightAccent.luminance() > 0.5f) Color(0xFF0F172A) else Color.White
                LightColorScheme.copy(
                    primary = lightAccent,
                    onPrimary = onAccent,
                    secondary = lightAccent,
                    onSecondary = onAccent
                )
            } else LightColorScheme
        }
    }

    if (darkTheme && amoledMode) {
        colorScheme = colorScheme.copy(
            background = Color.Black,
            surface = Color.Black
        )
    }

    val effectiveAccent = colorScheme.primary

    val baseFabiColors = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) {
            DarkFabiColors.copy(
                background = colorScheme.background,
                card = colorScheme.surface,
                cardSecondary = colorScheme.surfaceVariant,
                border = colorScheme.outline.copy(alpha = 0.3f),
                accent = effectiveAccent,
                accentDim = effectiveAccent.copy(alpha = 0.15f),
                accentGlow = effectiveAccent.copy(alpha = 0.25f),
                textPrimary = colorScheme.onBackground,
                textSecondary = colorScheme.onSurfaceVariant,
                sheet = colorScheme.surface
            )
        } else {
            LightFabiColors.copy(
                background = colorScheme.background,
                card = colorScheme.surface,
                cardSecondary = colorScheme.surfaceVariant,
                border = colorScheme.outline.copy(alpha = 0.3f),
                accent = effectiveAccent,
                accentDim = effectiveAccent.copy(alpha = 0.15f),
                accentGlow = effectiveAccent.copy(alpha = 0.25f),
                textPrimary = colorScheme.onBackground,
                textSecondary = colorScheme.onSurfaceVariant,
                sheet = colorScheme.surface
            )
        }
    } else if (darkTheme) {
        DarkFabiColors.copy(
            accent = effectiveAccent,
            accentDim = effectiveAccent.copy(alpha = 0.12f),
            accentGlow = effectiveAccent.copy(alpha = 0.22f)
        )
    } else {
        LightFabiColors.copy(
            accent = effectiveAccent,
            accentDim = effectiveAccent.copy(alpha = 0.12f),
            accentGlow = effectiveAccent.copy(alpha = 0.20f)
        )
    }

    val fabiColors = if (darkTheme && amoledMode) {
        baseFabiColors.copy(
            background = Color.Black,
            card = Color(0xFF070708),
            cardSecondary = Color(0xFF101012),
            border = Color(0xFF1E1E24),
            sheet = Color(0xFF050506)
        )
    } else baseFabiColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity
            val window = activity?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalFabiColors provides fabiColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = ExpressiveShapes,
            content = content
        )
    }
}
