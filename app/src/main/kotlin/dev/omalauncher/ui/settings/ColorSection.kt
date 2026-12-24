package dev.omalauncher.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.materialkolor.hct.Hct
import dev.omalauncher.R
import dev.omalauncher.theme.ColorSpec
import dev.omalauncher.theme.ForkStyle
import dev.omalauncher.theme.MaterialColors
import dev.omalauncher.theme.Palette
import dev.omalauncher.theme.StyleStore
import dev.omalauncher.theme.ThemePalette
import dev.omalauncher.theme.hexColor
import dev.omalauncher.theme.phoneColorsSupported
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.PEAK_RATE
import dev.omalauncher.ui.PanelPadding
import dev.omalauncher.ui.TextDialog
import dev.omalauncher.ui.bleed
import dev.omalauncher.ui.keyStepped
import dev.omalauncher.ui.springPress
import kotlinx.coroutines.launch

@Composable
internal fun ColorSection(style: StyleStore) {
    val sources =
        listOfNotNull(
            ForkStyle.COLORS_THEME to R.string.style_theme,
            (ForkStyle.COLORS_PHONE to R.string.colors_phone).takeIf { phoneColorsSupported },
            ForkStyle.COLORS_CUSTOM to R.string.colors_custom,
        )
    val source = style.style[ForkStyle.COLORS]
    Heading(R.string.colors_title)
    StyleOption(R.string.colors_source, sources.map { stringResource(it.second) }, sources.indexOfFirst { it.first == source }) { i ->
        val now = MaterialColors.hex(Palette.accent.toArgb())
        style.update { s -> s.with(ForkStyle.COLORS, sources[i].first).let { if (it[ForkStyle.COLOR_SEED] == null && sources[i].first == ForkStyle.COLORS_CUSTOM) it.with(ForkStyle.COLOR_SEED, now) else it } }
    }
    when (source) {
        ForkStyle.COLORS_PHONE -> OptionHint(stringResource(R.string.colors_phone_hint), Modifier.padding(bottom = 4.dp))
        ForkStyle.COLORS_CUSTOM -> SeedPicker(style.style[ForkStyle.COLOR_SEED]) { seed -> style.update { it.with(ForkStyle.COLOR_SEED, seed) } }
    }
}

internal class SeedColor(
    val hue: Float,
    val strength: Float,
    exact: Int? = null,
) {
    val argb: Int by lazy { exact ?: Hct.from(hue.toDouble(), strength * strongest(hue), SEED_TONE).toInt() }

    val hex get() = MaterialColors.hex(argb)

    fun hued(at: Float) = SeedColor(at.coerceIn(0f, 1f) * FULL_TURN, strength)

    fun strengthened(at: Float) = SeedColor(hue, at.coerceIn(0f, 1f))

    companion object {
        const val SEED_TONE = 65.0
        const val FULL_TURN = 359.9f

        fun of(color: Color): SeedColor = Hct.fromInt(color.toArgb()).let { SeedColor(it.hue.toFloat(), (it.chroma / strongest(it.hue.toFloat())).toFloat().coerceIn(0f, 1f), color.toArgb()) }

        fun strongest(hue: Float) = Hct.from(hue.toDouble(), 200.0, SEED_TONE).chroma
    }
}

@Composable
private fun SeedPicker(
    seed: String?,
    onPick: (String) -> Unit,
) {
    val saved = hexColor(seed) ?: Palette.accent
    var color by remember { mutableStateOf(SeedColor.of(saved)) }
    var shown by remember { mutableStateOf(seed) }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(seed) {
        if (seed != shown) color = SeedColor.of(saved)
        shown = seed
    }

    fun drop() {
        shown = color.hex
        onPick(color.hex)
    }
    LazyRow(
        Modifier.bleed(PanelPadding).padding(vertical = 4.dp),
        contentPadding = PaddingValues(horizontal = PanelPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(SEEDS, key = { it }) { hex -> SeedDot(hexColor(hex) ?: Palette.accent, hex, selected = hex == seed) { onPick(hex) } }
        item { HexDot(own = saved.takeIf { seed !in SEEDS }) { typing = true } }
    }
    ColorBar(R.string.colors_hue, color.hue / SeedColor.FULL_TURN, HUES, { Color(color.argb) }, ::drop) { color = color.hued(it) }
    val strengths = remember(color.hue) { List(6) { Color(color.strengthened(it / 5f).argb) } }
    ColorBar(R.string.colors_saturation, color.strength, strengths, { Color(color.argb) }, ::drop) { color = color.strengthened(it) }
    SeedPreview(color)
    if (typing) {
        TextDialog(
            stringResource(R.string.colors_custom),
            seed.orEmpty(),
            stringResource(R.string.fork_style_tint_set),
            hint = "#rrggbb",
            onDismiss = { typing = false },
        ) { text ->
            typing = false
            val hex = "#" + text.trim().removePrefix("#").lowercase()
            if (ColorSpec.isValid(hex, noneAllowed = false)) onPick(hex)
        }
    }
}

@Composable
private fun SeedDot(
    color: Color,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val ring = Palette.foreground
    val on by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 400f), label = "seed ring")
    Spacer(
        Modifier
            .springPress(source, 1.12f)
            .size(44.dp)
            .clickable(source, null, onClick = onClick)
            .semantics {
                contentDescription = name
                this.selected = selected
            }.drawBehind { drawDot(color, ring, on) },
    )
}

