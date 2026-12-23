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

    @Test fun aChangeOfOnesOwnTakesTheLookOff() {
        val worn = Look.LiquidGlass.dress(Style())
        assertFalse(Look.LiquidGlass.isWorn(worn.with(Style.GAPS_IN, 3.0)))
    }
}
