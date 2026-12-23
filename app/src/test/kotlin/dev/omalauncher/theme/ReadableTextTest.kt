package dev.omalauncher.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadableTextTest {
    @Test
    fun secondaryTextIsReadableInTokyoNight() {
        val palette = ThemePalette(emptyMap())
        assertTrue(contrast(palette.muted, palette.surface) >= 4.5f)
        assertTrue(contrast(palette.muted, palette.surface) < contrast(palette.foreground, palette.surface))
        assertEquals(Color(0xFF565F89), palette.themeMuted)
    }

    @Test
    fun aColorThatIsReadableStays() {
        val color = Color(0xFF9AA5CE)
        assertEquals(color, readable(color, Color(0xFF1A1B26), Color.White))
    }

    @Test
    fun textStandsOutFromTheBrightestGlass() {
        val palette = ThemePalette(emptyMap())
        val brightest = Color(0.5f, 0.5f, 0.5f)
        assertTrue(contrast(palette.glassForeground, brightest) >= 3f)
        assertTrue(contrast(palette.glassMuted, brightest) >= 2f)
        assertTrue(contrast(palette.glassMuted, brightest) < contrast(palette.glassForeground, brightest))
    }

    @Test
    fun aThemeWithFaintTextKeepsTheTwoApart() {
        val muted = readable(Color(0xFF333333), Color(0xFF222222), Color(0xFF555555))
        assertTrue(muted != Color(0xFF555555))
    }
}
