package dev.omalauncher.theme

/**
 * The fork's own style.toml settings (deploy), kept out of [Style] so merges from upstream stay clean. [StyleFile.ALL]
 * lists [ICONS] right after `icons.monochrome`, so defaults.toml writes one `[icons]` table.
 */
object ForkStyle {
    /** [ICON_SHAPE]'s values. */
    const val SHAPE_SYSTEM = "system"
    const val SHAPE_CIRCLE = "circle"
    const val SHAPE_SQUIRCLE = "squircle"

    const val FADE = "fade"
    const val SLIDE = "slide"

    val ICON_PACK =
        Setting.Name(
            "icons.pack",
            "An icon pack's package name (one made for Nova, ADW, Apex, GO and the like): it draws the app icons it has. Unset: every app's own icon.",
        )
    val ICON_SIZE = Setting.Number("icons.size", 1.0, 0.5..1.5, "How big app icons draw in the drawer, on home and in menus: 0.8 small, 1 normal, 1.25 large.")
    val ICON_SHAPE =
        ChoiceSetting(
            "icons.shape",
            SHAPE_SYSTEM,
            listOf(SHAPE_SYSTEM, SHAPE_CIRCLE, SHAPE_SQUIRCLE),
            "Cuts every app icon to a shape: \"system\" leaves them as they come, \"circle\" or \"squircle\".",
        )
    val ICON_BACKDROP = Setting.Flag("icons.backdrop", true, "Adaptive icons on their backdrop, as they come; false draws only their logo.")
    val ICON_GRAYSCALE = Setting.Flag("icons.grayscale", false, "App icons drained of their colors.")
    val ICON_TINT =
        TintSetting(
            "icons.tint",
            "Recolors app icons, keeping their light and shade: \"none\", a theme color (accent, red, color4, …, following the theme) or \"#rrggbb\".",
        )
    val ICON_TINT_BOTTOM =
        TintSetting(
            "icons.tint-bottom",
            "With icons.tint, shades app icons in a gradient from icons.tint at their top to this at their bottom; \"none\" keeps one color.",
        )
    val HOME_LABELS = Setting.Flag("icons.home-labels", true, "App names under their icons on home, where a cell is tall enough; false draws icons alone, bigger.")
    val DRAWER_LABELS = Setting.Flag("icons.drawer-labels", true, "App names under their icons in the app drawer (android.drawer's labels).")

    val PAGE_BACKGROUNDS =
        Setting.Choice(
            "home.page-backgrounds",
            FADE,
            listOf(FADE, SLIDE),
            "How a home page's own background (layout.toml's background) changes to the next page's while swiping: \"fade\" crossfades them, \"slide\" moves each image with its page. Pages showing the same image don't change either way.",
        )

    const val COLORS_THEME = "theme"
    const val COLORS_PHONE = "phone"
    const val COLORS_CUSTOM = "custom"
    val COLORS =
        ChoiceSetting(
            "colors.source",
            COLORS_THEME,
            listOf(COLORS_THEME, COLORS_PHONE, COLORS_CUSTOM),
            "Where the launcher's, its widgets' and the terminals' colors come from: \"theme\" the Omarchy theme's own, \"phone\" Android's palette (Material You, Android 12 and later), \"custom\" a Material palette built from colors.seed. With the last two the theme gives only its backgrounds, and light or dark follows the phone.",
        )
    val COLOR_SEED = SeedSetting("colors.seed", "The color \"custom\" builds its palette from: \"#rrggbb\".")
    val PALETTE: List<Setting<*>> = listOf(COLORS, COLOR_SEED)

    const val GLASS_LIQUID = "liquid"
    const val GLASS_MATERIAL = "material"
    val GLASS =
        ChoiceSetting(
            "widgets.glass",
            GLASS_LIQUID,
            listOf(GLASS_LIQUID, GLASS_MATERIAL),
            "What widgets.liquid-glass is made of: \"liquid\" clear, like iOS, or \"material\" a beveled slab in the palette's container color, widgets.opacity strong (0.75 is a good one), that splits light at its edge.",
        )

    val ICONS: List<Setting<*>> = listOf(ICON_PACK, ICON_SIZE, ICON_SHAPE, ICON_BACKDROP, ICON_GRAYSCALE, ICON_TINT, ICON_TINT_BOTTOM, HOME_LABELS, DRAWER_LABELS)
}

/** One of [options], as text. */
class ChoiceSetting(
    key: String,
    default: String,
    val options: List<String>,
    doc: String,
) : Setting<String>(key, default, doc) {
    override fun decode(value: Any): String {
        val v = (value as? String)?.trim()?.lowercase()
        require(v != null && v in options) { "takes ${options.joinToString(", ") { "\"$it\"" }}" }
        return v
    }
}

/** A color to tint with, [ColorSpec.NONE] by default: a theme color's name or #rrggbb ("theme" reads as the accent). */
class TintSetting(
    key: String,
    doc: String,
) : Setting<String>(key, ColorSpec.NONE, doc) {
    override fun decode(value: Any): String {
        val v = (value as? String)?.trim()?.lowercase()
        require(v != null && ColorSpec.isValid(v, noneAllowed = true)) { "takes \"none\", a theme color (accent, red, color4, …) or \"#rrggbb\"" }
        return v
    }
}

class SeedSetting(
    key: String,
    doc: String,
) : Setting<String?>(key, null, doc) {
    override fun decode(value: Any): String {
        val v = (value as? String)?.trim()?.lowercase()
        require(v != null && v.startsWith("#") && ColorSpec.isValid(v, noneAllowed = false)) { "takes \"#rrggbb\"" }
        return v
    }
}

/** How big app icons draw (style.toml's icons.size), as a multiple of each place's own size. */
val LauncherStyle.iconScale get() = style[ForkStyle.ICON_SIZE].toFloat()

/** App names under their icons on home, where a cell is tall enough. */
val LauncherStyle.homeLabels get() = style[ForkStyle.HOME_LABELS]

/** App names under their icons in the drawer; android.drawer passes it on as `labels`. */
val LauncherStyle.drawerLabels get() = style[ForkStyle.DRAWER_LABELS]
