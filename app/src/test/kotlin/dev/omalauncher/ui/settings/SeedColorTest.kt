package dev.omalauncher.ui.settings

import androidx.compose.ui.graphics.Color
import dev.omalauncher.theme.ThemeColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeedColorTest {
    @Test fun aPickedColorIsKeptAsItIs() {
        for (hex in listOf(0xFFFF7043, 0xFF3F6FD8, 0xFF000000, 0xFFFFFFFF)) assertEquals("#%06x".format(hex and 0xFFFFFF), SeedColor.of(Color(hex)).hex)
    }

    @Test fun theBarsRunFromEndToEnd() {
        val seed = SeedColor.of(Color(0xFFFF7043))
        assertEquals(0f, seed.hued(-1f).hue, 0f)
        assertEquals(SeedColor.FULL_TURN, seed.hued(2f).hue, 0f)
        assertEquals(seed.hue, seed.strengthened(0.5f).hue, 0f)
        val gray = ThemeColors.rgb(seed.strengthened(0f).hex)
        assertTrue(gray.max() - gray.min() <= 2)
    }

    @Test fun aGrayTakesTheHueOnceItHasStrength() {
        val blue = ThemeColors.rgb(SeedColor.of(Color(0xFF808080)).hued(0.75f).strengthened(1f).hex)
        assertTrue(blue.toString(), blue.max() - blue.min() > 60)
    }
}
