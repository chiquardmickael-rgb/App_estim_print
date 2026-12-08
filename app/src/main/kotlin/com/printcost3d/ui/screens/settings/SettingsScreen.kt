package com.printcost3d.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.printcost3d.BuildConfig
import com.printcost3d.R
import com.printcost3d.core.model.ConsumableItem
import com.printcost3d.core.model.FeeProfile
import com.printcost3d.core.model.FiscalStatus
import com.printcost3d.core.model.MarginType
import com.printcost3d.core.model.PricingMode
import com.printcost3d.core.model.QuantityTier
import com.printcost3d.core.model.RoundingMode
import com.printcost3d.core.model.SupportLevel
import com.printcost3d.data.AppSettings
import com.printcost3d.data.ThemeMode
import com.printcost3d.ui.components.*
import com.printcost3d.ui.screens.editor.LaborFields
import com.printcost3d.ui.theme.LocalHolo
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val settingsOrNull by viewModel.settings.collectAsStateWithLifecycle()
    val holo = LocalHolo.current
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var confirmReset by remember { mutableStateOf(false) }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(viewModel::exportBackup) }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::restoreBackup) }
    val logoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.setLogo(it) } }

    LaunchedEffect(Unit) {
        viewModel.events.collect { e ->
            when (e) {
                is SettingsEvent.Message -> snackbar.showSnackbar(e.text)
                is SettingsEvent.Share -> context.sharePayload(e.payload)
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = holo.textPrimary),
                title = { Text(stringResource(R.string.nav_settings).uppercase(), style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { padding ->
        val s = settingsOrNull ?: return@Scaffold
        val symbol = s.currencySymbol
        fun up(t: (AppSettings) -> AppSettings) {
            viewModel.update(t)
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                CollapsibleSection(stringResource(R.string.set_appearance), icon = Icons.Filled.Palette, initiallyExpanded = false) {
                    SegmentedChoice(ThemeMode.entries, s.theme, { it.label() }, { m -> up { it.copy(theme = m) } })
                    SwitchRow(stringResource(R.string.reduce_motion), s.reduceMotion, { v -> up { it.copy(reduceMotion = v) } }, description = stringResource(R.string.reduce_motion_desc))
                    SwitchRow(stringResource(R.string.parallax), s.parallax, { v -> up { it.copy(parallax = v) } }, description = stringResource(R.string.parallax_desc))
                    SwitchRow(stringResource(R.string.haptics), s.haptics, { v -> up { it.copy(haptics = v) } })
                    Text(stringResource(R.string.text_size, (s.textScale * 100).roundToInt()), style = MaterialTheme.typography.bodyMedium, color = holo.textPrimary)
                    Slider(value = s.textScale, onValueChange = { v -> up { it.copy(textScale = (v * 20).roundToInt() / 20f) } }, valueRange = 0.85f..1.5f, steps = 12)
                }
            }
            item {
                CollapsibleSection(stringResource(R.string.set_currency), icon = Icons.Filled.Payments) {
                    ChipRow {
                        listOf("EUR" to "€", "USD" to "$", "GBP" to "£", "CHF" to "CHF", "CAD" to "CA$").forEach { (code, sym) ->
                            FilterChip(selected = s.currencyCode == code, onClick = { up { it.copy(currencyCode = code, currencySymbol = sym) } }, label = { Text(sym) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextInput(s.currencyCode, { v -> up { it.copy(currencyCode = v.take(5).uppercase()) } }, stringResource(R.string.currency_code), Modifier.weight(1f))
                        TextInput(s.currencySymbol, { v -> up { it.copy(currencySymbol = v.take(4)) } }, stringResource(R.string.currency_symbol), Modifier.weight(1f))
                    }
                }
            }
            item {
                val e = s.cost.electricity
                CollapsibleSection(stringResource(R.string.set_electricity), icon = Icons.Filled.Bolt) {
                    NumberField(e.pricePerKwh, { v -> up { it.copy(cost = it.cost.copy(electricity = e.copy(pricePerKwh = v))) } }, stringResource(R.string.kwh_price_peak), Modifier.fillMaxWidth(), suffix = "$symbol/kWh")
                    SwitchRow(stringResource(R.string.off_peak), e.useOffPeak, { v -> up { it.copy(cost = it.cost.copy(electricity = e.copy(useOffPeak = v))) } })
                    if (e.useOffPeak) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberField(e.offPeakPricePerKwh, { v -> up { it.copy(cost = it.cost.copy(electricity = e.copy(offPeakPricePerKwh = v))) } }, stringResource(R.string.kwh_price_offpeak), Modifier.weight(1f), suffix = "$symbol/kWh")
                            NumberField(e.offPeakSharePct, { v -> up { it.copy(cost = it.cost.copy(electricity = e.copy(offPeakSharePct = v))) } }, stringResource(R.string.off_peak_share), Modifier.weight(1f), suffix = "%", max = 100.0)
                        }
                    }
                    SwitchRow(stringResource(R.string.include_subscription), e.includeSubscription, { v -> up { it.copy(cost = it.cost.copy(electricity = e.copy(includeSubscription = v))) } })
                    if (e.includeSubscription) {
                        NumberField(e.subscriptionMonthly, { v -> up { it.copy(cost = it.cost.copy(electricity = e.copy(subscriptionMonthly = v))) } }, stringResource(R.string.subscription_monthly), Modifier.fillMaxWidth(), suffix = "$symbol/mois")
                    }
                    SwitchRow(stringResource(R.string.accessory_power), e.accessoryEnabled, { v -> up { it.copy(cost = it.cost.copy(electricity = e.copy(accessoryEnabled = v))) } })
                    if (e.accessoryEnabled) {
                        NumberField(e.accessoryPowerW, { v -> up { it.copy(cost = it.cost.copy(electricity = e.copy(accessoryPowerW = v))) } }, stringResource(R.string.accessory_watts), Modifier.fillMaxWidth(), suffix = "W")
                    }
                    NumberField(s.cost.monthlyPrintHours, { v -> up { it.copy(cost = it.cost.copy(monthlyPrintHours = v)) } }, stringResource(R.string.monthly_print_hours), Modifier.fillMaxWidth(), suffix = "h", min = 1.0)
                }
            }
            item {
                CollapsibleSection(stringResource(R.string.set_labor), icon = Icons.Filled.Engineering) {
                    NumberField(s.cost.hourlyRate, { v -> up { it.copy(cost = it.cost.copy(hourlyRate = v)) } }, stringResource(R.string.hourly_rate), Modifier.fillMaxWidth(), suffix = "$symbol/h")
                    LaborFields(s.cost.labor) { l -> up { it.copy(cost = it.cost.copy(labor = l)) } }
                    SwitchRow(stringResource(R.string.include_design), s.cost.includeDesign, { v -> up { it.copy(cost = it.cost.copy(includeDesign = v)) } })
                }
            }
            item {
                CollapsibleSection(stringResource(R.string.set_material), icon = Icons.Filled.Science) {
                    NumberField(s.cost.wastePct, { v -> up { it.copy(cost = it.cost.copy(wastePct = v)) } }, stringResource(R.string.waste), Modifier.fillMaxWidth(), suffix = "%", max = 100.0)
                    SwitchRow(stringResource(R.string.failure_override), s.cost.failureRateOverridePct != null, { v -> up { it.copy(cost = it.cost.copy(failureRateOverridePct = if (v) 8.0 else null)) } }, description = stringResource(R.string.failure_material_hint))
                    s.cost.failureRateOverridePct?.let { f ->
                        NumberField(f, { v -> up { it.copy(cost = it.cost.copy(failureRateOverridePct = v)) } }, stringResource(R.string.failure_rate), Modifier.fillMaxWidth(), suffix = "%", max = 95.0)
                    }
                }
            }
            item {
                CollapsibleSection(stringResource(R.string.set_consumables), icon = Icons.Filled.Inventory) {
                    s.cost.consumables.forEachIndexed { i, c ->
                        ConsumableEditor(c, symbol, onChange = { nc -> up { it.copy(cost = it.cost.copy(consumables = it.cost.consumables.toMutableList().also { l -> l[i] = nc })) } }, onRemove = {
                            up { it.copy(cost = it.cost.copy(consumables = it.cost.consumables.filterIndexed { j, _ -> j != i })) }
                        })
                        NeonDivider()
                    }
                    TextButton(onClick = { up { it.copy(cost = it.cost.copy(consumables = it.cost.consumables + ConsumableItem("Consommable", 0.5))) } }) {
                        Icon(Icons.Filled.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.add_consumable))
                    }
                }
            }
            item {
                val pk = s.cost.packaging
                CollapsibleSection(stringResource(R.string.set_packaging), icon = Icons.Filled.LocalShipping) {
                    SwitchRow(stringResource(R.string.packaging_enabled), pk.enabled, { v -> up { it.copy(cost = it.cost.copy(packaging = pk.copy(enabled = v))) } })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(pk.boxCost, { v -> up { it.copy(cost = it.cost.copy(packaging = pk.copy(boxCost = v))) } }, stringResource(R.string.box_cost), Modifier.weight(1f), suffix = symbol)
                        NumberField(pk.fillingCost, { v -> up { it.copy(cost = it.cost.copy(packaging = pk.copy(fillingCost = v))) } }, stringResource(R.string.filling_cost), Modifier.weight(1f), suffix = symbol)
                        NumberField(pk.labelCost, { v -> up { it.copy(cost = it.cost.copy(packaging = pk.copy(labelCost = v))) } }, stringResource(R.string.label_cost), Modifier.weight(1f), suffix = symbol)
                    }
                    SwitchRow(stringResource(R.string.shipping_enabled), pk.shippingEnabled, { v -> up { it.copy(cost = it.cost.copy(packaging = pk.copy(shippingEnabled = v))) } })
                    NumberField(pk.shippingCost, { v -> up { it.copy(cost = it.cost.copy(packaging = pk.copy(shippingCost = v))) } }, stringResource(R.string.shipping_cost), Modifier.fillMaxWidth(), suffix = symbol)
                }
            }
            item {
                val fc = s.cost.fixedCosts
                CollapsibleSection(stringResource(R.string.set_fixed), icon = Icons.Filled.Home) {
                    SwitchRow(stringResource(R.string.fixed_costs_enabled), fc.enabled, { v -> up { it.copy(cost = it.cost.copy(fixedCosts = fc.copy(enabled = v))) } })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(fc.monthlyRent, { v -> up { it.copy(cost = it.cost.copy(fixedCosts = fc.copy(monthlyRent = v))) } }, stringResource(R.string.rent), Modifier.weight(1f), suffix = symbol)
                        NumberField(fc.monthlySoftware, { v -> up { it.copy(cost = it.cost.copy(fixedCosts = fc.copy(monthlySoftware = v))) } }, stringResource(R.string.software), Modifier.weight(1f), suffix = symbol)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(fc.monthlyInsurance, { v -> up { it.copy(cost = it.cost.copy(fixedCosts = fc.copy(monthlyInsurance = v))) } }, stringResource(R.string.insurance), Modifier.weight(1f), suffix = symbol)
                        NumberField(fc.monthlyOther, { v -> up { it.copy(cost = it.cost.copy(fixedCosts = fc.copy(monthlyOther = v))) } }, stringResource(R.string.other_fixed), Modifier.weight(1f), suffix = symbol)
                    }
                    NumberField(fc.monthlyPrintHours, { v -> up { it.copy(cost = it.cost.copy(fixedCosts = fc.copy(monthlyPrintHours = v))) } }, stringResource(R.string.monthly_print_hours), Modifier.fillMaxWidth(), suffix = "h", min = 1.0)
                    Text(stringResource(R.string.fixed_per_hour, LocalMoney.current.format(fc.copy(enabled = true).perPrintHour, 3)), style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
                }
            }
            item {
                val p = s.pricing
                CollapsibleSection(stringResource(R.string.pricing_title), icon = Icons.Filled.Sell) {
                    SegmentedChoice(PricingMode.entries, p.mode, { it.label() }, { m -> up { it.copy(pricing = it.pricing.copy(mode = m)) } })
                    SegmentedChoice(MarginType.entries, p.marginType, { it.label() }, { m -> up { it.copy(pricing = it.pricing.copy(marginType = m)) } })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(p.floorMarginPct, { v -> up { it.copy(pricing = it.pricing.copy(floorMarginPct = v)) } }, stringResource(R.string.price_floor), Modifier.weight(1f), suffix = "%", max = 1000.0)
                        NumberField(p.marginPct, { v -> up { it.copy(pricing = it.pricing.copy(marginPct = v)) } }, stringResource(R.string.margin), Modifier.weight(1f), suffix = "%", max = 1000.0)
                        NumberField(p.premiumMarginPct, { v -> up { it.copy(pricing = it.pricing.copy(premiumMarginPct = v)) } }, stringResource(R.string.price_premium), Modifier.weight(1f), suffix = "%", max = 1000.0)
                    }
                    NumberField(p.machineHourlyRate, { v -> up { it.copy(pricing = it.pricing.copy(machineHourlyRate = v)) } }, stringResource(R.string.machine_rate), Modifier.fillMaxWidth(), suffix = "$symbol/h")
                    Text(stringResource(R.string.rounding), style = MaterialTheme.typography.labelLarge, color = holo.textMuted)
                    SegmentedChoice(RoundingMode.entries, p.rounding, { it.label() }, { r -> up { it.copy(pricing = it.pricing.copy(rounding = r)) } })
                    Text(stringResource(R.string.tiers_title), style = MaterialTheme.typography.labelLarge, color = holo.textMuted)
                    p.quantityTiers.forEachIndexed { i, t ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            NumberField(t.quantity.toDouble(), { v -> up { it.copy(pricing = it.pricing.copy(quantityTiers = it.pricing.quantityTiers.toMutableList().also { l -> l[i] = t.copy(quantity = v.roundToInt().coerceAtLeast(1)) })) } }, stringResource(R.string.tier_qty), Modifier.weight(1f), integer = true, min = 1.0)
                            NumberField(t.discountPct, { v -> up { it.copy(pricing = it.pricing.copy(quantityTiers = it.pricing.quantityTiers.toMutableList().also { l -> l[i] = t.copy(discountPct = v) })) } }, stringResource(R.string.tier_discount), Modifier.weight(1f), suffix = "%", max = 90.0)
                            IconButton(onClick = { up { it.copy(pricing = it.pricing.copy(quantityTiers = it.pricing.quantityTiers.filterIndexed { j, _ -> j != i })) } }) {
                                Icon(Icons.Filled.RemoveCircleOutline, stringResource(R.string.action_delete))
                            }
                        }
                    }
                    TextButton(onClick = { up { it.copy(pricing = it.pricing.copy(quantityTiers = it.pricing.quantityTiers + QuantityTier((it.pricing.quantityTiers.maxOfOrNull { t -> t.quantity } ?: 1) * 2, 0.0))) } }) {
                        Icon(Icons.Filled.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.add_tier))
                    }
                }
            }
            item {
                val p = s.pricing
                CollapsibleSection(stringResource(R.string.set_platforms), icon = Icons.Filled.Storefront) {
                    Text(stringResource(R.string.platforms_hint), style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
                    p.platforms.forEachIndexed { i, f ->
                        FeeEditor(
                            f,
                            symbol,
                            selected = f.id == p.selectedPlatformId,
                            onSelect = { up { it.copy(pricing = it.pricing.copy(selectedPlatformId = f.id)) } },
                            onChange = { nf ->
                                up { it.copy(pricing = it.pricing.copy(platforms = it.pricing.platforms.toMutableList().also { l -> l[i] = nf })) }
                            },
                            onRemove = if (p.platforms.size > 1) {
                                { up { it.copy(pricing = it.pricing.copy(platforms = it.pricing.platforms.filterIndexed { j, _ -> j != i })) } }
                            } else {
                                null
                            }
                        )
                    }
                    TextButton(onClick = { up { it.copy(pricing = it.pricing.copy(platforms = it.pricing.platforms + FeeProfile("p${System.currentTimeMillis()}", "Plateforme", 5.0, 0.0))) } }) {
                        Icon(Icons.Filled.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.add_platform))
                    }
                    NeonDivider()
                    Text(stringResource(R.string.payment), style = MaterialTheme.typography.labelLarge, color = holo.textMuted)
                    p.payments.forEachIndexed { i, f ->
                        FeeEditor(
                            f,
                            symbol,
                            selected = f.id == p.selectedPaymentId,
                            onSelect = { up { it.copy(pricing = it.pricing.copy(selectedPaymentId = f.id)) } },
                            onChange = { nf ->
                                up { it.copy(pricing = it.pricing.copy(payments = it.pricing.payments.toMutableList().also { l -> l[i] = nf })) }
                            },
                            onRemove = if (p.payments.size > 1) {
                                { up { it.copy(pricing = it.pricing.copy(payments = it.pricing.payments.filterIndexed { j, _ -> j != i })) } }
                            } else {
                                null
                            }
                        )
                    }
                }
            }
            item {
                val p = s.pricing
                CollapsibleSection(stringResource(R.string.fiscal_status), icon = Icons.Filled.AccountBalance) {
                    SegmentedChoice(FiscalStatus.entries, p.fiscalStatus, { it.label() }, { st -> up { it.copy(pricing = it.pricing.copy(fiscalStatus = st)) } })
                    if (p.fiscalStatus == FiscalStatus.MICRO_ENTREPRENEUR) {
                        NumberField(p.urssafPct, { v -> up { it.copy(pricing = it.pricing.copy(urssafPct = v)) } }, stringResource(R.string.urssaf_rate), Modifier.fillMaxWidth(), suffix = "%", max = 99.0)
                        Text(stringResource(R.string.urssaf_hint), style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
                    }
                    if (p.fiscalStatus != FiscalStatus.PARTICULIER) {
                        NumberField(p.vatPct, { v -> up { it.copy(pricing = it.pricing.copy(vatPct = v)) } }, stringResource(R.string.vat_rate), Modifier.fillMaxWidth(), suffix = "%", max = 99.0)
                        Text(stringResource(R.string.vat_hint), style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
                    } else {
                        Text(stringResource(R.string.individual_hint), style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
                    }
                }
            }
            item {
                val d = s.defaultSlice
                CollapsibleSection(stringResource(R.string.set_estimation), icon = Icons.Filled.Calculate) {
                    Text(stringResource(R.string.infill_value, d.infillPct.roundToInt()), style = MaterialTheme.typography.bodyMedium, color = holo.textPrimary)
                    Slider(value = d.infillPct.toFloat(), onValueChange = { v -> up { it.copy(defaultSlice = d.copy(infillPct = v.roundToInt().toDouble())) } }, valueRange = 0f..100f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(d.wallCount.toDouble(), { v -> up { it.copy(defaultSlice = d.copy(wallCount = v.roundToInt())) } }, stringResource(R.string.walls), Modifier.weight(1f), integer = true, max = 20.0)
                        NumberField(d.topBottomThicknessMm, { v -> up { it.copy(defaultSlice = d.copy(topBottomThicknessMm = v)) } }, stringResource(R.string.top_bottom), Modifier.weight(1f), suffix = "mm")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(d.layerHeight, { v -> up { it.copy(defaultSlice = d.copy(layerHeight = v)) } }, stringResource(R.string.layer_height), Modifier.weight(1f), suffix = "mm", min = 0.02)
                        NumberField(d.timeCorrection, { v -> up { it.copy(defaultSlice = d.copy(timeCorrection = v)) } }, stringResource(R.string.time_correction), Modifier.weight(1f), suffix = "×", min = 0.05)
                    }
                    SegmentedChoice(SupportLevel.entries, d.support, { it.label() }, { v -> up { it.copy(defaultSlice = d.copy(support = v, supportExtraPct = v.defaultExtraPct)) } })
                }
            }
            item {
                val c = s.company
                CollapsibleSection(stringResource(R.string.set_company), icon = Icons.Filled.Business) {
                    TextInput(c.name, { v -> up { it.copy(company = it.company.copy(name = v)) } }, stringResource(R.string.company_name), Modifier.fillMaxWidth())
                    TextInput(c.address, { v -> up { it.copy(company = it.company.copy(address = v)) } }, stringResource(R.string.company_address), Modifier.fillMaxWidth(), singleLine = false)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextInput(c.email, { v -> up { it.copy(company = it.company.copy(email = v)) } }, stringResource(R.string.company_email), Modifier.weight(1f))
                        TextInput(c.phone, { v -> up { it.copy(company = it.company.copy(phone = v)) } }, stringResource(R.string.company_phone), Modifier.weight(1f))
                    }
                    TextInput(c.siret, { v -> up { it.copy(company = it.company.copy(siret = v)) } }, stringResource(R.string.company_siret), Modifier.fillMaxWidth())
                    TextInput(c.quoteFooter, { v -> up { it.copy(company = it.company.copy(quoteFooter = v)) } }, stringResource(R.string.quote_footer), Modifier.fillMaxWidth(), singleLine = false)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NeonButton(stringResource(if (c.logoUri == null) R.string.choose_logo else R.string.change_logo), onClick = { logoLauncher.launch(arrayOf("image/*")) }, icon = Icons.Filled.Image, filled = false, modifier = Modifier.weight(1f))
                        if (c.logoUri != null) NeonButton(stringResource(R.string.remove_logo), onClick = { viewModel.setLogo(null) }, filled = false, modifier = Modifier.weight(1f))
                    }
                }
            }
            item {
                CollapsibleSection(stringResource(R.string.set_data), icon = Icons.Filled.Storage) {
                    NeonButton(stringResource(R.string.backup_export), onClick = { backupLauncher.launch("printcost3d-sauvegarde.json") }, icon = Icons.Filled.Backup, modifier = Modifier.fillMaxWidth())
                    NeonButton(stringResource(R.string.backup_restore), onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, icon = Icons.Filled.Restore, filled = false, modifier = Modifier.fillMaxWidth())
                    NeonButton(stringResource(R.string.action_export_csv), onClick = { viewModel.exportCsv() }, icon = Icons.Filled.TableView, filled = false, modifier = Modifier.fillMaxWidth())
                    NeonButton(stringResource(R.string.reset_settings), onClick = { confirmReset = true }, icon = Icons.Filled.RestartAlt, filled = false, modifier = Modifier.fillMaxWidth())
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text("PRINTCOST 3D", style = MaterialTheme.typography.titleMedium.copy(brush = holo.neonBrush))
                    Text(stringResource(R.string.about_text, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.reset_settings)) },
            text = { Text(stringResource(R.string.reset_settings_text)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.reset()
                    confirmReset = false
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@Composable
private fun ConsumableEditor(c: ConsumableItem, symbol: String, onChange: (ConsumableItem) -> Unit, onRemove: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = c.enabled, onCheckedChange = { onChange(c.copy(enabled = it)) })
            Spacer(Modifier.width(8.dp))
            TextInput(c.name, { onChange(c.copy(name = it)) }, stringResource(R.string.consumable_name), Modifier.weight(1f))
            IconButton(onClick = onRemove) { Icon(Icons.Filled.RemoveCircleOutline, stringResource(R.string.action_delete)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            NumberField(c.cost, { onChange(c.copy(cost = it)) }, stringResource(R.string.price), Modifier.weight(1f), suffix = symbol)
            FilterChip(selected = c.perUnit, onClick = { onChange(c.copy(perUnit = true)) }, label = { Text(stringResource(R.string.per_unit)) })
            FilterChip(selected = !c.perUnit, onClick = { onChange(c.copy(perUnit = false)) }, label = { Text(stringResource(R.string.flat_rate)) })
        }
    }
}

@Composable
private fun FeeEditor(f: FeeProfile, symbol: String, selected: Boolean, onSelect: () -> Unit, onChange: (FeeProfile) -> Unit, onRemove: (() -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = onSelect)
            TextInput(f.name, { onChange(f.copy(name = it)) }, stringResource(R.string.fee_name), Modifier.weight(1f))
            if (onRemove != null) IconButton(onClick = onRemove) { Icon(Icons.Filled.RemoveCircleOutline, stringResource(R.string.action_delete)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(f.percentFee, { onChange(f.copy(percentFee = it)) }, stringResource(R.string.fee_percent), Modifier.weight(1f), suffix = "%", max = 99.0)
            NumberField(f.fixedFee, { onChange(f.copy(fixedFee = it)) }, stringResource(R.string.fee_fixed), Modifier.weight(1f), suffix = symbol)
        }
    }
}
