package com.printcost3d.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.printcost3d.ui.theme.LocalHolo

/**
 * Carte « verre » : fond translucide, reflet, bordure lumineuse en dégradé néon et halo doux.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    glow: Boolean = false,
    cornerRadius: Dp = 22.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    strong: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val holo = LocalHolo.current
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = Brush.linearGradient(
        listOf(
            holo.accent.copy(alpha = holo.glassBorderAlpha),
            holo.accent2.copy(alpha = holo.glassBorderAlpha * 0.6f),
            holo.accent3.copy(alpha = holo.glassBorderAlpha)
        )
    )
    Column(
        modifier
            .drawBehind {
                if (glow && holo.isDark) {
                    // Halo : plusieurs contours de plus en plus larges et transparents.
                    for (i in 1..4) {
                        val spread = i * 3.dp.toPx()
                        drawRoundRect(
                            brush = Brush.linearGradient(listOf(holo.accent.copy(alpha = 0.10f / i), holo.accent3.copy(alpha = 0.10f / i))),
                            topLeft = Offset(-spread, -spread),
                            size = androidx.compose.ui.geometry.Size(size.width + 2 * spread, size.height + 2 * spread),
                            cornerRadius = CornerRadius(cornerRadius.toPx() + spread),
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }
                }
            }
            .clip(shape)
            .background(if (strong) holo.glassFillStrong else holo.glassFill)
            .background(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = if (holo.isDark) 0.07f else 0.35f), Color.Transparent, Color.White.copy(alpha = if (holo.isDark) 0.02f else 0.1f))
                )
            )
            .border(1.dp, borderBrush, shape)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val holo = LocalHolo.current
    Row(modifier.semantics { heading() }, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = holo.accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text.uppercase(), style = MaterialTheme.typography.titleMedium, color = holo.textPrimary)
    }
}

/** Panneau repliable (réglages avancés). */
@Composable
fun CollapsibleSection(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val holo = LocalHolo.current
    GlassCard(modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = title) { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) { SectionTitle(title, icon = icon) }
            Icon(Icons.Filled.ExpandMore, contentDescription = null, tint = holo.textMuted, modifier = Modifier.rotate(rotation))
        }
        AnimatedVisibility(expanded, enter = expandVertically(), exit = shrinkVertically()) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

@Composable
fun NeonDivider(modifier: Modifier = Modifier) {
    val holo = LocalHolo.current
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Brush.horizontalGradient(listOf(Color.Transparent, holo.accent.copy(alpha = 0.6f), holo.accent3.copy(alpha = 0.6f), Color.Transparent)))
    )
}
