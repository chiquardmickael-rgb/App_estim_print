package com.printcost3d.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.printcost3d.R
import com.printcost3d.core.engine.CostCategory
import com.printcost3d.core.engine.PriceDetail
import com.printcost3d.core.engine.QuoteResult
import com.printcost3d.core.model.FiscalStatus
import com.printcost3d.core.model.MarginType
import com.printcost3d.core.model.PricingMode
import com.printcost3d.core.model.RoundingMode
import com.printcost3d.data.AppSettings
import com.printcost3d.ui.components.*
import com.printcost3d.ui.theme.LocalHolo
import com.printcost3d.ui.theme.NumberStyle

@Composable
fun ResultCard(result: QuoteResult, settings: AppSettings) {
    val holo = LocalHolo.current
    val money = LocalMoney.current
    val b = result.breakdown
    val p = result.pricing
    val r = p.recommended
    GlassCard(Modifier.fillMaxWidth().parallaxTilt(), glow = true, strong = true) {
        SectionTitle(stringResource(R.string.result_title), icon = Icons.Filled.Insights)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.cost_total), style = MaterialTheme.typography.labelMedium, color = holo.textMuted)
                AnimatedAmount(b.total, { money.format(it) }, NumberStyle.copy(fontSize = 26.sp), holo.textPrimary)
                Text(stringResource(R.string.cost_per_piece_value, money.format(b.perUnit)), style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.price_recommended) + if (p.showVat) " TTC" else "", style = MaterialTheme.typography.labelMedium, color = holo.textMuted)
                AnimatedAmount(r.priceTtc, { money.format(it) }, NumberStyle.copy(fontSize = 30.sp, brush = holo.neonBrush), holo.accent)
                if (b.totalQuantity > 1) {
                    Text(stringResource(R.string.price_per_piece_value, money.format(p.perUnitPrice)), style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
                }
            }
        }
        if (!r.feasible) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.price_not_feasible), color = holo.negative, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(14.dp))
        NeonDivider()
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiTile(stringResource(R.string.net_profit), money.format(r.netProfit), if (r.netProfit >= 0) holo.positive else holo.negative, Modifier.weight(1f))
            KpiTile(stringResource(R.string.real_margin), r.realMarginPct.pct(1), holo.accent2, Modifier.weight(1f))
            KpiTile(stringResource(R.string.hourly_rate_effective), if (b.laborHours > 0) "${money.format(r.effectiveHourlyRate, 0)}/h" else "—", holo.accent3, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniStat(Icons.Filled.Schedule, formatHours(b.printHours), stringResource(R.string.stat_print_time), Modifier.weight(1f))
            MiniStat(Icons.Filled.Scale, "${b.filamentGrams.fmt(1)} g", stringResource(R.string.stat_filament), Modifier.weight(1f))
            MiniStat(Icons.Filled.Bolt, "${b.energyKwh.fmt(2)} kWh", stringResource(R.string.stat_energy), Modifier.weight(1f))
        }
        if (settings.pricing.mode == PricingMode.TIERS) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PriceChip(stringResource(R.string.price_floor), p.floor.priceTtc, Modifier.weight(1f))
                PriceChip(stringResource(R.string.price_recommended_short), r.priceTtc, Modifier.weight(1f), highlight = true)
                PriceChip(stringResource(R.string.price_premium), p.premium.priceTtc, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(12.dp))
        PriceDetailLines(r, p.showVat, settings)
        b.warnings.distinct().forEach {
            Text(it, color = holo.warning, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PriceDetailLines(r: PriceDetail, showVat: Boolean, settings: AppSettings) {
    val money = LocalMoney.current
    val holo = LocalHolo.current

    @Composable
    fun line(label: String, value: String, color: Color = holo.textPrimary) {
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = holo.textMuted, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = color)
        }
    }
    if (showVat) {
        line(stringResource(R.string.price_ht), money.format(r.priceHt))
        line("${stringResource(R.string.vat)} (${settings.pricing.vatPct.fmt(1)} %)", money.format(r.vat))
    }
    if (r.platformFees > 0) line(stringResource(R.string.platform_fees, settings.pricing.platform.name), "− ${money.format(r.platformFees)}")
    if (r.paymentFees > 0) line(stringResource(R.string.payment_fees, settings.pricing.payment.name), "− ${money.format(r.paymentFees)}")
    if (r.contributions > 0) line(stringResource(R.string.contributions), "− ${money.format(r.contributions)}")
    line(stringResource(R.string.net_revenue), money.format(r.netRevenue))
    line(stringResource(R.string.cost_total), "− ${money.format(r.cost)}")
    line(stringResource(R.string.net_profit), money.format(r.netProfit), if (r.netProfit >= 0) holo.positive else holo.negative)
    if (r.profitPerPrintHour != 0.0) line(stringResource(R.string.profit_per_machine_hour), "${money.format(r.profitPerPrintHour)}/h")
}

