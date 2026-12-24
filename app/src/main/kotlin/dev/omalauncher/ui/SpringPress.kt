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
import dev.omalauncher.theme.LauncherStyle
import kotlinx.coroutines.delay

@Composable
fun Modifier.springPress(
    source: InteractionSource,
    grow: Float = 1.14f,
): Modifier {
    val pressed by source.collectIsPressedAsState()
    var lifted by remember { mutableStateOf(false) }
    val material = LauncherStyle.materialTiles
    LaunchedEffect(pressed) {
        if (pressed) {
            lifted = true
        } else if (lifted) {
            delay(if (material) MATERIAL_LIFTED_MS else LIFTED_MS)
            lifted = false
        }
    }
    if (material) {
        val scale by animateFloatAsState(if (lifted) grow.coerceAtMost(MATERIAL_GROWTH) else 1f, spring(dampingRatio = 0.8f, stiffness = 200f), label = "material press")
        return preferredFrameRate(PEAK_RATE).graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    }
    val x by animateFloatAsState(if (lifted) grow else 1f, spring(dampingRatio = 0.6f, stiffness = 250f), label = "press across")
    val y by animateFloatAsState(if (lifted) grow else 1f, spring(dampingRatio = 0.7f, stiffness = 250f), label = "press along")
    return preferredFrameRate(PEAK_RATE).graphicsLayer {
        scaleX = x
        scaleY = y
    }
}

@Composable
fun pressedCorner(
    source: InteractionSource,
    rest: Float,
    heightDp: Float,
): () -> Float {
    if (!LauncherStyle.materialTiles) return { rest }
    val pressed by source.collectIsPressedAsState()
    val corner = animateFloatAsState(if (pressed) MaterialGlass.pressedCorner(heightDp) else rest, spring(dampingRatio = 0.6f, stiffness = 800f), label = "material corner")
    return { corner.value }
}

private const val LIFTED_MS = 120L
private const val MATERIAL_LIFTED_MS = 140L
private const val MATERIAL_GROWTH = 1.12f
