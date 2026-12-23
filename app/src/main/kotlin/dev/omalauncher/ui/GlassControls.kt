package dev.omalauncher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import dev.omalauncher.theme.LauncherStyle
import dev.omalauncher.theme.Palette
import kotlinx.coroutines.launch

val roundControls get() = LauncherStyle.cornerScale >= 1f

@Composable
fun GlassSwitch(
    on: Boolean,
    description: String,
    onChange: (Boolean) -> Unit,
) {
    val at = remember { Animatable(if (on) 1f else 0f) }
    var held by remember { mutableStateOf(false) }
    val lift by animateFloatAsState(if (held) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 250f), label = "switch lift")
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val now by rememberUpdatedState(on)
    val change by rememberUpdatedState(onChange)
    LaunchedEffect(on) { at.animateTo(if (on) 1f else 0f, SETTLE) }
    Box(
        Modifier
            .size(64.dp, 28.dp)
            .semantics {
                role = Role.Switch
                contentDescription = description
                toggleableState = ToggleableState(on)
                onClick {
                    change(!now)
                    true
                }
            }.pointerInput(Unit) {
                val travel = (TRACK - KNOB - INSET * 2).toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    held = true
                    val from = at.value
                    val speed = VelocityTracker().apply { addPointerInputChange(down) }
                    var moved = 0f
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, over -> c.consume(); moved = over }
                    if (drag == null) {
                        held = false
                        if (currentEvent.changes.none { it.pressed } && !currentEvent.changes.any { it.isConsumed }) {
                            haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
                            change(!now)
                        }
                        return@awaitEachGesture
                    }
                    horizontalDrag(drag.id) { c ->
                        moved += c.positionChange().x
                        speed.addPointerInputChange(c)
                        c.consume()
                        scope.launch { at.snapTo((from + moved / travel).coerceIn(0f, 1f)) }
                    }
                    held = false
                    val velocity = speed.calculateVelocity().x / travel
                    val next = at.value + velocity * PROJECTION > 0.5f
                    scope.launch { at.animateTo(if (next) 1f else 0f, SETTLE, velocity) }
                    if (next != now) {
                        haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
                        change(next)
                    }
                }
            }.preferredFrameRate(PEAK_RATE).drawBehind { drawSwitch(at.value, lift, Palette.foreground, Palette.accent) },
    )
}

private fun DrawScope.drawSwitch(
    at: Float,
    lift: Float,
    off: Color,
    on: Color,
) {
    drawRoundRect(lerp(off.copy(alpha = 0.22f), on, at.coerceIn(0f, 1f)), cornerRadius = CornerRadius(size.height / 2))
    val inset = INSET.toPx()
    val w = KNOB.toPx()
    val h = size.height - 2 * inset
    val grownW = w * (1 + 0.22f * lift)
    val grownH = h * (1 + 0.35f * lift)
    val x = inset + at * (size.width - w - 2 * inset) - (grownW - w) / 2
    drawRoundRect(Color.White.copy(alpha = 1f - 0.25f * lift.coerceIn(0f, 1f)), Offset(x, (size.height - grownH) / 2), Size(grownW, grownH), CornerRadius(grownH / 2))
}

@Composable
fun GlassSegments(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val spans = remember(options) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val left = remember(options) { Animatable(Float.NaN) }
    val width = remember(options) { Animatable(0f) }
    var held by remember { mutableStateOf(false) }
    val lift by animateFloatAsState(if (held) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 250f), label = "segment lift")
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val pick by rememberUpdatedState(onSelect)
    val span = spans[selected]
    LaunchedEffect(span) {
        if (span == null) return@LaunchedEffect
        if (left.value.isNaN()) {
            left.snapTo(span.first)
            width.snapTo(span.second)
            return@LaunchedEffect
        }
        launch { left.animateTo(span.first, SETTLE) }
        width.animateTo(span.second, SETTLE)
    }
    Box(Modifier.horizontalScroll(rememberScrollState())) {
        Row(
            Modifier
                .background(Palette.foreground.copy(alpha = 0.12f), CircleShape)
                .padding(INSET)
                .preferredFrameRate(PEAK_RATE)
                .drawBehind {
                    if (left.value.isNaN()) return@drawBehind
                    val grow = 1f + 0.12f * lift
                    val w = width.value * (1f + 0.05f * lift)
                    val h = size.height * grow
                    drawRoundRect(Palette.accent, Offset(left.value - (w - width.value) / 2, (size.height - h) / 2), Size(w, h), CornerRadius(h / 2))
                }.pointerInput(options) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val from = left.value
                        if (from.isNaN() || down.position.x !in from..from + width.value) return@awaitEachGesture
                        held = true
                        val speed = VelocityTracker().apply { addPointerInputChange(down) }
                        var moved = 0f
                        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, over -> c.consume(); moved = over }
                        if (drag != null) {
                            val last = size.width - width.value
                            horizontalDrag(drag.id) { c ->
                                moved += c.positionChange().x
                                speed.addPointerInputChange(c)
                                c.consume()
                                scope.launch { left.snapTo((from + moved).coerceIn(0f, last.coerceAtLeast(0f))) }
                            }
                            val velocity = speed.calculateVelocity().x
                            val middle = left.value + width.value / 2 + velocity * PROJECTION
                            val next = spans.minByOrNull { (_, s) -> kotlin.math.abs(s.first + s.second / 2 - middle) }
                            if (next != null) {
                                scope.launch { left.animateTo(next.value.first, SETTLE, velocity) }
                                scope.launch { width.animateTo(next.value.second, SETTLE) }
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                pick(next.key)
                            }
                        }
                        held = false
                    }
                },
        ) {
            options.forEachIndexed { i, option ->
                BasicText(
                    option,
                    Modifier
                        .onPlaced { spans[i] = it.positionInParent().x to it.size.width.toFloat() }
                        .selectable(i == selected, interactionSource = null, indication = null, role = Role.RadioButton) { pick(i) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    style = Mono.copy(color = if (i == selected) Palette.background else Palette.foreground),
                    softWrap = false,
                )
            }
        }
    }
}

private val TRACK = 64.dp
private val KNOB = 38.dp
private val INSET = 2.dp
private const val PROJECTION = 0.12f
private val SETTLE = spring<Float>(dampingRatio = 0.75f, stiffness = 420f)
