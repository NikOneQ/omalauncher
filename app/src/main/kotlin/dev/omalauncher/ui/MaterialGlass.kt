package dev.omalauncher.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min

internal object MaterialGlass {
    private const val BLUR_DP = 2f
    private const val STRENGTH_DP = 38f
    private const val ABERRATION_DP = 12f

    private class Edge(
        val height: Float,
        val bevel: Float,
        val extrusion: Float,
    )

    private val EDGES = listOf(Edge(32f, 6f, 2.5f), Edge(40f, 8f, 3f), Edge(56f, 12f, 4f), Edge(96f, 20f, 6f))

    fun bevel(heightDp: Float) = sized(heightDp, Edge::bevel)

    fun extrusion(heightDp: Float) = sized(heightDp, Edge::extrusion)

    private fun sized(
        heightDp: Float,
        value: (Edge) -> Float,
    ): Float {
        if (heightDp <= EDGES.first().height) return value(EDGES.first())
        val (small, large) = EDGES.zipWithNext().firstOrNull { (_, b) -> heightDp <= b.height } ?: EDGES.takeLast(2).let { it[0] to it[1] }
        val t = (heightDp - small.height) / (large.height - small.height)
        return value(small) + (value(large) - value(small)) * t
    }

    fun pressedCorner(heightDp: Float) =
        when {
            heightDp < 40f -> 8f
            heightDp < 56f -> 12f
            heightDp < 96f -> 16f
            heightDp < 136f -> 20f
            else -> 24f
        }

    fun reach(
        short: Float,
        px: Float,
    ) = 2f * BLUR_DP * px + max((STRENGTH_DP + ABERRATION_DP) * px - short, 0f)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun effect(
        shader: RuntimeShader,
        width: Float,
        height: Float,
        margin: Float,
        corner: Float,
        tint: Color,
        px: Float,
    ): RenderEffect {
        val short = min(width, height)
        shader.setFloatUniform("box", margin, margin, margin + width, margin + height)
        shader.setFloatUniform("radius", corner)
        shader.setFloatUniform("bevel", min(bevel(short / px) * px, max(corner, bevel(0f) * px)))
        shader.setFloatUniform("extrusion", extrusion(short / px) * px)
        shader.setFloatUniform("strength", STRENGTH_DP * px)
        shader.setFloatUniform("aberration", ABERRATION_DP * px)
        shader.setFloatUniform("tint", tint.red, tint.green, tint.blue, tint.alpha)
        val blur = BLUR_DP * px
        return RenderEffect.createChainEffect(
            RenderEffect.createRuntimeShaderEffect(shader, "background"),
            RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP),
        )
    }

    const val SOURCE = """
uniform shader background;
uniform float4 box;
uniform float radius;
uniform float bevel;
uniform float extrusion;
uniform float strength;
uniform float aberration;
uniform float4 tint;

const float EPS = 2.0;

float surface(float d) {
  float t = clamp(d / bevel, 0.0, 1.0);
  return extrusion * sqrt(1.0 - (1.0 - t) * (1.0 - t));
}

half4 main(float2 p) {
  float2 c = 0.5 * (box.xy + box.zw);
  float2 hs = 0.5 * (box.zw - box.xy);
  float2 at = p - c;
  float2 q = abs(at) - hs + float2(radius);
  float d = -(length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius);
  if (d < 0.0) return half4(0.0);
  if (d > bevel + EPS) {
    half3 seen = background.eval(p).rgb;
    return half4(mix(seen, half3(tint.rgb), half(tint.a)), 1.0);
  }
  float2 side = float2(at.x < 0.0 ? -1.0 : 1.0, at.y < 0.0 ? -1.0 : 1.0);
  float2 out2;
  if (q.x > 0.0 && q.y > 0.0) {
    out2 = side * q / max(length(q), 0.0001);
  } else {
    out2 = q.x > q.y ? float2(side.x, 0.0) : float2(0.0, side.y);
  }
  float slope = (surface(d + EPS) - surface(d - EPS)) / (2.0 * EPS);
  float3 n = normalize(float3(out2 * slope, 1.0));
  float3 bent = refract(float3(0.0, 0.0, 1.0), n, 1.0 / 1.5);
  float2 offset = bent.xy * strength;
  float2 split = bent.xy * aberration;
  half3 col;
  col.r = background.eval(p + offset + split).r;
  col.g = background.eval(p + offset).g;
  col.b = background.eval(p + offset - split).b;
  col = mix(col, half3(tint.rgb), half(tint.a));
  float axis = dot(out2, float2(0.70711, 0.70711));
  float rim = (1.0 - n.z) * (0.15 + 0.85 * axis * axis * axis * axis);
  return half4(clamp(col + half3(half(rim)), half3(0.0), half3(1.0)), 1.0);
}
"""
}