private fun DrawScope.drawDot(
    color: Color,
    ring: Color,
    on: Float,
) {
    val r = size.minDimension / 2
    val line = 2.5.dp.toPx()
    drawCircle(color, r - on * 2 * line)
    if (on > 0f) drawCircle(ring.copy(alpha = on.coerceIn(0f, 1f)), r - line / 2, style = Stroke(line))
}

@Composable
private fun HexDot(
    own: Color?,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val face = own ?: Palette.foreground.copy(alpha = 0.12f)
    val ring = Palette.foreground
    Box(
        Modifier
            .springPress(source, 1.12f)
            .size(44.dp)
            .clickable(source, null, onClick = onClick)
            .drawBehind { drawDot(face, ring, if (own != null) 1f else 0f) },
        contentAlignment = Alignment.Center,
    ) { BasicText("#", style = Mono.copy(color = if (own != null) Color.Black else Palette.foreground)) }
}

@Composable
private fun SeedPreview(color: SeedColor) {
    val light = Palette.isLight
    val palette = remember(color, light) { ThemePalette(MaterialColors.ofSeed(Color(color.argb)).theme(light)) }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).height(52.dp).background(palette.container, CircleShape).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
            BasicText(color.hex, style = Mono.copy(color = palette.onContainer), softWrap = false)
        }
        Box(Modifier.size(80.dp, 52.dp).background(palette.accent, CircleShape), contentAlignment = Alignment.Center) {
            BasicText(stringResource(R.string.style_preview), style = Mono.copy(color = palette.background), softWrap = false)
        }
    }
}

@Composable
private fun ColorBar(
    @StringRes label: Int,
    value: Float,
    stops: List<Color>,
    knob: () -> Color,
    onDrop: () -> Unit,
    onMove: (Float) -> Unit,
) {
    val name = stringResource(label)
    val at by rememberUpdatedState(value)
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    val lag = remember { Animatable(0f) }
    var held by remember { mutableStateOf(false) }
    val lift by animateFloatAsState(if (held) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 400f), label = "bar lift")
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun jump(to: Float) {
        val from = at + lag.value
        move(to)
        scope.launch {
            lag.snapTo(from - to)
            lag.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        BasicText(name, style = Mono.copy(color = Palette.muted))
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .semantics {
                    contentDescription = name
                    progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f)
                    setProgress { to ->
                        move(to.coerceIn(0f, 1f))
                        drop()
                        true
                    }
                }.keyStepped(vertical = false) { by, fine ->
                    move((at + by / (if (fine) 100f else 20f)).coerceIn(0f, 1f))
                    drop()
                    true
                }.pointerInput(Unit) {
                    val knobWidth = KNOB.toPx()

                    fun under(x: Float) = ((x - knobWidth / 2) / (size.width - knobWidth)).coerceIn(0f, 1f)
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        held = true
                        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        if (drag == null) {
                            held = false
                            if (currentEvent.changes.any { it.pressed || it.isConsumed }) return@awaitEachGesture
                            jump(under(down.position.x))
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            drop()
                            return@awaitEachGesture
                        }
                        jump(under(drag.position.x))
                        horizontalDrag(drag.id) { change ->
                            change.consume()
                            move(under(change.position.x))
                        }
                        held = false
                        drop()
                    }
                }.preferredFrameRate(PEAK_RATE)
                .drawBehind { drawBar((at + lag.value).coerceIn(0f, 1f), lift, stops, knob()) },
        )
    }
}

private fun DrawScope.drawBar(
    at: Float,
    lift: Float,
    stops: List<Color>,
    knob: Color,
) {
    val track = TRACK.toPx()
    val top = (size.height - track) / 2
    val r = KNOB.toPx() / 2
    drawRoundRect(Brush.horizontalGradient(stops, r, size.width - r), Offset(0f, top), size.copy(height = track), CornerRadius(track / 2))
    val center = Offset(r + at * (size.width - 2 * r), size.height / 2)
    val grown = r * (1f + 0.22f * lift)
    drawCircle(Color.Black.copy(alpha = 0.18f), grown + 1.dp.toPx(), center)
    drawCircle(Color.White, grown, center)
    drawCircle(knob, grown - 4.dp.toPx(), center)
}

private val TRACK = 20.dp
private val KNOB = 32.dp
private val SEEDS = listOf("#3f6fd8", "#009688", "#4caf50", "#ffc107", "#ff7043", "#e91e63", "#7e57c2", "#8e8e93")
private val HUES = List(25) { Color(Hct.from(it * SeedColor.FULL_TURN / 24.0, 200.0, SeedColor.SEED_TONE).toInt()) }
