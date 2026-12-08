package com.printcost3d.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.printcost3d.R
import com.printcost3d.core.model.Filament
import com.printcost3d.core.model.FilamentType
import com.printcost3d.core.model.MaintenanceItem
import com.printcost3d.core.model.Printer
import com.printcost3d.core.presets.Presets
import com.printcost3d.ui.components.*
import com.printcost3d.ui.theme.LocalHolo

@Composable
fun LibraryScreen(viewModel: LibraryViewModel = hiltViewModel()) {
    val printers by viewModel.printers.collectAsStateWithLifecycle()
    val filaments by viewModel.filaments.collectAsStateWithLifecycle()
    val holo = LocalHolo.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editPrinter by remember { mutableStateOf<Printer?>(null) }
    var editFilament by remember { mutableStateOf<Filament?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = holo.textPrimary),
                title = { Text(stringResource(R.string.nav_library).uppercase(), style = MaterialTheme.typography.titleLarge) }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (tab == 0) {
                        editPrinter = Printer(brand = "", model = "", averagePowerW = 120.0, purchasePrice = 300.0, maintenance = Presets.defaultMaintenance())
                    } else {
                        editFilament = Filament(brand = "", name = "", type = FilamentType.PLA, spoolPrice = 20.0)
                    }
                },
                containerColor = holo.accent,
                contentColor = Color(0xFF050814)
            ) { Icon(Icons.Filled.Add, stringResource(R.string.action_add)) }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab, containerColor = Color.Transparent, contentColor = holo.accent) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.tab_printers)) }, icon = { Icon(Icons.Filled.Print, null) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.tab_filaments)) }, icon = { Icon(Icons.Filled.Palette, null) })
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (tab == 0) {
                    items(printers, key = { "p${it.id}" }) { p -> PrinterRow(p) { editPrinter = p } }
                } else {
                    items(filaments, key = { "f${it.id}" }) { f -> FilamentRow(f) { editFilament = f } }
                }
            }
        }
    }

    editPrinter?.let { p ->
        PrinterEditor(
            printer = p,
            onDismiss = { editPrinter = null },
            onSave = {
                viewModel.savePrinter(it)
                editPrinter = null
            },
            onDelete = if (p.id != 0L && printers.size > 1) {
                {
                    viewModel.deletePrinter(p.id)
                    editPrinter = null
                }
            } else {
                null
            }
        )
    }
    editFilament?.let { f ->
        FilamentEditor(
            filament = f,
            onDismiss = { editFilament = null },
            onSave = {
                viewModel.saveFilament(it)
                editFilament = null
            },
            onDelete = if (f.id != 0L && filaments.size > 1) {
                {
                    viewModel.deleteFilament(f.id)
                    editFilament = null
                }
            } else {
                null
            }
        )
    }
}

@Composable
private fun PrinterRow(p: Printer, onClick: () -> Unit) {
    val holo = LocalHolo.current
    val money = LocalMoney.current
    GlassCard(Modifier.fillMaxWidth().parallaxTilt(0.4f).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Print, null, tint = holo.accent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.displayName, style = MaterialTheme.typography.titleSmall, color = holo.textPrimary)
                Text(
                    stringResource(R.string.printer_summary, p.averagePowerW.fmt(0), money.format(p.depreciationPerHour + p.maintenancePerHour, 3)),
                    style = MaterialTheme.typography.bodySmall,
                    color = holo.textMuted
                )
            }
            if (p.multiMaterial) Icon(Icons.Filled.Palette, stringResource(R.string.multi_material), tint = holo.accent3, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun FilamentRow(f: Filament, onClick: () -> Unit) {
    val holo = LocalHolo.current
    val money = LocalMoney.current
    GlassCard(Modifier.fillMaxWidth().parallaxTilt(0.4f).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ColorDot(f.colorHex, size = 28.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(f.displayName, style = MaterialTheme.typography.titleSmall, color = holo.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${f.type.label} · ${money.format(f.spoolPrice)} / ${f.spoolWeightG.fmt(0)} g · ${money.format(f.pricePerGram * 1000)}/kg",
                    style = MaterialTheme.typography.bodySmall,
                    color = holo.textMuted
                )
            }
            f.stockRemainingG?.let {
                Text("${it.fmt(0)} g", style = MaterialTheme.typography.labelMedium, color = if (it < 100) holo.warning else holo.positive)
            }
        }
    }
}

