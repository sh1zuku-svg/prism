package com.lampa.nativeapp.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ColorScheme
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import com.lampa.nativeapp.data.model.AccentPalette
import com.lampa.nativeapp.ui.i18n.LocalStrings
import com.lampa.nativeapp.ui.i18n.stringsFor

private fun buildTvColorScheme(accentPalette: AccentPalette): ColorScheme {
    val (primary, onPrimary, primaryContainer, onPrimaryContainer, secondary) = when (accentPalette) {
        AccentPalette.CINEMA_CRIMSON -> listOf(
            Color(0xFFFFB4AB), Color(0xFF690005), Color(0xFF93000A), Color(0xFFFFDAD6), Color(0xFFE7BDB8)
        )
        AccentPalette.OCEAN_BLUE -> listOf(
            Color(0xFFA8C7FA), Color(0xFF003062), Color(0xFF0842A0), Color(0xFFD3E3FD), Color(0xFFBCC7DC)
        )
        AccentPalette.EMERALD -> listOf(
            Color(0xFF7ADAD0), Color(0xFF003733), Color(0xFF00504A), Color(0xFF97F7EC), Color(0xFFB1CCC8)
        )
        AccentPalette.VIOLET -> listOf(
            Color(0xFFD0BCFF), Color(0xFF381E72), Color(0xFF4F378B), Color(0xFFEADDFF), Color(0xFFCCC2DC)
        )
        else -> listOf(
            Color(0xFFF5B841), Color(0xFF422C00), Color(0xFF5F4100), Color(0xFFFFDEA6), Color(0xFFD9C4A0)
        )
    }

    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = Color(0xFF1A1B20),
        background = Color(0xFF0B0C10),
        onBackground = Color(0xFFECEAEF),
        surface = Color(0xFF11131A),
        onSurface = Color(0xFFECEAEF),
        surfaceVariant = Color(0xFF1D202B),
        onSurfaceVariant = Color(0xFFB8B9C4),
        border = Color(0xFF3B3F4F)
    )
}

@Composable
fun PrismTvTheme(
    accentPalette: AccentPalette,
    appLanguage: String = "ru",
    content: @Composable () -> Unit
) {
    val tvColors = buildTvColorScheme(accentPalette)
    val strings = stringsFor(appLanguage)
    val m3Dark = androidx.compose.material3.darkColorScheme(
        primary = tvColors.primary,
        onPrimary = tvColors.onPrimary,
        primaryContainer = tvColors.primaryContainer,
        onPrimaryContainer = tvColors.onPrimaryContainer,
        secondary = tvColors.secondary,
        background = tvColors.background,
        onBackground = tvColors.onBackground,
        surface = tvColors.surface,
        onSurface = tvColors.onSurface,
        surfaceVariant = tvColors.surfaceVariant,
        onSurfaceVariant = tvColors.onSurfaceVariant,
        surfaceContainerLowest = Color(0xFF0B0C10),
        surfaceContainerLow = Color(0xFF11131A),
        surfaceContainer = Color(0xFF151822),
        surfaceContainerHigh = Color(0xFF1D202B),
        surfaceContainerHighest = Color(0xFF252936),
        outline = Color(0xFF3B3F4F)
    )

    CompositionLocalProvider(LocalStrings provides strings) {
        androidx.compose.material3.MaterialTheme(colorScheme = m3Dark) {
            MaterialTheme(
                colorScheme = tvColors,
                content = content
            )
        }
    }
}
