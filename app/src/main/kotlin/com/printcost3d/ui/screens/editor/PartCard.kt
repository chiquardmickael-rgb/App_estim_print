package com.printcost3d.ui.screens.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.printcost3d.R
import com.printcost3d.core.model.AdhesionType
import com.printcost3d.core.model.LaborMinutes
import com.printcost3d.core.model.Part
import com.printcost3d.core.model.PartSource
import com.printcost3d.core.model.SupportLevel
import com.printcost3d.ui.components.*
import com.printcost3d.ui.theme.LocalHolo
import kotlin.math.roundToInt

@Composable
fun PartCard(
    part: Part,
    state: EditorUiState,
    selected: Boolean,
    canDelete: Boolean,
    viewModel: EditorViewModel
) {
    val holo = LocalHolo.current
    var menu by remember { mutableStateOf(false) }
    GlassCard(
        Modifier
            .fillMaxWidth()
            .parallaxTilt(0.5f)
            .clickable(onClickLabel = stringResource(R.string.action_select_part)) { viewModel.selectPart(part.id) },
        glow = selected && state.project.parts.size > 1
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when (part.source) {
                    PartSource.SLICER -> Icons.Filled.Verified
                    PartSource.STL, PartSource.THREE_MF -> Icons.Filled.ViewInAr
                    PartSource.MANUAL -> Icons.Filled.Edit
                },
                contentDescription = null,
                tint = holo.accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                when (part.source) {
                    PartSource.SLICER -> stringResource(R.string.source_slicer)
                    PartSource.STL, PartSource.THREE_MF -> stringResource(R.string.source_estimate)
                    PartSource.MANUAL -> stringResource(R.string.source_manual)
                },
                style = MaterialTheme.typography.labelMedium,
                color = holo.textMuted,
                modifier = Modifier.weight(1f)
            )
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_duplicate)) }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) }, onClick = {
                        menu = false
                        viewModel.duplicatePart(part.id)
                    })
                    if (part.source != PartSource.MANUAL) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_to_manual)) }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = {
                            menu = false
                            viewModel.detachToManual(part.id)
                        })
                    }
                    if (canDelete) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, leadingIcon = { Icon(Icons.Filled.Delete, null) }, onClick = {
                            menu = false
                            viewModel.removePart(part.id)
                        })
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TextInput(part.name, { v -> viewModel.updatePart(part.id) { it.copy(name = v) } }, stringResource(R.string.part_name), Modifier.weight(1f))
            QuantityStepper(part.quantity) { viewModel.setQuantity(part.id, it) }
        }
        Spacer(Modifier.height(10.dp))
        DropdownField(
            label = stringResource(R.string.printer),
            options = state.printers,
            selected = state.printer(part.printerId),
            optionLabel = { it.displayName },
            onSelect = { viewModel.setPrinter(part.id, it.id) },
            modifier = Modifier.fillMaxWidth(),
            leading = { Icon(Icons.Filled.Print, null, tint = holo.accent) }
        )
        Spacer(Modifier.height(10.dp))
        part.filamentLines.forEachIndexed { index, line ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DropdownField(
                    label = if (part.filamentLines.size > 1) stringResource(R.string.filament_n, index + 1) else stringResource(R.string.filament),
                    options = state.filaments,
                    selected = state.filament(line.filamentId),
                    optionLabel = { "${it.displayName} · ${it.type.label}" },
                    onSelect = { viewModel.setFilament(part.id, index, it.id) },
                    modifier = Modifier.weight(1.6f),
                    leading = { ColorDot(it.colorHex) }
                )
                NumberField(
                    value = line.grams,
                    onValueChange = { viewModel.setGrams(part.id, index, it) },
                    label = stringResource(R.string.weight),
                    suffix = "g",
                    modifier = Modifier.weight(1f),
                    max = 100_000.0
                )
                if (part.filamentLines.size > 1) {
                    IconButton(onClick = { viewModel.removeFilamentLine(part.id, index) }) {
                        Icon(Icons.Filled.RemoveCircleOutline, stringResource(R.string.action_remove_filament), tint = holo.textMuted)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        TextButton(onClick = { viewModel.addFilamentLine(part.id) }) {
            Icon(Icons.Filled.Palette, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_add_filament))
        }
        TimeInput(part.printMinutes) { viewModel.setMinutes(part.id, it) }

        if (part.meshInfo != null && part.source != PartSource.SLICER && part.source != PartSource.MANUAL) {
            Spacer(Modifier.height(10.dp))
            SliceSettingsPanel(part, viewModel)
        }
        Spacer(Modifier.height(10.dp))
        PartAdvancedPanel(part, state, viewModel)
    }
}

@Composable
fun QuantityStepper(value: Int, onChange: (Int) -> Unit) {
    val holo = LocalHolo.current
    val haptic = rememberHaptic()
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            haptic(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            onChange((value - 1).coerceAtLeast(1))
        }) { Icon(Icons.Filled.Remove, stringResource(R.string.action_decrease)) }
        NumberField(value.toDouble(), { onChange(it.roundToInt()) }, stringResource(R.string.quantity), Modifier.width(76.dp), integer = true, min = 1.0, max = 100_000.0)
        IconButton(onClick = {
            haptic(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            onChange(value + 1)
        }) { Icon(Icons.Filled.Add, stringResource(R.string.action_increase), tint = holo.accent) }
    }
}

@Composable
fun TimeInput(minutes: Double, onChange: (Double) -> Unit) {
    val h = (minutes / 60).toInt()
    val m = minutes - h * 60
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Schedule, null, tint = LocalHolo.current.accent)
        NumberField(h.toDouble(), { onChange(it * 60 + m) }, stringResource(R.string.hours), Modifier.weight(1f), suffix = "h", integer = true, max = 10_000.0)
        NumberField(Math.round(m * 10) / 10.0, { onChange(h * 60 + it) }, stringResource(R.string.minutes), Modifier.weight(1f), suffix = "min", max = 59.99)
    }
}

