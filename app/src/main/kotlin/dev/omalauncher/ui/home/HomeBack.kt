package dev.omalauncher.ui.home

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.pointer.util.VelocityTracker1D
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException

@Composable
internal fun screenHeightPx(): Float = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }

@Composable
internal fun HomeBack(
    state: LauncherState,
    overlay: () -> (() -> Unit)?,
) {
    val height = screenHeightPx()
    PredictiveBackHandler { events ->
        val closeOverlay = overlay()
        val moving =
            when {
                closeOverlay != null -> null
                state.pulled != null -> state.pull
                state.drawer.value > 0f -> state.drawer
                else -> null
            }
        val from = moving?.value ?: 0f
        val speed = VelocityTracker1D(isDataDifferential = false)
        var start = Float.NaN
        try {
            events.collect { event ->
                if (start.isNaN()) start = event.touchX
                val inward = if (event.swipeEdge == BackEventCompat.EDGE_RIGHT) start - event.touchX else event.touchX - start
                val shown = (from - inward / height).coerceIn(0f, 1f)
                speed.addDataPoint(event.frameTimeMillis, shown)
                moving?.snapTo(shown)
            }
            when {
                closeOverlay != null -> closeOverlay()
                moving === state.pull -> state.closePull(speed.calculateVelocity())
                else -> state.close(speed.calculateVelocity())
            }
        } catch (e: CancellationException) {
            if (moving === state.pull) state.openPulled(speed.calculateVelocity())
            if (moving === state.drawer) state.open(speed.calculateVelocity())
            throw e
        }
    }
}