@Composable
private fun KpiTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val holo = LocalHolo.current
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.10f))
            .padding(10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = holo.textMuted, maxLines = 2)
        Spacer(Modifier.height(2.dp))
        Text(value, style = NumberStyle.copy(fontSize = 14.sp), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MiniStat(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String, modifier: Modifier = Modifier) {
    val holo = LocalHolo.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = holo.accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Column {
            Text(value, style = MaterialTheme.typography.labelMedium, color = holo.textPrimary, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = holo.textMuted, maxLines = 1)
        }
    }
}

@Composable
private fun PriceChip(label: String, value: Double, modifier: Modifier = Modifier, highlight: Boolean = false) {
    val holo = LocalHolo.current
    val money = LocalMoney.current
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlight) holo.accent.copy(alpha = 0.18f) else holo.glassFill)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = holo.textMuted)
        Text(money.format(value), style = NumberStyle.copy(fontSize = 14.sp), color = if (highlight) holo.accent else holo.textPrimary)
    }
}

@Composable
fun BreakdownCard(result: QuoteResult) {
    val holo = LocalHolo.current
    val money = LocalMoney.current
    val b = result.breakdown
    val palette = holo.chartPalette
    val slices = CostCategory.entries.mapIndexed { i, c -> DonutSlice(c.label(), b.amounts[c] ?: 0.0, palette[i % palette.size]) }
    val description = slices.filter { it.value > 0 }.joinToString(", ") { "${it.label} ${money.format(it.value)}" }
    GlassCard(Modifier.fillMaxWidth().parallaxTilt(0.6f)) {
        SectionTitle(stringResource(R.string.breakdown_title), icon = Icons.Filled.DonutLarge)
        Spacer(Modifier.height(8.dp))
        Donut3D(slices, Modifier.fillMaxWidth().height(190.dp), description = description)
        Spacer(Modifier.height(8.dp))
        slices.forEachIndexed { i, s ->
            val share = b.share(CostCategory.entries[i])
            if (s.value > 0.0) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(s.color))
                    Spacer(Modifier.width(10.dp))
                    Text(s.label, style = MaterialTheme.typography.bodyMedium, color = holo.textPrimary, modifier = Modifier.weight(1f))
                    Text(money.format(s.value), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = holo.textPrimary)
                    Text((share * 100).pct(1), style = MaterialTheme.typography.bodySmall, color = holo.textMuted, modifier = Modifier.width(64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
                LinearProgressIndicator(
                    progress = { share.toFloat() },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                    color = s.color,
                    trackColor = s.color.copy(alpha = 0.12f),
                    drawStopIndicator = {}
                )
            }
        }
        if (b.parts.size > 1) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.per_part_title), style = MaterialTheme.typography.labelLarge, color = holo.textMuted)
            b.parts.forEach { pc ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text("${pc.name} × ${pc.quantity}", style = MaterialTheme.typography.bodySmall, color = holo.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${money.format(pc.total)} (${money.format(pc.perUnit)}/u)", style = MaterialTheme.typography.bodySmall, color = holo.textMuted)
                }
            }
        }
    }
}

