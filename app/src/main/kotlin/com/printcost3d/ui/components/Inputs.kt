package com.printcost3d.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.printcost3d.ui.theme.LocalHolo

@Composable
fun holoFieldColors(): TextFieldColors {
    val holo = LocalHolo.current
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = holo.accent,
        unfocusedBorderColor = holo.textMuted.copy(alpha = 0.45f),
        focusedLabelColor = holo.accent,
        unfocusedLabelColor = holo.textMuted,
        cursorColor = holo.accent,
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedTextColor = holo.textPrimary,
        unfocusedTextColor = holo.textPrimary
    )
}

private fun formatForEdit(v: Double): String = if (v == Math.floor(v) && kotlin.math.abs(v) < 1e12) v.toLong().toString() else v.toString().replace('.', ',')

/**
 * Champ numérique : garde le texte saisi (virgule acceptée) et ne publie que des valeurs valides.
 */
@Composable
fun NumberField(
    value: Double,
    onValueChange: (Double) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    integer: Boolean = false,
    min: Double = 0.0,
    max: Double = Double.MAX_VALUE
) {
    var text by remember { mutableStateOf(formatForEdit(value)) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value, focused) {
        // Pendant la saisie, on ne réécrit pas le champ (la valeur publiée peut arriver en retard).
        if (focused) return@LaunchedEffect
        val parsed = parseDecimal(text)
        if (parsed == null || kotlin.math.abs(parsed - value) > 1e-9) text = formatForEdit(value)
    }
    val parsed = parseDecimal(text)
    val invalid = text.isNotBlank() && (parsed == null || parsed < min || parsed > max)
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            val v = parseDecimal(raw)
            if (v != null && v >= min && v <= max) onValueChange(if (integer) Math.round(v).toDouble() else v)
        },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        suffix = suffix?.let { { Text(it, color = LocalHolo.current.textMuted) } },
        singleLine = true,
        isError = invalid,
        keyboardOptions = KeyboardOptions(keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal, imeAction = ImeAction.Next),
        colors = holoFieldColors(),
        textStyle = MaterialTheme.typography.bodyLarge,
        modifier = modifier.onFocusChanged { focused = it.isFocused }
    )
}

@Composable
fun TextInput(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, singleLine: Boolean = true) {
    var text by remember { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value, focused) {
        if (!focused && value != text) text = value
    }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onValueChange(it)
        },
        label = { Text(label) },
        singleLine = singleLine,
        colors = holoFieldColors(),
        keyboardOptions = KeyboardOptions(imeAction = if (singleLine) ImeAction.Next else ImeAction.Default),
        modifier = modifier.onFocusChanged { focused = it.isFocused }
    )
}

@Composable
fun <T> DropdownField(
    label: String,
    options: List<T>,
    selected: T?,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable (T) -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = selected?.let(optionLabel) ?: "",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            leadingIcon = if (leading != null && selected != null) {
                { leading(selected) }
            } else {
                null
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = holoFieldColors(),
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    leadingIcon = leading?.let { { it(option) } },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                )
            }
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, description: String? = null) {
    val holo = LocalHolo.current
    Row(
        modifier
            .fillMaxWidth()
            .semantics { role = Role.Switch },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = holo.textPrimary)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = holo.accent.copy(alpha = 0.6f), checkedThumbColor = holo.accent)
        )
    }
}

@Composable
fun <T> SegmentedChoice(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val holo = LocalHolo.current
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = holo.accent.copy(alpha = 0.18f),
                    activeContentColor = holo.accent,
                    activeBorderColor = holo.accent,
                    inactiveContainerColor = Color.Transparent,
                    inactiveContentColor = holo.textMuted
                ),
                label = { Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium) }
            )
        }
    }
}