@Composable
private fun EditorDialog(title: String, onDismiss: () -> Unit, onSave: () -> Unit, onDelete: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    val holo = LocalHolo.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = if (holo.isDark) Color(0xFF0B1226) else Color(0xFFF7F9FE), modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.action_cancel)) } },
                    actions = {
                        if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, stringResource(R.string.action_delete), tint = holo.negative) }
                        TextButton(onClick = onSave) { Text(stringResource(R.string.action_save)) }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun PrinterEditor(printer: Printer, onDismiss: () -> Unit, onSave: (Printer) -> Unit, onDelete: (() -> Unit)?) {
    var p by remember(printer) { mutableStateOf(printer) }
    val symbol = LocalMoney.current.symbol
    val holo = LocalHolo.current
    EditorDialog(
        title = if (printer.id == 0L) stringResource(R.string.new_printer) else printer.displayName,
        onDismiss = onDismiss,
        onSave = { onSave(p.copy(brand = p.brand.trim(), model = p.model.trim().ifBlank { "Imprimante" })) },
        onDelete = onDelete
    ) {
        TextInput(p.brand, { p = p.copy(brand = it) }, stringResource(R.string.brand), Modifier.fillMaxWidth())
        TextInput(p.model, { p = p.copy(model = it) }, stringResource(R.string.model), Modifier.fillMaxWidth())
        SectionTitle(stringResource(R.string.section_energy), icon = Icons.Filled.Bolt)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(p.averagePowerW, { p = p.copy(averagePowerW = it) }, stringResource(R.string.avg_power), Modifier.weight(1f), suffix = "W")
            NumberField(p.preheatPowerW, { p = p.copy(preheatPowerW = it) }, stringResource(R.string.preheat_power), Modifier.weight(1f), suffix = "W")
        }
        NumberField(p.preheatMinutes, { p = p.copy(preheatMinutes = it) }, stringResource(R.string.preheat_minutes), Modifier.fillMaxWidth(), suffix = "min")
        SectionTitle(stringResource(R.string.section_depreciation), icon = Icons.Filled.TrendingDown)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(p.purchasePrice, { p = p.copy(purchasePrice = it) }, stringResource(R.string.purchase_price), Modifier.weight(1f), suffix = symbol)
            NumberField(p.upgradesPrice, { p = p.copy(upgradesPrice = it) }, stringResource(R.string.upgrades_price), Modifier.weight(1f), suffix = symbol)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(p.resaleValue, { p = p.copy(resaleValue = it) }, stringResource(R.string.resale_value), Modifier.weight(1f), suffix = symbol)
            NumberField(p.lifetimeHours, { p = p.copy(lifetimeHours = it) }, stringResource(R.string.lifetime_hours), Modifier.weight(1f), suffix = "h", min = 1.0)
        }
        Text(stringResource(R.string.depreciation_per_hour, LocalMoney.current.format(p.depreciationPerHour, 3)), style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
        SectionTitle(stringResource(R.string.section_printing), icon = Icons.Filled.Speed)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(p.volumetricFlowMm3s, { p = p.copy(volumetricFlowMm3s = it) }, stringResource(R.string.volumetric_flow), Modifier.weight(1f), suffix = "mm³/s", min = 0.5)
            NumberField(p.nozzleDiameter, { p = p.copy(nozzleDiameter = it) }, stringResource(R.string.nozzle), Modifier.weight(1f), suffix = "mm", min = 0.1)
        }
        SwitchRow(stringResource(R.string.multi_material), p.multiMaterial, { p = p.copy(multiMaterial = it) })
        if (p.multiMaterial) {
            NumberField(p.purgePerChangeG, { p = p.copy(purgePerChangeG = it) }, stringResource(R.string.purge_per_change), Modifier.fillMaxWidth(), suffix = "g")
        }
        SwitchRow(stringResource(R.string.enclosed), p.enclosed, { p = p.copy(enclosed = it) })
        SectionTitle(stringResource(R.string.section_maintenance), icon = Icons.Filled.Build)
        p.maintenance.forEachIndexed { i, item ->
            MaintenanceRow(item, symbol, onChange = { changed -> p = p.copy(maintenance = p.maintenance.toMutableList().also { it[i] = changed }) }, onRemove = {
                p = p.copy(maintenance = p.maintenance.filterIndexed { j, _ -> j != i })
            })
        }
        TextButton(onClick = { p = p.copy(maintenance = p.maintenance + MaintenanceItem("Pièce", 10.0, 1000.0)) }) {
            Icon(Icons.Filled.Add, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.add_wear_part))
        }
        Text(stringResource(R.string.maintenance_per_hour, LocalMoney.current.format(p.maintenancePerHour, 3)), style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
    }
}

