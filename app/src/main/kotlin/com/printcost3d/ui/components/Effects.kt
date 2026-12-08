package com.printcost3d.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.printcost3d.ui.theme.LocalReduceMotion

/** Inclinaison du téléphone (degrés), lissée, pour l'effet de parallaxe des cartes. */
data class Tilt(val x: Float = 0f, val y: Float = 0f)

val LocalTilt = compositionLocalOf<MutableState<Tilt>?> { null }
val LocalHapticsEnabled = compositionLocalOf { true }

/** Écoute l'accéléromètre tant que la parallaxe est active. */
@Composable
fun rememberTiltState(enabled: Boolean): MutableState<Tilt> {
    val state = remember { mutableStateOf(Tilt()) }
    val context = LocalContext.current
    DisposableEffect(enabled) {
        if (!enabled) {
            state.value = Tilt()
            return@DisposableEffect onDispose { }
        }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var baseX = Float.NaN
        var baseY = Float.NaN
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val gx = event.values[0]
                val gy = event.values[1]
                if (baseX.isNaN()) {
                    baseX = gx
                    baseY = gy
                }
                // Recentrage lent : la position de repos suit la façon dont on tient le téléphone.
                baseX += (gx - baseX) * 0.01f
                baseY += (gy - baseY) * 0.01f
                val targetY = ((gx - baseX) * 2.2f).coerceIn(-7f, 7f)
                val targetX = ((gy - baseY) * -2.2f).coerceIn(-7f, 7f)
                val prev = state.value
                state.value = Tilt(prev.x + (targetX - prev.x) * 0.15f, prev.y + (targetY - prev.y) * 0.15f)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sm != null && sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(listener) }
    }
    return state
}

/** Inclinaison 3D d'une carte selon le gyroscope / l'accéléromètre. */
fun Modifier.parallaxTilt(strength: Float = 1f): Modifier = composed {
    val tilt = LocalTilt.current
    val reduce = LocalReduceMotion.current
    if (tilt == null || reduce) {
        this
    } else {
        this.graphicsLayer {
            val t = tilt.value
            rotationX = t.x * strength
            rotationY = t.y * strength
            cameraDistance = 14f * density
        }
    }
}

@Composable
fun rememberHaptic(): (HapticFeedbackType) -> Unit {
    val haptic = LocalHapticFeedback.current
    val enabled = LocalHapticsEnabled.current
    return remember(haptic, enabled) { { type -> if (enabled) haptic.performHapticFeedback(type) } }
}

/** Compteur animé qui défile vers la nouvelle valeur. */
@Composable
fun AnimatedAmount(
    value: Double,
    format: (Double) -> String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val reduce = LocalReduceMotion.current
    val anim = remember { Animatable(value.toFloat()) }
    LaunchedEffect(value, reduce) {
        if (reduce) {
            anim.snapTo(value.toFloat())
        } else {
            anim.animateTo(value.toFloat(), tween(durationMillis = 700, easing = FastOutSlowInEasing))
        }
    }
    val finalText = format(value)
    Box(modifier.semantics { contentDescription = finalText }) {
        Text(format(anim.value.toDouble()), style = style, color = color)
    }
}
