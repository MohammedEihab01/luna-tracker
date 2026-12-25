package com.luna.cycletracker.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luna.cycletracker.model.CyclePhase
import com.luna.cycletracker.model.ThemeMode

// Warm Cotton Paper (Light)
private val PaperBackground = Color(0xFFF7F3EC)
private val PaperSurface = Color(0xFFFDFBF7)
private val PaperSurfaceVariant = Color(0xFFEFE9DE)
private val PaperOutline = Color(0xFFD8D0C2)
private val PaperOutlineVariant = Color(0xFFE4DDD0)
private val TerracottaRose = Color(0xFFB85D5B)
private val TerracottaContainer = Color(0xFFF4DFDD)
private val OnTerracottaContainer = Color(0xFF5D2625)
private val Sage = Color(0xFF6E8375)
private val SageContainer = Color(0xFFDFE7E1)
private val OnSageContainer = Color(0xFF283A2E)
private val WarmOchre = Color(0xFFC48F5A)
private val WarmOchreContainer = Color(0xFFF5E7D6)
private val OnWarmOchreContainer = Color(0xFF573B1C)
private val Ink = Color(0xFF2C2623)
private val MutedInk = Color(0xFF6E655E)

// Soft Night Journal (Dark)
private val NightBackground = Color(0xFF1C1A18)
private val NightSurface = Color(0xFF262320)
private val NightSurfaceVariant = Color(0xFF302C28)
private val NightOutline = Color(0xFF4B453E)
private val NightOutlineVariant = Color(0xFF3B3630)
private val DustyRose = Color(0xFFD98A87)
private val DustyRoseContainer = Color(0xFF4D2E2D)
private val OnDustyRoseContainer = Color(0xFFF8DFDE)
private val MutedSage = Color(0xFF8FA897)
private val MutedSageContainer = Color(0xFF2B3B31)
private val OnMutedSageContainer = Color(0xFFDAE7DE)
private val WarmSand = Color(0xFFD9AA77)
private val WarmSandContainer = Color(0xFF473623)
private val OnWarmSandContainer = Color(0xFFF6E4CE)
private val CreamInk = Color(0xFFEAE3D9)
private val MutedCreamInk = Color(0xFFA89F94)

private val LightColors = lightColorScheme(
    primary = TerracottaRose,
    onPrimary = Color(0xFFFFFBF9),
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = OnTerracottaContainer,
    secondary = Sage,
    onSecondary = Color(0xFFFDFBF7),
    secondaryContainer = SageContainer,
    onSecondaryContainer = OnSageContainer,
    tertiary = WarmOchre,
    onTertiary = Color(0xFFFFFBF7),
    tertiaryContainer = WarmOchreContainer,
    onTertiaryContainer = OnWarmOchreContainer,
    background = PaperBackground,
    onBackground = Ink,
    surface = PaperSurface,
    onSurface = Ink,
    surfaceVariant = PaperSurfaceVariant,
    onSurfaceVariant = MutedInk,
    outline = PaperOutline,
    outlineVariant = PaperOutlineVariant,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = Color(0xFFFAF6F0),
    surfaceContainer = PaperSurfaceVariant,
    surfaceContainerHigh = Color(0xFFEAE2D5),
    surfaceContainerHighest = Color(0xFFE2D9CA)
)

private val DarkColors = darkColorScheme(
    primary = DustyRose,
    onPrimary = Color(0xFF2F1716),
    primaryContainer = DustyRoseContainer,
    onPrimaryContainer = OnDustyRoseContainer,
    secondary = MutedSage,
    onSecondary = Color(0xFF19271E),
    secondaryContainer = MutedSageContainer,
    onSecondaryContainer = OnMutedSageContainer,
    tertiary = WarmSand,
    onTertiary = Color(0xFF332312),
    tertiaryContainer = WarmSandContainer,
    onTertiaryContainer = OnWarmSandContainer,
    background = NightBackground,
    onBackground = CreamInk,
    surface = NightSurface,
    onSurface = CreamInk,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = MutedCreamInk,
    outline = NightOutline,
    outlineVariant = NightOutlineVariant,
    surfaceContainerLowest = Color(0xFF181614),
    surfaceContainerLow = Color(0xFF221F1D),
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceVariant,
    surfaceContainerHighest = Color(0xFF38332E)
)

@Composable
fun LunaTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    MaterialTheme(
        colorScheme = if (isDark) DarkColors else LightColors,
        typography = LunaTypography,
        content = content
    )
}

@Composable
fun phaseAccentColor(phase: CyclePhase): Color {
    return when (phase) {
        CyclePhase.MENSTRUAL -> MaterialTheme.colorScheme.primary
        CyclePhase.FOLLICULAR -> MaterialTheme.colorScheme.secondary
        CyclePhase.OVULATORY -> MaterialTheme.colorScheme.tertiary
        CyclePhase.LUTEAL -> MaterialTheme.colorScheme.onSurfaceVariant
        CyclePhase.UNKNOWN -> MaterialTheme.colorScheme.outline
    }
}

@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    contentPadding: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val border = BorderStroke(1.dp, borderColor)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content
            )
        }
    }
}
