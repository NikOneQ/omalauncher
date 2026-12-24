package dev.omalauncher.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.blend.Blend
import com.materialkolor.hct.Hct
import com.materialkolor.palettes.TonalPalette

val phoneColorsSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

class MaterialColors(
    private val accent: (tone: Int) -> Int,
    private val neutral: (tone: Int) -> Int,
    private val variant: (tone: Int) -> Int,
) {
    fun theme(light: Boolean): Map<String, String> {
        val tones = if (light) LIGHT else DARK
        val colors =
            mutableMapOf(
                "mode" to if (light) "light" else "dark",
                "background" to hex(neutral(tones.background)),
                "lighter_background" to hex(neutral(tones.surface)),
                "foreground" to hex(neutral(tones.text)),
                "bright_foreground" to hex(neutral(tones.brightText)),
                "dark_foreground" to hex(variant(tones.quietText)),
                "muted" to hex(variant(tones.line)),
                "accent" to hex(accent(tones.accent)),
                "selection" to hex(accent(tones.container)),
                "selection_foreground" to hex(accent(tones.onContainer)),
                CONTAINER to hex(accent(tones.container)),
                ON_CONTAINER to hex(accent(tones.onContainer)),
            )
        val toward = accent(LIGHT.accent)
        for ((name, hue) in INKS) {
            colors[name] = hex(ink(hue, tones.ink, toward))
            colors["bright_$name"] = hex(ink(hue, tones.brightInk, toward))
        }
        return ThemeColors.resolve(colors)
    }

    private fun ink(
        hue: Double,
        tone: Int,
        toward: Int,
    ) = Blend.harmonize(Hct.from(hue, INK_CHROMA, tone.toDouble()).toInt(), toward)

    private class Tones(
        val background: Int,
        val surface: Int,
        val text: Int,
        val brightText: Int,
        val quietText: Int,
        val line: Int,
        val accent: Int,
        val container: Int,
        val onContainer: Int,
        val ink: Int,
        val brightInk: Int,
    )

    companion object {
        const val CONTAINER = "container"
        const val ON_CONTAINER = "on_container"

        private val DARK = Tones(background = 10, surface = 20, text = 90, brightText = 100, quietText = 60, line = 40, accent = 80, container = 30, onContainer = 90, ink = 75, brightInk = 85)
        private val LIGHT = Tones(background = 99, surface = 95, text = 10, brightText = 0, quietText = 40, line = 80, accent = 40, container = 90, onContainer = 10, ink = 40, brightInk = 30)

        private val INKS = mapOf("red" to 25.0, "orange" to 50.0, "yellow" to 90.0, "green" to 145.0, "cyan" to 200.0, "blue" to 265.0, "magenta" to 335.0)
        private const val INK_CHROMA = 56.0

        private const val ACCENT_CHROMA = 36.0
        private const val NEUTRAL_CHROMA = 6.0
        private const val VARIANT_CHROMA = 8.0
        private const val GRAY_CHROMA = 5.0

        fun of(
            style: Style,
            context: Context,
        ): Map<String, String>? =
            when (style[ForkStyle.COLORS]) {
                ForkStyle.COLORS_PHONE -> phone(context)
                ForkStyle.COLORS_CUSTOM -> hexColor(style[ForkStyle.COLOR_SEED])?.let { ofSeed(it).theme(isLight(resources(context))) }
                else -> null
            }

        fun phone(context: Context): Map<String, String>? {
            if (!phoneColorsSupported) return null
            val resources = resources(context)
            return ofPhone(resources).theme(isLight(resources))
        }

        fun ofSeed(seed: Color): MaterialColors {
            val hct = Hct.fromInt(seed.toArgb())
            val gray = hct.chroma < GRAY_CHROMA

            fun tones(chroma: Double) = TonalPalette.fromHueAndChroma(hct.hue, if (gray) 0.0 else chroma)::tone
            return MaterialColors(tones(maxOf(hct.chroma, ACCENT_CHROMA)), tones(NEUTRAL_CHROMA), tones(VARIANT_CHROMA))
        }

        private fun resources(context: Context): Resources = ((context.applicationContext as? ContextWrapper)?.baseContext ?: context).resources

        private fun isLight(resources: Resources) = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES

        @RequiresApi(Build.VERSION_CODES.S)
        private fun ofPhone(resources: Resources): MaterialColors {
            fun tones(vararg ids: Pair<Int, Int>): (Int) -> Int = ids.toMap().let { byTone -> { tone -> resources.getColor(byTone.getValue(tone), null) } }
            return MaterialColors(
                accent =
                    tones(
                        10 to android.R.color.system_accent1_900,
                        30 to android.R.color.system_accent1_700,
                        40 to android.R.color.system_accent1_600,
                        80 to android.R.color.system_accent1_200,
                        90 to android.R.color.system_accent1_100,
                    ),
                neutral =
                    tones(
                        0 to android.R.color.system_neutral1_1000,
                        10 to android.R.color.system_neutral1_900,
                        20 to android.R.color.system_neutral1_800,
                        90 to android.R.color.system_neutral1_100,
                        95 to android.R.color.system_neutral1_50,
                        99 to android.R.color.system_neutral1_10,
                        100 to android.R.color.system_neutral1_0,
                    ),
                variant =
                    tones(
                        40 to android.R.color.system_neutral2_600,
                        60 to android.R.color.system_neutral2_400,
                        80 to android.R.color.system_neutral2_200,
                    ),
            )
        }

        fun hex(argb: Int) = "#%06x".format(argb and 0xFFFFFF)
    }
}
