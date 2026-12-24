package dev.omalauncher.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.Animatable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.omalauncher.theme.LauncherStyle
import dev.omalauncher.theme.liquidGlassSupported
import dev.omalauncher.theme.Palette
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.min

@Stable
class GlassBackdrop internal constructor(
    val layer: GraphicsLayer,
) {
    var origin by mutableStateOf(Offset.Zero)
        internal set
    var drawn by mutableStateOf(false)
        internal set
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

@Composable
fun GlassBackdropHost(
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { backdrop.origin = it.positionInWindow() }
            .drawWithContent {
                backdrop.layer.record { this@drawWithContent.drawContent() }
                drawLayer(backdrop.layer)
                backdrop.drawn = true
            },
        content = content,
    )
}

fun Modifier.liquidGlass(cornerDp: () -> Float): Modifier = glass(null, cornerDp)

fun Modifier.materialGlass(
    tint: Color,
    cornerDp: () -> Float,
): Modifier = glass(tint, cornerDp)

fun Modifier.pickedGlass(cornerDp: () -> Float): Modifier = if (LauncherStyle.materialTiles) materialGlass(Palette.glass, cornerDp) else liquidGlass(cornerDp)

private fun Modifier.glass(
    tint: Color?,
    cornerDp: () -> Float,
) = if (liquidGlassSupported) then(GlassElement(tint, cornerDp)) else this

private data class GlassElement(
    val tint: Color?,
    val cornerDp: () -> Float,
) : ModifierNodeElement<GlassNode>() {
    override fun create() = GlassNode(tint, cornerDp)

    override fun update(node: GlassNode) {
        node.retint(tint)
        node.cornerDp = cornerDp
        node.invalidateDraw()
    }
}

private class GlassNode(
    private var tint: Color?,
    var cornerDp: () -> Float,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {
    private var glass: GraphicsLayer? = null
    private var shader: RuntimeShader? = null
    private val clip = Path()
    private var fading: Animatable<Color, AnimationVector4D>? = null

    fun retint(next: Color?) {
        val from = tint
        if (next == from) return
        tint = next
        if (next == null || from == null) {
            shader = null
            fading = null
            return
        }
        val fade = fading ?: Animatable(from).also { fading = it }
        coroutineScope.launch { fade.animateTo(next, TINT_FADE) { invalidateDraw() } }
    }

    override fun onAttach() {
        glass = requireGraphicsContext().createGraphicsLayer()
    }

    override fun onDetach() {
        glass?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        glass = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) = invalidateDraw()

    override fun ContentDrawScope.draw() {
        val backdrop = currentValueOf(LocalGlassBackdrop)
        val layer = glass
        if (backdrop == null || layer == null || !backdrop.drawn || size.width < 1f || size.height < 1f || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            drawContent()
            return
        }
        val at = requireLayoutCoordinates().positionInWindow() - backdrop.origin
        val short = min(size.width, size.height)
        val corner = min(cornerDp() * density, short / 2f)
        val color = tint?.let { fading?.value ?: it }
        val blur = BLUR_DP * density
        val margin = ceil(if (color == null) blur * 2f else MaterialGlass.reach(short, density)).toInt()
        val runtime = shader ?: RuntimeShader(if (color == null) SOURCE else MaterialGlass.SOURCE).also { shader = it }
        layer.renderEffect =
            if (color == null) {
                glassEffect(runtime, size.width, size.height, margin.toFloat(), corner, short, blur, density)
            } else {
                MaterialGlass.effect(runtime, size.width, size.height, margin.toFloat(), corner, color, density).asComposeRenderEffect()
            }
        layer.topLeft = IntOffset(-margin, -margin)
        layer.record(IntSize(size.width.toInt() + 2 * margin, size.height.toInt() + 2 * margin)) {
            translate(margin - at.x, margin - at.y) { drawLayer(backdrop.layer) }
        }
        clip.reset()
        clip.addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner)))
        clipPath(clip) { drawLayer(layer) }
        drawContent()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun glassEffect(
        s: RuntimeShader,
        w: Float,
        h: Float,
        margin: Float,
        corner: Float,
        short: Float,
        blur: Float,
        px: Float,
    ): androidx.compose.ui.graphics.RenderEffect {
        s.setFloatUniform("box", margin, margin, margin + w, margin + h)
        s.setFloatUniform("radius", corner)
        s.setFloatUniform("bevel", maxOf(min(short * BEVEL, MAX_BEVEL_DP * px), 2f))
        s.setFloatUniform("bend", BEND)
        s.setFloatUniform("px", px)
        s.setFloatUniform("tone", if (Palette.isLight) -1f else 1f)
        val lens = RenderEffect.createRuntimeShaderEffect(s, "content")
        val soft = RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP)
        return RenderEffect.createChainEffect(lens, soft).asComposeRenderEffect()
    }

    companion object {
        val TINT_FADE = spring<Color>(dampingRatio = 1f, stiffness = 200f)
        const val BLUR_DP = 9f
        const val BEVEL = 0.30f
        const val MAX_BEVEL_DP = 24f
        const val BEND = 2f

        const val SOURCE = """
uniform shader content;
uniform float4 box;
uniform float radius;
uniform float bevel;
uniform float bend;
uniform float px;
uniform float tone;

half3 face(half3 c) {
  half y = dot(c, half3(0.2126, 0.7152, 0.0722));
  return clamp(half3(0.2) + half(0.9) * (half3(y) + half(1.6) * (c - half3(y))), half3(0.0), half3(1.0));
}

half4 main(float2 p) {
  float2 c = 0.5 * (box.xy + box.zw);
  float2 hs = 0.5 * (box.zw - box.xy);
  float2 q = abs(p - c) - (hs - float2(radius));
  float d = -(length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius);
  if (d < 0.0) return half4(0.0);
  float W = bevel;
  float2 s = sign(p - c);
  float2 g;
  if (q.x > 0.0 || q.y > 0.0) {
    float2 qq = max(q, float2(0.0));
    g = s * qq / (length(qq) + 0.0001);
  } else {
    float wx = clamp(1.0 + q.x / W, 0.0, 1.0);
    float wy = clamp(1.0 + q.y / W, 0.0, 1.0);
    float2 v = float2(s.x * wx * wx, s.y * wy * wy);
    g = v / (length(v) + 0.0001);
  }
  float t = clamp(d / W, 0.0, 1.0);
  float pr = 1.0 - t;
  float prof = 1.0 - sqrt(max(1.0 - pr * pr, 0.0));
  float2 n = -g;
  float2 sp = p + n * (prof * bend * W);
  float disp = 0.035 * W * prof * bend;
  half3 col;
  col.r = content.eval(sp + n * disp).r;
  col.g = content.eval(sp).g;
  col.b = content.eval(sp - n * disp).b;
  col = mix(col, face(col), half(0.35));
  col = mix(col, half3(1.0), half(0.04));
  col = col * half(0.46) + half3(tone > 0.0 ? 0.09 : 0.47);
  float facing = clamp(dot(g, float2(-0.707, -0.707)) * 0.5 + 0.5, 0.0, 1.0);
  float rim = 1.0 - smoothstep(0.4 * px, 1.6 * px, d);
  col = mix(col, half3(1.0), half(rim * (0.18 + 0.52 * facing)));
  float lobe = clamp((abs(g.y) - 0.2588) / 0.7412, 0.0, 1.0);
  float key = (1.0 - smoothstep(0.0, 0.6 * px, d)) * lobe;
  col *= half(1.0 - 0.25 * key);
  return half4(col, 1.0);
}
"""
    }
}

