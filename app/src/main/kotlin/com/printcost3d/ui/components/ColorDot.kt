package com.printcost3d.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun parseHexColor(hex: String?, fallback: Color = Color(0xFF00E5FF)): Color {
    if (hex == null) return fallback
    val s = hex.removePrefix("#")
    return try {
        when (s.length) {
            6 -> Color(0xFF000000 or s.toLong(16))
            8 -> Color(s.substring(0, 6).toLong(16) or 0xFF000000)
            else -> fallback
        }
    } catch (_: NumberFormatException) {
        fallback
    }
}

@Composable
fun ColorDot(hex: String?, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    Box(
        modifier
            .size(size)
            .background(parseHexColor(hex), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
    )
}
