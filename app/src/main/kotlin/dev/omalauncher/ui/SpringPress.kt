package dev.omalauncher.ui

import androidx.compose.ui.preferredFrameRate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

@Composable
fun Modifier.springPress(
    source: InteractionSource,
    grow: Float = 1.14f,
): Modifier {
    val pressed by source.collectIsPressedAsState()
    var lifted by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (pressed) {
            lifted = true
        } else if (lifted) {
            delay(LIFTED_MS)
            lifted = false
        }
    }
    val x by animateFloatAsState(if (lifted) grow else 1f, spring(dampingRatio = 0.6f, stiffness = 250f), label = "press across")
    val y by animateFloatAsState(if (lifted) grow else 1f, spring(dampingRatio = 0.7f, stiffness = 250f), label = "press along")
    return preferredFrameRate(PEAK_RATE).graphicsLayer {
        scaleX = x
        scaleY = y
    }
}

private const val LIFTED_MS = 120L