@Composable
fun TiersCard(result: QuoteResult) {
    if (result.tiers.size < 2) return
    val holo = LocalHolo.current
    val money = LocalMoney.current
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.tiers_title), icon = Icons.Filled.Layers)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf(R.string.tier_qty, R.string.tier_unit_cost, R.string.tier_unit_price, R.string.tier_total).forEach {
                Text(stringResource(it), style = MaterialTheme.typography.labelSmall, color = holo.textMuted, modifier = Modifier.weight(1f))
            }
        }
        result.tiers.forEach { t ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text("${t.quantity}${if (t.discountPct > 0) " (−${t.discountPct.fmt(0)} %)" else ""}", style = MaterialTheme.typography.bodySmall, color = holo.textPrimary, modifier = Modifier.weight(1f))
                Text(money.format(t.unitCost), style = MaterialTheme.typography.bodySmall, color = holo.textMuted, modifier = Modifier.weight(1f))
                Text(money.format(t.unitPrice), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = holo.accent, modifier = Modifier.weight(1f))
                Text(money.format(t.totalPrice), style = MaterialTheme.typography.bodySmall, color = holo.textPrimary, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun PricingPanel(state: EditorUiState, viewModel: EditorViewModel) {
    val pricing = state.settings.pricing
    val holo = LocalHolo.current
    CollapsibleSection(stringResource(R.string.pricing_title), icon = Icons.Filled.Sell) {
        Text(stringResource(R.string.pricing_mode), style = MaterialTheme.typography.labelLarge, color = holo.textMuted)
        SegmentedChoice(PricingMode.entries, pricing.mode, { it.label() }, { m -> viewModel.updatePricing { it.copy(mode = m) } })
        if (pricing.mode == PricingMode.MACHINE_HOURLY) {
            NumberField(pricing.machineHourlyRate, { v -> viewModel.updatePricing { it.copy(machineHourlyRate = v) } }, stringResource(R.string.machine_rate), Modifier.fillMaxWidth(), suffix = "${LocalMoney.current.symbol}/h")
        } else {
            SegmentedChoice(MarginType.entries, pricing.marginType, { it.label() }, { m -> viewModel.updatePricing { it.copy(marginType = m) } })
            Text(stringResource(R.string.margin_value, pricing.marginPct.fmt(0)), style = MaterialTheme.typography.bodyMedium, color = holo.textPrimary)
            Slider(
                value = pricing.marginPct.toFloat().coerceIn(0f, 300f),
                onValueChange = { v -> viewModel.updatePricing { it.copy(marginPct = Math.round(v).toDouble()) } },
                valueRange = 0f..(if (pricing.marginType == MarginType.TARGET_MARGIN) 90f else 300f),
                colors = SliderDefaults.colors(thumbColor = holo.accent3, activeTrackColor = holo.accent3)
            )
        }
        DropdownField(
            label = stringResource(R.string.platform),
            options = pricing.platforms,
            selected = pricing.platform,
            optionLabel = { "${it.name} (${it.percentFee.fmt(1)} % + ${it.fixedFee.fmt(2)})" },
            onSelect = { f -> viewModel.updatePricing { it.copy(selectedPlatformId = f.id) } },
            modifier = Modifier.fillMaxWidth()
        )
        DropdownField(
            label = stringResource(R.string.payment),
            options = pricing.payments,
            selected = pricing.payment,
            optionLabel = { "${it.name} (${it.percentFee.fmt(1)} % + ${it.fixedFee.fmt(2)})" },
            onSelect = { f -> viewModel.updatePricing { it.copy(selectedPaymentId = f.id) } },
            modifier = Modifier.fillMaxWidth()
        )
        Text(stringResource(R.string.fiscal_status), style = MaterialTheme.typography.labelLarge, color = holo.textMuted)
        SegmentedChoice(FiscalStatus.entries, pricing.fiscalStatus, { it.label() }, { s -> viewModel.updatePricing { it.copy(fiscalStatus = s) } })
        if (pricing.fiscalStatus == FiscalStatus.MICRO_ENTREPRENEUR) {
            NumberField(pricing.urssafPct, { v -> viewModel.updatePricing { it.copy(urssafPct = v) } }, stringResource(R.string.urssaf_rate), Modifier.fillMaxWidth(), suffix = "%", max = 99.0)
        }
        if (pricing.fiscalStatus != FiscalStatus.PARTICULIER) {
            NumberField(pricing.vatPct, { v -> viewModel.updatePricing { it.copy(vatPct = v) } }, stringResource(R.string.vat_rate), Modifier.fillMaxWidth(), suffix = "%", max = 99.0)
        }
        Text(stringResource(R.string.rounding), style = MaterialTheme.typography.labelLarge, color = holo.textMuted)
        SegmentedChoice(RoundingMode.entries, pricing.rounding, { it.label() }, { r -> viewModel.updatePricing { it.copy(rounding = r) } })
    }
}

@Composable
fun AdvancedCostPanel(state: EditorUiState, viewModel: EditorViewModel) {
    val cost = state.settings.cost
    val symbol = LocalMoney.current.symbol
    CollapsibleSection(stringResource(R.string.advanced_title), icon = Icons.Filled.Tune) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(cost.electricity.pricePerKwh, { v -> viewModel.updateCost { it.copy(electricity = it.electricity.copy(pricePerKwh = v)) } }, stringResource(R.string.kwh_price), Modifier.weight(1f), suffix = "$symbol/kWh")
            NumberField(cost.hourlyRate, { v -> viewModel.updateCost { it.copy(hourlyRate = v) } }, stringResource(R.string.hourly_rate), Modifier.weight(1f), suffix = "$symbol/h")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(cost.wastePct, { v -> viewModel.updateCost { it.copy(wastePct = v) } }, stringResource(R.string.waste), Modifier.weight(1f), suffix = "%", max = 100.0)
            NumberField(cost.failureRateOverridePct ?: 0.0, { v -> viewModel.updateCost { it.copy(failureRateOverridePct = v) } }, stringResource(R.string.failure_rate), Modifier.weight(1f), suffix = "%", max = 95.0)
        }
        if (cost.failureRateOverridePct != null) {
            TextButton(onClick = { viewModel.updateCost { it.copy(failureRateOverridePct = null) } }) { Text(stringResource(R.string.failure_use_material)) }
        } else {
            Text(stringResource(R.string.failure_material_hint), style = MaterialTheme.typography.bodySmall, color = LocalHolo.current.textMuted)
        }
        SwitchRow(stringResource(R.string.accessory_power), cost.electricity.accessoryEnabled, { on -> viewModel.updateCost { it.copy(electricity = it.electricity.copy(accessoryEnabled = on)) } })
        SwitchRow(stringResource(R.string.packaging_enabled), cost.packaging.enabled, { on -> viewModel.updateCost { it.copy(packaging = it.packaging.copy(enabled = on)) } })
        SwitchRow(stringResource(R.string.shipping_enabled), cost.packaging.shippingEnabled, { on -> viewModel.updateCost { it.copy(packaging = it.packaging.copy(shippingEnabled = on)) } })
        if (cost.packaging.shippingEnabled) {
            NumberField(cost.packaging.shippingCost, { v -> viewModel.updateCost { it.copy(packaging = it.packaging.copy(shippingCost = v)) } }, stringResource(R.string.shipping_cost), Modifier.fillMaxWidth(), suffix = symbol)
        }
        SwitchRow(stringResource(R.string.include_design), cost.includeDesign, { on -> viewModel.updateCost { it.copy(includeDesign = on) } })
        SwitchRow(stringResource(R.string.fixed_costs_enabled), cost.fixedCosts.enabled, { on -> viewModel.updateCost { it.copy(fixedCosts = it.fixedCosts.copy(enabled = on)) } })
        Text(stringResource(R.string.advanced_hint), style = MaterialTheme.typography.bodySmall, color = LocalHolo.current.textMuted)
    }
}
