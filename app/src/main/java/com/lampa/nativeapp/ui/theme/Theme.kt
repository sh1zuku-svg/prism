package com.lampa.nativeapp.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.lampa.nativeapp.data.model.AccentPalette
import com.lampa.nativeapp.data.model.ThemeMode

private data class DarkSeedColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val tertiary: Color
)

private fun buildDarkPalette(seed: AccentPalette, amoled: Boolean): ColorScheme {
    val (primary, onPrimary, primaryContainer, onPrimaryContainer, secondary, tertiary) = when (seed) {
        AccentPalette.CINEMA_CRIMSON -> DarkSeedColors(
            Color(0xFFFFB4AB), Color(0xFF690005), Color(0xFF93000A), Color(0xFFFFDAD6),
            Color(0xFFE7BDB8), Color(0xFFE0C38C)
        )
        AccentPalette.OCEAN_BLUE -> DarkSeedColors(
            Color(0xFFA8C7FA), Color(0xFF003062), Color(0xFF0842A0), Color(0xFFD3E3FD),
            Color(0xFFBCC7DC), Color(0xFFD8BEE4)
        )
        AccentPalette.EMERALD -> DarkSeedColors(
            Color(0xFF7ADAD0), Color(0xFF003733), Color(0xFF00504A), Color(0xFF97F7EC),
            Color(0xFFB1CCC8), Color(0xFFB3C8E8)
        )
        AccentPalette.VIOLET -> DarkSeedColors(
            Color(0xFFD0BCFF), Color(0xFF381E72), Color(0xFF4F378B), Color(0xFFEADDFF),
            Color(0xFFCCC2DC), Color(0xFFEFB8C8)
        )
        else -> DarkSeedColors( // LAMPA_AMBER / DYNAMIC fallback
            Color(0xFFF5B841), Color(0xFF422C00), Color(0xFF5F4100), Color(0xFFFFDEA6),
            Color(0xFFD9C4A0), Color(0xFFB4CEA4)
        )
    }

    val bg = if (amoled) Color(0xFF000000) else Color(0xFF111216)
    val surface = if (amoled) Color(0xFF000000) else Color(0xFF111216)
    val surfaceContainer = if (amoled) Color(0xFF0D0E11) else Color(0xFF1C1D22)
    val surfaceContainerHigh = if (amoled) Color(0xFF16181D) else Color(0xFF26282F)

    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        tertiary = tertiary,
        background = bg,
        onBackground = Color(0xFFE6E1E5),
        surface = surface,
        onSurface = Color(0xFFE6E1E5),
        surfaceVariant = surfaceContainerHigh,
        onSurfaceVariant = Color(0xFFC7C5CE),
        surfaceContainerLowest = bg,
        surfaceContainerLow = if (amoled) Color(0xFF08090B) else Color(0xFF17181C),
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = if (amoled) Color(0xFF1E2026) else Color(0xFF30323B),
        outline = Color(0xFF8F8E96),
        outlineVariant = Color(0xFF3B3C44)
    )
}

private fun buildLightPalette(seed: AccentPalette): ColorScheme {
    val (primary, primaryContainer, onPrimaryContainer) = when (seed) {
        AccentPalette.CINEMA_CRIMSON -> Triple(Color(0xFFBA1A1A), Color(0xFFFFDAD6), Color(0xFF410002))
        AccentPalette.OCEAN_BLUE -> Triple(Color(0xFF0B57D0), Color(0xFFD3E3FD), Color(0xFF041E49))
        AccentPalette.EMERALD -> Triple(Color(0xFF006A63), Color(0xFF97F7EC), Color(0xFF00201D))
        AccentPalette.VIOLET -> Triple(Color(0xFF6750A4), Color(0xFFEADDFF), Color(0xFF21005D))
        else -> Triple(Color(0xFF7D5700), Color(0xFFFFDEA6), Color(0xFF271900))
    }
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        background = Color(0xFFFCFCFF),
        surface = Color(0xFFFCFCFF),
        surfaceContainer = Color(0xFFF3F3F7),
        surfaceContainerHigh = Color(0xFFECECF2)
    )
}

val LampaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

val LampaTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun LampaTheme(
    themeMode: ThemeMode,
    useDynamicColor: Boolean,
    accentPalette: AccentPalette,
    appLanguage: String = "ru",
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
    }
    val amoled = themeMode == ThemeMode.AMOLED

    val dynamicReady = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        useDynamicColor &&
        accentPalette == AccentPalette.DYNAMIC

    val colorScheme = when {
        dynamicReady && isDark -> {
            val base = dynamicDarkColorScheme(context)
            if (amoled) base.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0A0A0D),
                surfaceContainer = Color(0xFF101115)
            ) else base
        }
        dynamicReady && !isDark -> dynamicLightColorScheme(context)
        isDark -> buildDarkPalette(accentPalette, amoled)
        else -> buildLightPalette(accentPalette)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    val strings = com.lampa.nativeapp.ui.i18n.stringsFor(appLanguage)
    androidx.compose.runtime.CompositionLocalProvider(
        com.lampa.nativeapp.ui.i18n.LocalStrings provides strings
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LampaTypography,
            shapes = LampaShapes,
            content = content
        )
    }
}
