package com.printcost3d.core.engine

import com.printcost3d.core.model.MarginType
import com.printcost3d.core.model.PricingMode
import com.printcost3d.core.model.PricingSettings
import com.printcost3d.core.model.RoundingMode
import kotlinx.serialization.Serializable
import kotlin.math.ceil
import kotlin.math.floor

@Serializable
data class PriceDetail(
    /** Prix payé par le client (TTC si TVA > 0). */
    val priceTtc: Double,
    val priceHt: Double,
    val vat: Double,
    val platformFees: Double,
    val paymentFees: Double,
    val contributions: Double,
    /** Ce qui reste après frais, TVA et cotisations. */
    val netRevenue: Double,
    val cost: Double,
    val netProfit: Double,
    /** Marge réelle : bénéfice net / prix HT. */
    val realMarginPct: Double,
    /** Taux de marque (markup) : bénéfice net / coût. */
    val markupPct: Double,
    /** € gagnés par heure de travail (bénéfice + rémunération de la main-d'œuvre). */
    val effectiveHourlyRate: Double,
    /** Bénéfice net par heure d'impression. */
    val profitPerPrintHour: Double,
    val feasible: Boolean = true,
)

@Serializable
data class TierPrice(
    val quantity: Int,
    val unitCost: Double,
    val unitPrice: Double,
    val totalPrice: Double,
    val unitProfit: Double,
    val discountPct: Double,
)

@Serializable
data class PricingResult(
    val recommended: PriceDetail,
    val floor: PriceDetail,
    val premium: PriceDetail,
    val perUnitPrice: Double,
    val showVat: Boolean,
)

/**
 * Calcule le prix de vente à partir du coût de revient, en tenant compte des frais de plateforme,
 * des frais de paiement, de la TVA et des cotisations (calcul inversé).
 */
class PricingEngine(private val settings: PricingSettings) {

    /** Bénéfice net visé pour un coût donné, selon le mode et la marge. */
    fun targetNetRevenue(cost: Double, marginPct: Double, breakdown: CostBreakdown? = null): Double = when (settings.mode) {
        PricingMode.MACHINE_HOURLY -> {
            if (breakdown != null) {
                breakdown.printHours * settings.machineHourlyRate + breakdown.directNonMachine
            } else {
                cost
            }
        }
        else -> applyMargin(cost, marginPct)
    }

    fun applyMargin(cost: Double, marginPct: Double): Double = when (settings.marginType) {
        MarginType.MARKUP -> cost * (1 + marginPct / 100.0)
        MarginType.TARGET_MARGIN -> {
            val m = (marginPct / 100.0).coerceIn(0.0, 0.95)
            cost / (1 - m)
        }
    }

    /**
     * Calcul inversé : prix TTC T tel que
     * T/(1+tva)·(1−cotisations) − (frais%)·T − frais fixes = revenu net visé.
     */
    fun priceForNetRevenue(netTarget: Double): Pair<Double, Boolean> {
        val v = settings.effectiveVatPct / 100.0
        val u = settings.effectiveContributionPct / 100.0
        val pct = (settings.platform.percentFee + settings.payment.percentFee) / 100.0
        val fixed = settings.platform.fixedFee + settings.payment.fixedFee
        val denominator = (1 - u) / (1 + v) - pct
        if (denominator <= 0.0001) return netTarget to false
        return (netTarget + fixed) / denominator to true
    }

    fun round(price: Double): Double = when (settings.rounding) {
        RoundingMode.NONE -> roundCents(price)
        RoundingMode.INTEGER -> ceil(price - 1e-9)
        RoundingMode.X90 -> endingWith(price, 0.90)
        RoundingMode.X99 -> endingWith(price, 0.99)
    }

    private fun endingWith(price: Double, ending: Double): Double {
        val base = floor(price)
        val candidate = base + ending
        return roundCents(if (candidate + 1e-9 >= price) candidate else candidate + 1)
    }