@Composable
private fun MaintenanceRow(item: MaintenanceItem, symbol: String, onChange: (MaintenanceItem) -> Unit, onRemove: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextInput(item.name, { onChange(item.copy(name = it)) }, stringResource(R.string.wear_part), Modifier.weight(1f))
            IconButton(onClick = onRemove) { Icon(Icons.Filled.RemoveCircleOutline, stringResource(R.string.action_delete)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(item.price, { onChange(item.copy(price = it)) }, stringResource(R.string.price), Modifier.weight(1f), suffix = symbol)
            NumberField(item.lifetimeHours, { onChange(item.copy(lifetimeHours = it)) }, stringResource(R.string.lifetime_hours), Modifier.weight(1f), suffix = "h", min = 1.0)
        }
    }
}

private val SWATCHES = listOf(
    "#1A1A1A", "#F2F2F2", "#9E9E9E", "#FF5252", "#FF9800", "#FFEB3B", "#76FF03", "#00C853",
    "#00E5FF", "#2979FF", "#7C4DFF", "#FF2BD6", "#8D6E63", "#D4AF37", "#E0F7FA", "#2B2B2B"
)

@Composable
private fun FilamentEditor(filament: Filament, onDismiss: () -> Unit, onSave: (Filament) -> Unit, onDelete: (() -> Unit)?) {
    var f by remember(filament) { mutableStateOf(filament) }
    val symbol = LocalMoney.current.symbol
    val holo = LocalHolo.current
    EditorDialog(
        title = if (filament.id == 0L) stringResource(R.string.new_filament) else filament.displayName,
        onDismiss = onDismiss,
        onSave = { onSave(f.copy(name = f.name.trim().ifBlank { f.type.label })) },
        onDelete = onDelete
    ) {
        TextInput(f.brand, { f = f.copy(brand = it) }, stringResource(R.string.brand), Modifier.fillMaxWidth())
        TextInput(f.name, { f = f.copy(name = it) }, stringResource(R.string.filament_name), Modifier.fillMaxWidth())
        DropdownField(
            label = stringResource(R.string.material),
            options = FilamentType.entries,
            selected = f.type,
            optionLabel = { "${it.label} (${it.defaultDensity} g/cm³)" },
            onSelect = { t -> f = f.copy(type = t, density = t.defaultDensity) },
            modifier = Modifier.fillMaxWidth()
        )
        Text(stringResource(R.string.color), style = MaterialTheme.typography.labelLarge, color = holo.textMuted)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SWATCHES) { hex ->
                val selected = hex.equals(f.colorHex, ignoreCase = true)
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(parseHexColor(hex))
                        .border(if (selected) 3.dp else 1.dp, if (selected) holo.accent else Color.White.copy(alpha = 0.4f), CircleShape)
                        .clickable(onClickLabel = hex) { f = f.copy(colorHex = hex) }
                )
            }
        }
        TextInput(f.colorHex, { v -> f = f.copy(colorHex = if (v.startsWith("#")) v.take(7) else "#${v.take(6)}") }, stringResource(R.string.color_hex), Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(f.spoolPrice, { f = f.copy(spoolPrice = it) }, stringResource(R.string.spool_price), Modifier.weight(1f), suffix = symbol)
            NumberField(f.spoolWeightG, { f = f.copy(spoolWeightG = it) }, stringResource(R.string.spool_weight), Modifier.weight(1f), suffix = "g", min = 1.0)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(f.density, { f = f.copy(density = it) }, stringResource(R.string.density), Modifier.weight(1f), suffix = "g/cm³", min = 0.1, max = 10.0)
            NumberField(f.failureRatePct ?: f.type.defaultFailureRatePct, { f = f.copy(failureRatePct = it) }, stringResource(R.string.failure_rate), Modifier.weight(1f), suffix = "%", max = 95.0)
        }
        Text(stringResource(R.string.price_per_kg, LocalMoney.current.format(f.pricePerGram * 1000)), style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
        SwitchRow(stringResource(R.string.track_stock), f.stockRemainingG != null, { on -> f = f.copy(stockRemainingG = if (on) f.spoolWeightG else null) })
        f.stockRemainingG?.let { stock ->
            NumberField(stock, { f = f.copy(stockRemainingG = it) }, stringResource(R.string.stock_remaining), Modifier.fillMaxWidth(), suffix = "g")
        }
    }
}
