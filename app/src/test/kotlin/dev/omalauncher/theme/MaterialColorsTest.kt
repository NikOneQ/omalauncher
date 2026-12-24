package dev.omalauncher.theme

import androidx.compose.ui.graphics.Color
import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MaterialColorsTest {
    private val seeds = listOf("#3f6fd8", "#009688", "#4caf50", "#ffc107", "#ff7043", "#e91e63", "#7e57c2", "#8e8e93", "#000000", "#ffffff")

    private fun themes() = seeds.flatMap { seed -> listOf(true, false).map { light -> seed to MaterialColors.ofSeed(hexColor(seed)!!).theme(light) } }

    private fun Map<String, String>.contrast(
        text: String,
        on: String,
    ) = contrast(hexColor(getValue(text))!!, hexColor(getValue(on))!!)

    @Test fun textReadsOnWhatItStandsOn() {
        for ((seed, colors) in themes()) {
            val name = "$seed ${colors["mode"]}"
            assertTrue(name, colors.contrast("foreground", "background") >= 7f)
            assertTrue(name, colors.contrast("foreground", "lighter_background") >= 4.5f)
            assertTrue(name, colors.contrast("on_container", "container") >= 4.5f)
            assertTrue(name, colors.contrast("accent", "background") >= 4.5f)
            for (ink in listOf("red", "green", "yellow", "blue", "magenta", "cyan", "dark_foreground")) assertTrue("$name $ink", colors.contrast(ink, "background") >= 4.5f)
        }
    }

    @Test fun everyColorAThemeHasIsThere() {
        val nord = ThemeColors.resolve(mapOf("background" to "#2e3440", "foreground" to "#d8dee9", "accent" to "#81a1c1", "red" to "#bf616a"))
        for ((seed, colors) in themes()) {
            assertEquals(seed, emptySet<String>(), nord.keys - colors.keys)
            for ((key, value) in colors) if (key != "mode" && key != "theme_type") assertTrue("$key = $value", hexColor(value) != null)
        }
    }

    @Test fun theAccentKeepsThePickedHue() {
        for (seed in seeds.take(7)) {
            val picked = Hct.fromInt(hexColor(seed)!!.toArgbInt()).hue
            for (light in listOf(true, false)) {
                val accent = Hct.fromInt(hexColor(MaterialColors.ofSeed(hexColor(seed)!!).theme(light)["accent"])!!.toArgbInt()).hue
                val apart = abs(picked - accent).let { minOf(it, 360 - it) }
                assertTrue("$seed: $picked became $accent", apart < 6)
            }
        }
    }

    @Test fun aGrayStaysGray() {
        val rgb = ThemeColors.rgb(MaterialColors.ofSeed(Color(0xFF808080)).theme(light = false).getValue("accent"))
        assertTrue(rgb.max() - rgb.min() <= 2)
    }

    @Test fun whatIsWrittenForLinuxReadsBackTheSame() {
        val colors = MaterialColors.ofSeed(hexColor("#ff7043")!!).theme(light = false)
        assertEquals(colors, ThemeColors.resolve(ThemeColors.parse(ThemeColors.write(colors))))
    }

    @Test fun aSeedIsAColorInHex() {
        val table = mapOf<String, Any>("colors.source" to "custom", "colors.seed" to "#FF7043")
        val read = StyleFile.decode(table)
        assertEquals(emptyList<String>(), read.problems)
        assertEquals("#ff7043", read.style[ForkStyle.COLOR_SEED])
        for (bad in listOf("red", "theme", "#ff70", "none")) assertEquals(bad, 1, StyleFile.decode(mapOf("colors.seed" to bad)).problems.size)
    }

    @Test fun pickingAThemeBringsItsColorsBack() {
        val phone = Style().with(ForkStyle.COLORS, ForkStyle.COLORS_PHONE)
        assertEquals(ForkStyle.COLORS_THEME, phone.withTheme("nord")[ForkStyle.COLORS])
    }

    private fun Color.toArgbInt() = (value shr 32).toInt()
}
