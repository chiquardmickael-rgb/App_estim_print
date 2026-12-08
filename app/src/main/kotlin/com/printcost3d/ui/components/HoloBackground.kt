package com.printcost3d.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.printcost3d.ui.theme.HoloColors
import com.printcost3d.ui.theme.LocalHolo
import com.printcost3d.ui.theme.LocalReduceMotion
import kotlin.math.sin

/** Shader AGSL : sol en grille 3D en perspective qui défile, horizon lumineux et particules lentes. */
private const val GRID_SHADER = """
uniform float2 iResolution;
uniform float iTime;
uniform half4 cGrid;
uniform half4 cBg;
uniform half4 cGlow;

float hash(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / iResolution;
    float horizon = 0.58;
    half3 col = cBg.rgb;
    // Lueur de l'horizon
    float glow = exp(-abs(uv.y - horizon) * 9.0);
    col += cGlow.rgb * glow * 0.35;
    // Halo radial en haut
    float2 c = uv - float2(0.5, 0.1);
    col += cGrid.rgb * 0.06 * exp(-dot(c, c) * 6.0);
    if (uv.y > horizon) {
        float y = uv.y - horizon;
        float z = 0.35 / max(y, 0.001);
        float x = (uv.x - 0.5) * z * 1.8;
        float zz = z + iTime * 0.35;
        float gx = abs(fract(x) - 0.5);
        float gz = abs(fract(zz) - 0.5);
        float wx = z * 1.8 / iResolution.x * 1.6;
        float wz = 0.35 / (y * y) / iResolution.y * 1.6;
        float line = max(1.0 - smoothstep(0.0, wx, gx), 1.0 - smoothstep(0.0, wz, gz));
        float fade = smoothstep(0.0, 0.25, y) * (1.0 - smoothstep(0.6, 1.2, y * 2.0)) + smoothstep(0.0, 0.42, y) * 0.6;
        col += cGrid.rgb * line * 0.42 * clamp(fade, 0.0, 1.0);
    }
    // Particules
    for (int i = 0; i < 28; i++) {
        float fi = float(i);
        float2 p = float2(hash(float2(fi, 1.3)), fract(hash(float2(fi, 7.1)) - iTime * (0.004 + 0.01 * hash(float2(fi, 3.3)))));
        float2 d = (uv - p) * iResolution / max(iResolution.x, iResolution.y);
        float s = 0.0016 + 0.0024 * hash(float2(fi, 9.9));
        float tw = 0.5 + 0.5 * sin(iTime * (0.6 + hash(float2(fi, 4.4))) + fi);
        col += mix(cGrid.rgb, cGlow.rgb, hash(float2(fi, 2.2))) * smoothstep(s, 0.0, length(d)) * 0.8 * tw;
    }
    // Vignette
    float v = smoothstep(1.2, 0.3, length(uv - 0.5));
    col *= mix(0.55, 1.0, v);
    return half4(col, 1.0);
}
"""

@Composable
fun HoloBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val holo = LocalHolo.current
    val reduceMotion = LocalReduceMotion.current
    var time by remember { mutableFloatStateOf(0f) }
    var agslAvailable by remember { mutableStateOf(true) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now -> time = (now - start) / 1_000_000_000f }
        }
    }
    Box(modifier.fillMaxSize().background(holo.background)) {
        if (holo.isDark) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslAvailable) {
                AgslGrid(holo, onError = { agslAvailable = false }) { time }
            } else {
                CanvasGrid(holo) { time }
            }
        } else {
            CanvasGrid(holo) { time }
        }
        content()
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslGrid(holo: HoloColors, onError: () -> Unit, time: () -> Float) {
    val shader = remember { runCatching { RuntimeShader(GRID_SHADER) }.getOrNull() }
    if (shader == null) {
        LaunchedEffect(Unit) { onError() }
        return
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    Canvas(Modifier.fillMaxSize()) {
        val ok = runCatching {
            shader.setFloatUniform("iResolution", size.width, size.height)
            shader.setFloatUniform("iTime", time())
            shader.setFloatUniform("cGrid", holo.grid.red, holo.grid.green, holo.grid.blue, 1f)
            shader.setFloatUniform("cBg", holo.background.red, holo.background.green, holo.background.blue, 1f)
            shader.setFloatUniform("cGlow", holo.accent3.red, holo.accent3.green, holo.accent3.blue, 1f)
        }.isSuccess
        if (ok) drawRect(brush) else drawRect(holo.background)
    }
}

/** Repli Canvas (Android < 13 et thème clair) : mêmes lignes de fuite calculées sur le CPU. */
@Composable
private fun CanvasGrid(holo: HoloColors, time: () -> Float) {
    val particles = remember { List(24) { i -> Triple(frac(sin(i * 12.9898) * 43758.5453), frac(sin(i * 78.233) * 12543.123), 0.004f + 0.01f * frac(sin(i * 3.3) * 999.0)) } }
    Canvas(Modifier.fillMaxSize()) {
        val t = time()
        val horizon = size.height * 0.58f
        drawRect(
            Brush.verticalGradient(
                0f to holo.background,
                0.5f to holo.background,
                0.58f to holo.accent3.copy(alpha = if (holo.isDark) 0.16f else 0.08f),
                0.66f to holo.background,
                1f to holo.background
            )
        )
        drawRadialHalo(holo)
        val gridAlpha = if (holo.isDark) 0.35f else 0.18f
        // Lignes de fuite
        val vanishing = Offset(size.width / 2f, horizon)
        for (i in -12..12) {
            val xBottom = size.width / 2f + i * size.width / 7f
            drawLine(holo.grid.copy(alpha = gridAlpha * 0.8f), vanishing, Offset(xBottom, size.height), strokeWidth = 1.2f)
        }
        // Lignes horizontales qui défilent
        val phase = (t * 0.35f) % 1f
        for (k in 0 until 18) {
            val z = k + 1 - phase
            val y = horizon + (size.height - horizon) * (1f / z).coerceAtMost(1f)
            if (y > horizon && y < size.height) {
                val a = ((y - horizon) / (size.height - horizon)).coerceIn(0f, 1f)
                drawLine(holo.grid.copy(alpha = gridAlpha * a), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.2f)
            }
        }
        particles.forEachIndexed { i, (px, py, speed) ->
            val y = ((py - t * speed) % 1f + 1f) % 1f
            val tw = 0.5f + 0.5f * sin(t * 0.8f + i).toFloat()
            drawCircle(
                color = (if (i % 3 == 0) holo.accent3 else holo.accent).copy(alpha = 0.55f * tw),
                radius = 1.5f + (i % 3),
                center = Offset(px * size.width, y * size.height)
            )
        }
    }
}

private fun DrawScope.drawRadialHalo(holo: HoloColors) {
    drawCircle(
        Brush.radialGradient(
            listOf(holo.accent.copy(alpha = if (holo.isDark) 0.10f else 0.06f), Color.Transparent),
            center = Offset(size.width / 2f, size.height * 0.1f),
            radius = size.width
        ),
        radius = size.width,
        center = Offset(size.width / 2f, size.height * 0.1f)
    )
}

private fun frac(v: Double): Float = (v - kotlin.math.floor(v)).toFloat()
