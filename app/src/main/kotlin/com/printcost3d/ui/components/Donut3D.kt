package com.printcost3d.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.printcost3d.ui.theme.LocalHolo
import com.printcost3d.ui.theme.LocalReduceMotion

data class DonutSlice(val label: String, val value: Double, val color: Color)

/**
 * Anneau « 3D » : ellipse inclinée avec épaisseur (couches empilées plus sombres),
 * reflet sur la face supérieure et rotation lente.
 */
@Composable
fun Donut3D(slices: List<DonutSlice>, modifier: Modifier = Modifier, description: String = "") {
    val holo = LocalHolo.current
    val reduce = LocalReduceMotion.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(slices.map { it.value }) {
        if (reduce) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    val spin by if (reduce) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "donut").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Restart),
            label = "spin"
        )
    }
    val total = slices.sumOf { it.value.coerceAtLeast(0.0) }
    Canvas(modifier.semantics { contentDescription = description }) {
        val tiltY = 0.55f
        val thickness = size.minDimension * 0.07f
        val ringWidth = size.minDimension * 0.16f
        val diameter = size.minDimension * 0.86f
        val w = diameter
        val h = diameter * tiltY
        val topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f - thickness / 2f)
        // Ombre au sol
        drawOval(
            Brush.radialGradient(
                listOf(Color.Black.copy(alpha = if (holo.isDark) 0.55f else 0.18f), Color.Transparent),
                center = Offset(size.width / 2f, topLeft.y + h + thickness * 1.6f),
                radius = w * 0.55f
            ),
            topLeft = Offset(topLeft.x - w * 0.05f, topLeft.y + h * 0.55f + thickness),
            size = Size(w * 1.1f, h * 0.9f)
        )
        if (total <= 0.0) {
            drawOval(holo.textMuted.copy(alpha = 0.3f), topLeft, Size(w, h), style = Stroke(ringWidth * tiltY))
            return@Canvas
        }
        val sweepTotal = 360f * progress.value
        fun drawRing(offsetY: Float, shade: Float, highlight: Boolean) {
            var start = -90f + spin
            slices.forEach { s ->
                val sweep = (s.value.coerceAtLeast(0.0) / total).toFloat() * sweepTotal
                if (sweep > 0.05f) {
                    val c = if (shade < 1f) lerp(Color.Black, s.color, shade) else s.color
                    drawArc(
                        color = c,
                        startAngle = start,
                        sweepAngle = (sweep - 0.8f).coerceAtLeast(0.1f),
                        useCenter = false,
                        topLeft = Offset(topLeft.x, topLeft.y + offsetY),
                        size = Size(w, h),
                        style = Stroke(width = ringWidth * tiltY * 1.15f, cap = StrokeCap.Butt)
                    )
                    if (highlight) {
                        drawArc(
                            color = Color.White.copy(alpha = 0.22f),
                            startAngle = start,
                            sweepAngle = (sweep - 0.8f).coerceAtLeast(0.1f),
                            useCenter = false,
                            topLeft = Offset(topLeft.x + ringWidth * 0.15f, topLeft.y + offsetY + ringWidth * 0.08f),
                            size = Size(w - ringWidth * 0.3f, h - ringWidth * 0.16f),
                            style = Stroke(width = 1.5f)
                        )
                    }
                }
                start += sweep
            }
        }
        // Épaisseur : couches empilées de plus en plus sombres.
        val layers = 10
        for (i in layers downTo 1) {
            drawRing(offsetY = thickness * i / layers, shade = 0.35f + 0.25f * (1f - i.toFloat() / layers), highlight = false)
        }
        drawRing(offsetY = 0f, shade = 1f, highlight = true)
    }
}
