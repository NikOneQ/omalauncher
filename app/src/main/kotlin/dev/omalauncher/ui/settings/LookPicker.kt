package dev.omalauncher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.omalauncher.R
import dev.omalauncher.theme.ForkStyle
import dev.omalauncher.theme.LauncherStyle
import dev.omalauncher.theme.Look
import dev.omalauncher.theme.MaterialColors
import dev.omalauncher.theme.Palette
import dev.omalauncher.theme.StyleStore
import dev.omalauncher.theme.ThemePalette
import dev.omalauncher.ui.GlassBackdropHost
import dev.omalauncher.ui.LocalGlassBackdrop
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.PanelPadding
import dev.omalauncher.ui.TextSize
import dev.omalauncher.ui.bleed
import dev.omalauncher.ui.liquidGlass
import dev.omalauncher.theme.liquidGlassSupported
import dev.omalauncher.ui.materialGlass
import dev.omalauncher.ui.rememberGlassBackdrop
import dev.omalauncher.ui.springPress
import java.io.File

@Composable
internal fun LookPicker(
    style: StyleStore,
    background: File?,
) {
    Heading(R.string.look_title)
    val worn = Look.entries.firstOrNull { it.isWorn(style.style) }
    LazyRow(
        Modifier.bleed(PanelPadding),
        state = rememberLazyListState(worn?.ordinal ?: 0),
        contentPadding = PaddingValues(horizontal = PanelPadding, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(Look.entries, key = { it.name }) { look -> LookCard(look, look == worn, background) { style.update(look::putOn) } }
    }
    BasicText(stringResource(R.string.look_hint), Modifier.padding(top = 4.dp, bottom = 4.dp), style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small))
}

@Composable
private fun LookCard(
    look: Look,
    worn: Boolean,
    background: File?,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val outline = RoundedCornerShape((18 * look.corners.coerceAtMost(1.0)).dp)
    Column(
        Modifier.width(132.dp).springPress(source, 1.035f).clickable(source, null, onClick = onClick).semantics { selected = worn },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.86f)
                .border(if (worn) 2.dp else 1.dp, if (worn) Palette.accent else Palette.border, outline)
                .padding(3.dp)
                .clip(outline),
        ) { Miniature(look, background) }
        BasicText(
            stringResource(look.label),
            Modifier.padding(top = 6.dp),
            style = Mono.copy(color = if (worn) Palette.accent else Palette.foreground, fontSize = TextSize.Small),
            maxLines = 1,
        )
    }
}

@Composable
private fun Miniature(
    look: Look,
    background: File?,
) {
    val backdrop = rememberGlassBackdrop()
    GlassBackdropHost(backdrop) {
        Box(Modifier.fillMaxSize().background(Palette.surface)) { background?.let { FileImage(it, Modifier.fillMaxSize()) } }
    }
    val gap = (look.gap * SCALE).dp
    CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
        Column(Modifier.fillMaxSize().padding((look.edge * SCALE).dp), verticalArrangement = Arrangement.spacedBy(gap)) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Pane(look, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(2) { row ->
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) { repeat(2) { App(look, row * 2 + it, Modifier.weight(1f).fillMaxHeight()) } }
                    }
                }
            }
            Pane(look, Modifier.fillMaxWidth().weight(0.6f))
            Pane(look, Modifier.fillMaxWidth().height(18.dp))
        }
    }
}

@Composable
private fun Pane(
    look: Look,
    modifier: Modifier,
) {
    val radius = (16 * look.corners * SCALE).toFloat()
    val shape = RoundedCornerShape(radius.dp)
    val material = look.glass == Look.Glass.Material
    val tint = (if (material) phoneContainer() else Palette.background).copy(alpha = look.opacity.toFloat())
    val glass =
        when {
            material && liquidGlassSupported -> Modifier.materialGlass(tint) { radius }
            look.glass == Look.Glass.Liquid && liquidGlassSupported -> Modifier.liquidGlass { radius }
            look.glass != Look.Glass.None -> Modifier.background(Palette.foreground.copy(alpha = 0.18f), shape)
            else -> Modifier
        }
    val line = if (look.borderColor == "accent") Palette.accent else Palette.border
    Box(modifier.then(glass).background(if (material && liquidGlassSupported) Color.Transparent else tint, shape).then(if (look.border > 0) Modifier.border(1.dp, line, shape) else Modifier))
}

@Composable
private fun phoneContainer(): Color {
    if (LauncherStyle.style[ForkStyle.COLORS] != ForkStyle.COLORS_THEME) return Palette.container
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(configuration) { MaterialColors.phone(context)?.let(::ThemePalette) }?.container ?: Palette.container
}

@Composable
private fun App(
    look: Look,
    index: Int,
    modifier: Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!look.bareApps) Pane(look, Modifier.fillMaxSize())
        val color = listOf(Palette.accent, Palette.green, Palette.red, Palette.foreground)[index % 4]
        val side: Dp = if (look.bareApps) 20.dp else 13.dp
        Box(Modifier.width(side).aspectRatio(1f).background(if (look == Look.Nothing) Color.Gray else color, if (look.roundIcons) CircleShape else RoundedCornerShape(if (look.corners > 0) side * 0.28f else 0.dp)))
    }
}

private const val SCALE = 0.5
