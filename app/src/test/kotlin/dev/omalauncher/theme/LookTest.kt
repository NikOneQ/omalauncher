package dev.omalauncher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    @Test fun aLookIsWornOncePutOnAndNoOtherIs() {
        for (look in Look.entries) {
            val worn = look.dress(Style())
            assertEquals(listOf(look), Look.entries.filter { it.isWorn(worn) })
        }
    }

    @Test fun theSquareLookIsHowTheLauncherShips() {
        assertEquals(Style(), Look.Omarchy.dress(Style()))
    }

    @Test fun goingBackToTheSquareLookLeavesNothingOfAnother() {
        for (look in Look.entries) assertEquals(Style(), Look.Omarchy.dress(look.dress(Style())))
    }

    @Test fun aLookKeepsTheThemeAndWallpaper() {
        val own = Style().with(Style.THEME, "nord").with(Style.WALLPAPER, "sea.owl").with(Style.ANIMATION_BACK_STYLE, "follow")
        for (look in Look.entries) {
            val worn = look.dress(own)
            assertEquals("nord", worn[Style.THEME])
            assertEquals("sea.owl", worn[Style.WALLPAPER])
            assertEquals("follow", worn[Style.ANIMATION_BACK_STYLE])
        }
    }

    @Test fun everyValueALookSetsIsOneStyleTomlTakes() {
        for (look in Look.entries) {
            val worn = look.dress(Style())
            val read = StyleFile.decode(Toml.parse(Toml.write(StyleFile.encode(emptyMap(), worn))), Style())
            assertEquals(look.name, emptyList<String>(), read.problems)
            assertTrue(look.name, look.isWorn(read.style))
        }
    }

    @Test fun materialGlassTakesThePhonesColorsAndGivesThemBack() {
        val own = Look.LiquidGlass.dress(Style().with(Style.THEME, "nord"))
        val worn = Look.MaterialGlass.putOn(own)
        assertEquals(ForkStyle.COLORS_PHONE, worn[ForkStyle.COLORS])
        assertTrue(Look.MaterialGlass.isWorn(worn))
        assertEquals(own, Look.LiquidGlass.putOn(worn))
    }

    @Test fun aColorOfOnesOwnStays() {
        val own = Style().with(ForkStyle.COLORS, ForkStyle.COLORS_CUSTOM).with(ForkStyle.COLOR_SEED, "#ff7043")
        assertEquals(ForkStyle.COLORS_CUSTOM, Look.MaterialGlass.putOn(own)[ForkStyle.COLORS])
        assertEquals(ForkStyle.COLORS_CUSTOM, Look.LiquidGlass.putOn(own)[ForkStyle.COLORS])
        assertEquals("#ff7043", Look.Omarchy.putOn(Look.MaterialGlass.putOn(own))[ForkStyle.COLOR_SEED])
    }

    @Test fun aWornLookIsStillWornInOtherColors() {
        val worn = Look.MaterialGlass.putOn(Style())
        for (colors in ForkStyle.COLORS.options) assertTrue(colors, Look.MaterialGlass.isWorn(worn.with(ForkStyle.COLORS, colors)))
    }

    @Test fun aChangeOfOnesOwnTakesTheLookOff() {
        val worn = Look.LiquidGlass.dress(Style())
        assertFalse(Look.LiquidGlass.isWorn(worn.with(Style.GAPS_IN, 3.0)))
    }
}