    /** Détaille un prix TTC donné : frais, TVA, cotisations, bénéfice. */
    fun detail(priceTtc: Double, cost: Double, laborCost: Double, laborHours: Double, printHours: Double, feasible: Boolean = true): PriceDetail {
        val v = settings.effectiveVatPct / 100.0
        val ht = priceTtc / (1 + v)
        val vat = priceTtc - ht
        val platformFees = if (priceTtc > 0) priceTtc * settings.platform.percentFee / 100.0 + settings.platform.fixedFee else 0.0
        val paymentFees = if (priceTtc > 0) priceTtc * settings.payment.percentFee / 100.0 + settings.payment.fixedFee else 0.0
        val contributions = ht * settings.effectiveContributionPct / 100.0
        val net = ht - platformFees - paymentFees - contributions
        val profit = net - cost
        val workHours = laborHours
        return PriceDetail(
            priceTtc = priceTtc,
            priceHt = ht,
            vat = vat,
            platformFees = platformFees,
            paymentFees = paymentFees,
            contributions = contributions,
            netRevenue = net,
            cost = cost,
            netProfit = profit,
            realMarginPct = if (ht > 0) profit / ht * 100.0 else 0.0,
            markupPct = if (cost > 0) profit / cost * 100.0 else 0.0,
            effectiveHourlyRate = if (workHours > 0) (profit + laborCost) / workHours else 0.0,
            profitPerPrintHour = if (printHours > 0) profit / printHours else 0.0,
            feasible = feasible,
        )
    }

    private fun priceFor(breakdown: CostBreakdown, marginPct: Double): PriceDetail {
        val cost = breakdown.total
        val net = targetNetRevenue(cost, marginPct, breakdown)
        val (raw, feasible) = priceForNetRevenue(net)
        val rounded = round(raw)
        val labor = breakdown.amounts[CostCategory.LABOR] ?: 0.0
        return detail(rounded, cost, labor, breakdown.laborHours, breakdown.printHours, feasible)
    }

    fun price(breakdown: CostBreakdown): PricingResult {
        val recommended = priceFor(breakdown, settings.marginPct)
        val floorPrice = priceFor(breakdown, settings.floorMarginPct)
        val premium = priceFor(breakdown, settings.premiumMarginPct)
        val qty = breakdown.totalQuantity.coerceAtLeast(1)
        return PricingResult(
            recommended = recommended,
            floor = floorPrice,
            premium = premium,
            perUnitPrice = roundCents(recommended.priceTtc / qty),
            showVat = settings.effectiveVatPct > 0,
        )
    }

    /**
     * Prix dégressifs : le coût est recalculé pour chaque quantité (les frais fixes par commande
     * sont amortis), puis la remise du palier est appliquée sur le prix, sans descendre sous le
     * prix plancher qui couvre le coût et les frais.
     */
    fun quantityTiers(costForMultiplier: (Int) -> CostBreakdown): List<TierPrice> {
        val base = costForMultiplier(1)
        val baseUnits = base.totalQuantity.coerceAtLeast(1)
        return settings.quantityTiers.sortedBy { it.quantity }.filter { it.quantity > 0 }.map { tier ->
            val breakdown = costForMultiplier(tier.quantity)
            val units = breakdown.totalQuantity.coerceAtLeast(1)
            val target = targetNetRevenue(breakdown.total, settings.marginPct, breakdown)
            val (raw, _) = priceForNetRevenue(target)
            val (breakEven, _) = priceForNetRevenue(breakdown.total)
            val discounted = (raw * (1 - tier.discountPct / 100.0)).coerceAtLeast(breakEven)
            val unitPrice = round(discounted / units)
            val total = unitPrice * units
            val d = detail(total, breakdown.total, 0.0, 0.0, 0.0)
            TierPrice(
                quantity = tier.quantity * baseUnits,
                unitCost = breakdown.total / units,
                unitPrice = unitPrice,
                totalPrice = roundCents(total),
                unitProfit = d.netProfit / units,
                discountPct = tier.discountPct,
            )
        }
    }

    companion object {
        fun roundCents(v: Double): Double = Math.round(v * 100.0) / 100.0
    }
}
