package dev.omalauncher.theme

import androidx.annotation.StringRes
import dev.omalauncher.R

enum class Look(
    @StringRes val label: Int,
    private val shape: Shape,
) {
    LiquidGlass(
        R.string.look_liquid_glass,
        Shape(corners = 1.5, gapsIn = 10.0, gapsOut = 12.0, opacity = 0.1, glass = Glass.Liquid, icons = ForkStyle.SHAPE_SQUIRCLE, bareApps = true, font = Style.SANS_FONT, animation = "ios", terminal = 0.75),
    ),
    MaterialGlass(
        R.string.look_material_glass,
        Shape(corners = 2.0, gapsIn = 8.0, gapsOut = 12.0, opacity = 0.75, glass = Glass.Material, icons = ForkStyle.SHAPE_CIRCLE, bareApps = true, font = Style.SANS_FONT, animation = "pixel", terminal = 0.85),
    ),
    Fold(
        R.string.look_fold,
        Shape(corners = 0.5, gapsIn = 4.0, gapsOut = 4.0, opacity = 0.1, glass = Glass.Liquid, icons = ForkStyle.SHAPE_SQUIRCLE, font = Style.SANS_FONT, animation = "ios", pageTurn = "curl", wrap = true, screenBorder = 1.0, terminal = 0.75),
    ),
    Vision(
        R.string.look_vision,
        Shape(corners = 2.0, gapsIn = 12.0, gapsOut = 16.0, opacity = 0.22, glass = Glass.Liquid, icons = ForkStyle.SHAPE_CIRCLE, bareApps = true, font = Style.SANS_FONT, animation = "fade", terminal = 0.6),
    ),
    OneUi(
        R.string.look_one_ui,
        Shape(corners = 1.6, gapsIn = 10.0, gapsOut = 12.0, opacity = 0.6, glass = Glass.Frost, icons = ForkStyle.SHAPE_SQUIRCLE, bareApps = true, font = Style.SANS_FONT, animation = "oneui"),
    ),
    Material(
        R.string.look_material,
        Shape(corners = 1.75, gapsIn = 8.0, gapsOut = 12.0, opacity = 0.96, icons = ForkStyle.SHAPE_CIRCLE, bareApps = true, font = Style.SANS_FONT, animation = "pixel"),
    ),
    Nothing(
        R.string.look_nothing,
        Shape(corners = 1.4, gapsIn = 8.0, gapsOut = 10.0, opacity = 1.0, icons = ForkStyle.SHAPE_CIRCLE, grayscale = true, pixels = true, animation = "fade"),
    ),
    Hyprland(
        R.string.look_hyprland,
        Shape(corners = 0.6, gapsIn = 8.0, gapsOut = 14.0, opacity = 0.6, glass = Glass.Frost, border = 2.0, borderColor = "accent", screenBorder = 2.0, animation = "coloros", terminal = 0.85),
    ),
    Omarchy(R.string.look_omarchy, Shape()),
    ;

    val corners get() = shape.corners
    val gap get() = shape.gapsIn
    val edge get() = shape.gapsOut
    val opacity get() = shape.opacity
    val border get() = shape.border
    val borderColor get() = shape.borderColor
    val glass get() = shape.glass
    val roundIcons get() = shape.icons == ForkStyle.SHAPE_CIRCLE
    val bareApps get() = shape.bareApps

    fun dress(style: Style): Style =
        style
            .with(Style.CORNER_SCALE, shape.corners)
            .with(Style.GAPS_IN, shape.gapsIn)
            .with(Style.GAPS_OUT, shape.gapsOut)
            .with(Style.TILE_OPACITY, shape.opacity)
            .with(Style.TILE_FROST, shape.glass == Glass.Frost)
            .with(Style.TILE_LIQUID, shape.glass == Glass.Liquid || shape.glass == Glass.Material)
            .with(ForkStyle.GLASS, if (shape.glass == Glass.Material) ForkStyle.GLASS_MATERIAL else ForkStyle.GLASS_LIQUID)
            .with(Style.TILE_BORDER_WIDTH, shape.border)
            .with(Style.TILE_BORDER, shape.borderColor)
            .with(Style.SCREEN_GAPS_OUT, shape.gapsOut.coerceAtMost(8.0))
            .with(Style.SCREEN_BORDER_WIDTH, shape.screenBorder)
            .with(Style.SCREEN_WRAP, shape.wrap)
            .with(Style.KEYBAR_GAPS_OUT, shape.gapsOut.coerceAtMost(8.0))
            .with(Style.KEYBAR_BORDER_WIDTH, shape.border)
            .with(Style.APP_TILES, !shape.bareApps)
            .with(Style.PAGE_TURN, shape.pageTurn)
            .with(Style.ICON_STYLE, if (shape.pixels) Style.PIXEL_ICONS else Style.SMOOTH_ICONS)
            .with(Style.MONOCHROME_ICONS, false)
            .with(ForkStyle.ICON_SHAPE, shape.icons)
            .with(ForkStyle.ICON_GRAYSCALE, shape.grayscale)
            .with(Style.FONT, shape.font)
            .with(Style.ANIMATION_STYLE, shape.animation)
            .with(Style.TERMINAL_OPACITY, shape.terminal)

    fun putOn(style: Style): Style {
        val from = style[ForkStyle.COLORS]
        val colors =
            when {
                glass == Glass.Material -> if (from == ForkStyle.COLORS_THEME) ForkStyle.COLORS_PHONE else from
                style[ForkStyle.GLASS] == ForkStyle.GLASS_MATERIAL -> ForkStyle.COLORS_THEME
                else -> from
            }
        return if (isWorn(style)) style else dress(style).with(ForkStyle.COLORS, colors)
    }

    fun isWorn(style: Style) = dress(style) == style

    enum class Glass { None, Frost, Liquid, Material }

    private class Shape(
        val corners: Double = Style.CORNER_SCALE.default,
        val gapsIn: Double = Style.GAPS_IN.default,
        val gapsOut: Double = Style.GAPS_OUT.default,
        val opacity: Double = Style.TILE_OPACITY.default,
        val glass: Glass = Glass.None,
        val border: Double = if (corners == Style.CORNER_SCALE.default) Style.TILE_BORDER_WIDTH.default else 0.0,
        val borderColor: String = Style.TILE_BORDER.default,
        val screenBorder: Double = border,
        val wrap: Boolean = Style.SCREEN_WRAP.default,
        val icons: String = ForkStyle.ICON_SHAPE.default,
        val bareApps: Boolean = !Style.APP_TILES.default,
        val grayscale: Boolean = ForkStyle.ICON_GRAYSCALE.default,
        val pixels: Boolean = false,
        val font: String = Style.FONT.default,
        val animation: String = Style.ANIMATION_STYLE.default,
        val pageTurn: String = Style.PAGE_TURN.default,
        val terminal: Double = Style.TERMINAL_OPACITY.default,
    )
}
