package dev.omalauncher.ui

import androidx.compose.ui.preferredFrameRate
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.util.VelocityTracker1D
import androidx.compose.ui.platform.LocalWindowInfo
import dev.omalauncher.anim.OwnBack
import dev.omalauncher.theme.Palette
import dev.omalauncher.ui.home.reducedMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Stable
class PageSlides<T : Any>(
    private val scope: CoroutineScope,
    private val still: () -> Boolean,
) {
    private val away = mutableStateMapOf<T, Animatable<Float, *>>()
    internal var side by mutableIntStateOf(1)

    internal fun of(page: T): Animatable<Float, *>? = away[page]

    internal fun put(
        page: T,
        opened: Boolean,
    ) = away.getOrPut(page) { Animatable(if (opened && !still()) 1f else 0f) }

    internal fun forget(page: T) = away.remove(page)

    fun close(
        page: T,
        velocity: Float = 0f,
        gone: () -> Unit,
    ) {
        val slide = away[page]
        if (slide == null || still()) return gone()
        scope.launch {
            slide.animateTo(1f, SETTLE, velocity)
            gone()
        }
    }

    internal fun back(
        page: T,
        velocity: Float,
    ) {
        scope.launch { of(page)?.animateTo(0f, SETTLE, velocity) }
    }

    internal companion object {
        val SETTLE = spring<Float>(dampingRatio = 0.95f, stiffness = 320f, visibilityThreshold = 0.002f)
    }
}

@Composable
fun <T : Any> rememberPageSlides(): PageSlides<T> {
    val scope = rememberCoroutineScope()
    val still = reducedMotion()
    val holder = remember { booleanArrayOf(still) }.also { it[0] = still }
    return remember { PageSlides(scope) { holder[0] } }
}

@Composable
fun <T : Any> SlidingPages(
    slides: PageSlides<T>,
    pages: List<T>,
    onGone: (T) -> Unit,
    content: @Composable (index: Int, page: T) -> Unit,
) {
    val width = LocalWindowInfo.current.containerSize.width.coerceAtLeast(1)
    val opened = remember { booleanArrayOf(false) }
    val top = pages.lastOrNull()
    PredictiveBackHandler(enabled = pages.size > 1) { events ->
        val page = top ?: return@PredictiveBackHandler events.collect { }
        val slide = slides.of(page)
        val speed = VelocityTracker1D(isDataDifferential = false)
        var from = Float.NaN
        val caught = slide?.value ?: 0f
        try {
            events.collect { event ->
                if (from.isNaN()) {
                    from = event.touchX
                    slides.side = if (event.swipeEdge == BackEventCompat.EDGE_RIGHT) -1 else 1
                }
                val moved = ((event.touchX - from) * slides.side / width + caught).coerceIn(0f, 1f)
                speed.addDataPoint(event.frameTimeMillis, moved)
                slide?.snapTo(moved)
            }
            slides.close(page, speed.calculateVelocity()) { onGone(page) }
        } catch (e: CancellationException) {
            slides.back(page, speed.calculateVelocity())
            throw e
        }
    }
    DisposableEffect(pages.size > 1) {
        OwnBack.plays = pages.size > 1
        onDispose { OwnBack.plays = false }
    }
    Box(Modifier.fillMaxSize()) {
        pages.forEachIndexed { i, page ->
            key(page) {
                val slide = slides.put(page, opened[0] && i > 0)
                val over = pages.getOrNull(i + 1)
                LaunchedEffect(page) { slide.animateTo(0f, PageSlides.SETTLE) }
                DisposableEffect(page) { onDispose { slides.forget(page) } }
                Box(
                    Modifier
                        .fillMaxSize()
                        .preferredFrameRate(PEAK_RATE)
                        .graphicsLayer {
                            val covered = over?.let { slides.of(it) }?.let { 1f - it.value } ?: 0f
                            translationX = (slide.value - covered * PARALLAX) * size.width * slides.side
                            alpha = if (covered >= 1f) 0f else 1f
                        }.drawWithContent {
                            drawContent()
                            val covered = over?.let { slides.of(it) }?.let { 1f - it.value } ?: 0f
                            if (covered > 0f) drawRect(Color.Black, alpha = DIM * covered.coerceAtMost(1f))
                        }.background(Palette.background),
                ) { content(i, page) }
            }
        }
    }
    opened[0] = true
}

const val PEAK_RATE = 120f
private const val PARALLAX = 0.3f
private const val DIM = 0.22f