@Composable
private fun SliceSettingsPanel(part: Part, viewModel: EditorViewModel) {
    val slice = part.sliceSettings ?: com.printcost3d.core.model.SliceSettings()
    val holo = LocalHolo.current
    CollapsibleSection(stringResource(R.string.slice_settings), icon = Icons.Filled.Tune) {
        Text(stringResource(R.string.infill_value, slice.infillPct.roundToInt()), style = MaterialTheme.typography.bodyMedium, color = holo.textPrimary)
        Slider(
            value = slice.infillPct.toFloat(),
            onValueChange = { viewModel.setSlice(part.id, slice.copy(infillPct = it.roundToInt().toDouble())) },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(thumbColor = holo.accent, activeTrackColor = holo.accent)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(slice.wallCount.toDouble(), { viewModel.setSlice(part.id, slice.copy(wallCount = it.roundToInt())) }, stringResource(R.string.walls), Modifier.weight(1f), integer = true, max = 20.0)
            NumberField(slice.topBottomThicknessMm, { viewModel.setSlice(part.id, slice.copy(topBottomThicknessMm = it)) }, stringResource(R.string.top_bottom), Modifier.weight(1f), suffix = "mm", max = 20.0)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(slice.nozzleDiameter, { viewModel.setSlice(part.id, slice.copy(nozzleDiameter = it)) }, stringResource(R.string.nozzle), Modifier.weight(1f), suffix = "mm", min = 0.1, max = 2.0)
            NumberField(slice.layerHeight, { viewModel.setSlice(part.id, slice.copy(layerHeight = it)) }, stringResource(R.string.layer_height), Modifier.weight(1f), suffix = "mm", min = 0.02, max = 1.5)
        }
        Text(stringResource(R.string.supports), style = MaterialTheme.typography.labelLarge, color = holo.textMuted)
        SegmentedChoice(SupportLevel.entries, slice.support, { it.label() }, { viewModel.setSlice(part.id, slice.copy(support = it, supportExtraPct = it.defaultExtraPct)) })
        if (slice.support != SupportLevel.NONE) {
            NumberField(slice.supportExtraPct, { viewModel.setSlice(part.id, slice.copy(supportExtraPct = it)) }, stringResource(R.string.support_extra), Modifier.fillMaxWidth(), suffix = "%", max = 300.0)
        }
        Text(stringResource(R.string.adhesion), style = MaterialTheme.typography.labelLarge, color = holo.textMuted)
        SegmentedChoice(AdhesionType.entries, slice.adhesion, { it.label() }, { viewModel.setSlice(part.id, slice.copy(adhesion = it)) })
        NumberField(slice.timeCorrection, { viewModel.setSlice(part.id, slice.copy(timeCorrection = it)) }, stringResource(R.string.time_correction), Modifier.fillMaxWidth(), suffix = "×", min = 0.05, max = 10.0)
    }
}

@Composable
private fun PartAdvancedPanel(part: Part, state: EditorUiState, viewModel: EditorViewModel) {
    val labor = part.labor ?: state.settings.cost.labor
    CollapsibleSection(stringResource(R.string.part_advanced), icon = Icons.Filled.SettingsSuggest) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(part.colorChanges.toDouble(), { v -> viewModel.updatePart(part.id) { it.copy(colorChanges = v.roundToInt()) } }, stringResource(R.string.color_changes), Modifier.weight(1f), integer = true, max = 10_000.0)
            NumberField(part.purgeTowerG, { v -> viewModel.updatePart(part.id) { it.copy(purgeTowerG = v) } }, stringResource(R.string.purge_tower), Modifier.weight(1f), suffix = "g", max = 10_000.0)
        }
        NumberField(part.extraConsumables, { v -> viewModel.updatePart(part.id) { it.copy(extraConsumables = v) } }, stringResource(R.string.extra_consumables), Modifier.fillMaxWidth(), suffix = LocalMoney.current.symbol, max = 100_000.0)
        SwitchRow(
            label = stringResource(R.string.labor_override),
            checked = part.labor != null,
            onCheckedChange = { on -> viewModel.updatePart(part.id) { it.copy(labor = if (on) state.settings.cost.labor else null) } }
        )
        if (part.labor != null) {
            LaborFields(labor) { l -> viewModel.updatePart(part.id) { it.copy(labor = l) } }
        }
    }
}

@Composable
fun LaborFields(labor: LaborMinutes, onChange: (LaborMinutes) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField(labor.preparation, { onChange(labor.copy(preparation = it)) }, stringResource(R.string.labor_prep), Modifier.weight(1f), suffix = "min")
        NumberField(labor.launch, { onChange(labor.copy(launch = it)) }, stringResource(R.string.labor_launch), Modifier.weight(1f), suffix = "min")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField(labor.supportRemoval, { onChange(labor.copy(supportRemoval = it)) }, stringResource(R.string.labor_supports), Modifier.weight(1f), suffix = "min")
        NumberField(labor.postProcessing, { onChange(labor.copy(postProcessing = it)) }, stringResource(R.string.labor_post), Modifier.weight(1f), suffix = "min")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField(labor.assembly, { onChange(labor.copy(assembly = it)) }, stringResource(R.string.labor_assembly), Modifier.weight(1f), suffix = "min")
        NumberField(labor.design, { onChange(labor.copy(design = it)) }, stringResource(R.string.labor_design), Modifier.weight(1f), suffix = "min")
    }
}
