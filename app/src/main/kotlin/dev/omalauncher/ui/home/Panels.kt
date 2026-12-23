package dev.omalauncher.ui.home

import dev.omalauncher.ui.PEAK_RATE
import androidx.compose.ui.preferredFrameRate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import dev.omalauncher.Runtime
import dev.omalauncher.widgets.render.LocalInputFocus
import dev.omalauncher.widgets.lang.Null
import dev.omalauncher.widgets.render.WidgetScreen
import dev.omalauncher.theme.Palette
import dev.omalauncher.ui.holdsKeys

@Composable
internal fun UpPanel(
    runtime: Runtime,
    state: LauncherState,
    name: String,
    hidden: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val inst = runtime.widgets.panelInstance(name)?.second ?: return
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(inst, hidden) {
        snapshotFlow { hidden() }.collect { closed ->
            when {
                !closed -> runtime.refreshApps()
                // Compose keeps focus in what's composed but hidden.
                focused -> focusManager.clearFocus(force = true)
            }
        }
    }
    val bar = remember(state) { { state.query } }
    if (inst.query !== bar) inst.query = bar
    DisposableEffect(inst, bar) { onDispose { if (inst.query === bar) inst.query = { "" } } }
    // The drawer opens on every app again, as Niagara's does: the letter picked on drawer.owl's rail goes as it closes.
    // A panel without that state is left as it is.
    DisposableEffect(inst) { onDispose { inst.setState(RAIL_LETTER, Null) } }
    val keyboard = LocalSoftwareKeyboardController.current
    val pull = rememberDrawerPull(state) { keyboard?.hide() }
    CompositionLocalProvider(LocalInputFocus provides true) {
        WidgetScreen(
            inst,
            modifier
                .fillMaxSize()
                .onFocusChanged { focused = it.hasFocus }
                .nestedScroll(pull)
                .pointerInput(state) { detectTapGestures { state.close() } },
            hidden,
        )
    }
}

@Composable
internal fun PulledPanel(
    runtime: Runtime,
    state: LauncherState,
) {
    val name = state.pulled ?: return
    val inst =
        runtime.widgets.panelInstance(name)?.second ?: run {
            LaunchedEffect(name) { state.closePull() }
            return
        }
    val height = screenHeightPx()
    CompositionLocalProvider(LocalInputFocus provides true) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = state.pull.value
                    // ModulateAlpha: no full-screen offscreen buffer each frame.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .background(Palette.background.copy(alpha = inst.panelOpacity()))
                .pullSwipe(state)
                .holdsKeys()
                .safeDrawingPadding()
                .preferredFrameRate(PEAK_RATE)
                .graphicsLayer {
                    alpha = state.pull.value
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    translationY = -(1f - state.pull.value) * height
                },
        ) {
            WidgetScreen(inst, Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun PanelPreview(inst: dev.omalauncher.widgets.runtime.WidgetInstance) {
    Box(Modifier.fillMaxSize().background(Palette.background).safeDrawingPadding()) {
        WidgetScreen(inst, Modifier.fillMaxSize())
    }
}

/** The state drawer.owl keeps its rail's letter in (this fork's). */
private const val RAIL_LETTER = "railLetter"
