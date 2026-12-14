package dev.droidoller

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal val Accent = Color(0xFF87E6DF)
internal val AccentInk = Color(0xFF062724)
internal val AccentContainer = Color(0xFF153A3D)
internal val Ink = Color(0xFF000000)
internal val Panel = Color(0xFF0D1318)
internal val PanelAlt = Color(0xFF17232A)
internal val Line = Color(0xFF2C3B44)
internal val Outline = Color(0xFF7B8F9A)
internal val TextBright = Color(0xFFF1F6F7)
internal val TextMuted = Color(0xFFADBDC6)
internal val Notice = Color(0xFFF0BC83)
internal val Corner = RoundedCornerShape(16.dp)
internal val ActionCorner = RoundedCornerShape(10.dp)

internal val nexusColors = darkColorScheme(
    primary = Accent,
    onPrimary = AccentInk,
    primaryContainer = AccentContainer,
    onPrimaryContainer = Accent,
    secondary = Accent,
    onSecondary = AccentInk,
    secondaryContainer = AccentContainer,
    onSecondaryContainer = Accent,
    background = Ink,
    onBackground = TextBright,
    surface = Panel,
    onSurface = TextBright,
    surfaceVariant = PanelAlt,
    onSurfaceVariant = TextMuted,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = Panel,
    surfaceContainer = PanelAlt,
    surfaceContainerHigh = Color(0xFF1E2B33),
    surfaceContainerHighest = Color(0xFF27363F),
    outline = Outline,
    outlineVariant = Line,
    inverseSurface = TextBright,
    inverseOnSurface = Panel,
    inversePrimary = Color(0xFF165453),
    error = Color(0xFFF7A39F),
    onError = Color(0xFF4A1718),
    errorContainer = Color(0xFF452227),
    onErrorContainer = Color(0xFFFFDAD7),
)

@Composable
internal fun NexusPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = Corner,
        border = BorderStroke(1.dp, Line),
        content = content,
    )
}

@Composable
internal fun SelectionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = ActionCorner,
        colors = FilterChipDefaults.filterChipColors(
            labelColor = TextMuted,
            selectedLabelColor = Accent,
            selectedContainerColor = AccentContainer,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = Outline,
            selectedBorderColor = Accent,
        ),
    )
}
