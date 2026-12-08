package com.printcost3d.core.engine

import com.printcost3d.core.model.CostSettings
import com.printcost3d.core.model.Filament
import com.printcost3d.core.model.PricingSettings
import com.printcost3d.core.model.Printer
import com.printcost3d.core.model.Project
import kotlinx.serialization.Serializable

@Serializable
data class QuoteResult(
    val breakdown: CostBreakdown,
    val pricing: PricingResult,
    val tiers: List<TierPrice>
)

/** Point d'entrée unique : coût de revient + prix conseillés + prix dégressifs. */
object QuoteCalculator {
    fun compute(
        project: Project,
        printers: List<Printer>,
        filaments: List<Filament>,
        cost: CostSettings,
        pricing: PricingSettings
    ): QuoteResult {
        val printerMap = printers.associateBy { it.id }
        val filamentMap = filaments.associateBy { it.id }
        val engine = CostEngine(cost)
        val breakdown = engine.computeProject(project, printerMap, filamentMap)
        val pricingEngine = PricingEngine(pricing)
        val result = pricingEngine.price(breakdown)
        val tiers = pricingEngine.quantityTiers { m -> engine.computeProject(project, printerMap, filamentMap, m) }
        return QuoteResult(breakdown, result, tiers)
    }
}
