package dev.droidoller

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    @Test fun activeTextMeetsNormalTextContrast() = with(nexusColors) {
        assertContrast("app chrome", onBackground, background, 4.5f)
        assertContrast("card copy", onSurface, surface, 4.5f)
        assertContrast("secondary labels", onSurfaceVariant, surface, 4.5f)
        assertContrast("menu items", onSurface, surfaceContainer, 4.5f)
        assertContrast("menu labels", onSurfaceVariant, surfaceContainer, 4.5f)
        assertContrast("selected chip", onSecondaryContainer, secondaryContainer, 4.5f)
        assertContrast("primary action", onPrimary, primary, 4.5f)
        assertContrast("error", error, surface, 4.5f)
        assertContrast("snackbar", inverseOnSurface, inverseSurface, 4.5f)
    }

    @Test fun controlBoundariesAndSwitchStatesAreVisible() = with(nexusColors) {
        assertContrast("control outline", outline, surface, 3f)
        assertContrast("off switch thumb", onSurfaceVariant, surfaceContainer, 3f)
        assertContrast("on switch thumb", onPrimary, primary, 3f)
    }

    private fun assertContrast(label: String, foreground: Color, background: Color, minimum: Float) {
        val first = foreground.luminance()
        val second = background.luminance()
        val ratio = (maxOf(first, second) + .05f) / (minOf(first, second) + .05f)
        assertTrue("$label contrast is $ratio:1, expected at least $minimum:1", ratio >= minimum)
    }
}
