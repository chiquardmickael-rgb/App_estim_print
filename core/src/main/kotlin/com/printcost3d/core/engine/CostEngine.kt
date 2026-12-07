package com.printcost3d.core.engine

import com.printcost3d.core.model.CostSettings
import com.printcost3d.core.model.Filament
import com.printcost3d.core.model.Part
import com.printcost3d.core.model.Printer
import com.printcost3d.core.model.Project
import kotlinx.serialization.Serializable

/** Postes de coût, dans l'ordre d'affichage. */
@Serializable
enum class CostCategory(val label: String) {
    FILAMENT("Filament"),
    ELECTRICITY("Électricité"),
    DEPRECIATION("Amortissement"),
    MAINTENANCE("Usure / maintenance"),
    CONSUMABLES("Consommables"),
    LABOR("Main-d'œuvre"),
    FAILURE("Taux d'échec"),
    PACKAGING("Emballage / expédition"),
    FIXED("Frais fixes"),
}

@Serializable
data class PartCost(
    val partId: String,
    val name: String,
    val quantity: Int,
    val amounts: Map<CostCategory, Double>,
    val printHours: Double,
    val filamentGrams: Double,
    val laborHours: Double,
    val energyKwh: Double,
) {
    val total: Double get() = amounts.values.sum()
    val perUnit: Double get() = if (quantity > 0) total / quantity else total
}

@Serializable
data class CostBreakdown(
    val parts: List<PartCost>,
    val amounts: Map<CostCategory, Double>,
    val totalQuantity: Int,
    val printHours: Double,
    val filamentGrams: Double,
    val laborHours: Double,
    val energyKwh: Double,
    val warnings: List<String> = emptyList(),
) {
    val total: Double get() = amounts.values.sum()
    val perUnit: Double get() = if (totalQuantity > 0) total / totalQuantity else total
    fun share(category: CostCategory): Double = if (total > 0) (amounts[category] ?: 0.0) / total else 0.0

    /** Coûts directement liés à la machine et à la matière (base du mode « taux horaire machine »). */
    val directNonMachine: Double
        get() = listOf(CostCategory.FILAMENT, CostCategory.CONSUMABLES, CostCategory.LABOR, CostCategory.PACKAGING)
            .sumOf { amounts[it] ?: 0.0 }
}

/**
 * Moteur de calcul du coût de revient.
 *
 * Toutes les quantités sont exprimées par exemplaire dans [Part] puis multipliées par la quantité.
 */
class CostEngine(private val settings: CostSettings) {

    fun computeProject(
        project: Project,
        printers: Map<Long, Printer>,
        filaments: Map<Long, Filament>,
        quantityMultiplier: Int = 1,
    ): CostBreakdown {
        val warnings = mutableListOf<String>()
        val partCosts = project.parts.map { part ->
            val printer = printers[part.printerId] ?: printers.values.firstOrNull()
            if (printer == null) {
                warnings += "Aucune imprimante pour « ${part.name} »."
            }
            computePart(part, printer ?: FALLBACK_PRINTER, filaments, quantityMultiplier, warnings)
        }

        val amounts = CostCategory.entries.associateWith { cat -> partCosts.sumOf { it.amounts[cat] ?: 0.0 } }.toMutableMap()
        // Consommables au forfait et emballage : une fois par projet.
        val flatConsumables = settings.consumables.filter { it.enabled && !it.perUnit }.sumOf { it.cost }
        amounts[CostCategory.CONSUMABLES] = (amounts[CostCategory.CONSUMABLES] ?: 0.0) + flatConsumables
        amounts[CostCategory.PACKAGING] = (amounts[CostCategory.PACKAGING] ?: 0.0) +
            settings.packaging.packagingTotal + settings.packaging.shippingTotal

        return CostBreakdown(
            parts = partCosts,
            amounts = amounts,
            totalQuantity = partCosts.sumOf { it.quantity },
            printHours = partCosts.sumOf { it.printHours },
            filamentGrams = partCosts.sumOf { it.filamentGrams },
            laborHours = partCosts.sumOf { it.laborHours },
            energyKwh = partCosts.sumOf { it.energyKwh },
            warnings = warnings,
        )
    }

    fun computePart(
        part: Part,
        printer: Printer,
        filaments: Map<Long, Filament>,
        quantityMultiplier: Int = 1,
        warnings: MutableList<String> = mutableListOf(),
    ): PartCost {
        val qty = (part.quantity.coerceAtLeast(0) * quantityMultiplier.coerceAtLeast(1))
        val hoursPerUnit = (part.printMinutes.coerceAtLeast(0.0)) / 60.0
        val hours = hoursPerUnit * qty

        // 1. Filament (+ purge, tour de purge, déchet)
        var filamentCostUnit = 0.0
        var gramsUnit = 0.0
        part.filamentLines.forEach { line ->
            val f = filaments[line.filamentId]
            if (f == null) {
                warnings += "Filament introuvable pour « ${part.name} »."
            }
            val ppg = f?.pricePerGram ?: 0.0
            filamentCostUnit += line.grams.coerceAtLeast(0.0) * ppg
            gramsUnit += line.grams.coerceAtLeast(0.0)
        }
        val weightedPricePerGram = if (gramsUnit > 0) filamentCostUnit / gramsUnit else part.filamentLines.firstNotNullOfOrNull { filaments[it.filamentId]?.pricePerGram } ?: 0.0
        val purgeGramsUnit = part.colorChanges.coerceAtLeast(0) * printer.purgePerChangeG + part.purgeTowerG.coerceAtLeast(0.0)
        val wasteFactor = 1.0 + settings.wastePct.coerceAtLeast(0.0) / 100.0
        val totalGramsUnit = (gramsUnit + purgeGramsUnit) * wasteFactor
        val filamentCost = (filamentCostUnit + purgeGramsUnit * weightedPricePerGram) * wasteFactor * qty

        // 2. Électricité
        val elec = settings.electricity
        val preheatKwhUnit = printer.preheatPowerW * printer.preheatMinutes / 60.0 / 1000.0
        val printKwhUnit = printer.averagePowerW * hoursPerUnit / 1000.0
        val accessoryKwhUnit = if (elec.accessoryEnabled) elec.accessoryPowerW * hoursPerUnit / 1000.0 else 0.0
        val energyKwh = (preheatKwhUnit + printKwhUnit + accessoryKwhUnit) * qty
        val subscriptionShare = if (elec.includeSubscription && settings.monthlyPrintHours > 0) {
            elec.subscriptionMonthly / settings.monthlyPrintHours * hours
        } else {
            0.0
        }
        val electricityCost = energyKwh * elec.effectivePricePerKwh + subscriptionShare

        // 3. Amortissement, 4. Maintenance
        val depreciation = printer.depreciationPerHour * hours
        val maintenance = printer.maintenancePerHour * hours

        // 5. Consommables (par exemplaire)
        val perUnitConsumables = settings.consumables.filter { it.enabled && it.perUnit }.sumOf { it.cost }
        val consumables = (perUnitConsumables + part.extraConsumables.coerceAtLeast(0.0)) * qty

        // 6. Main-d'œuvre
        val labor = part.labor ?: settings.labor
        val onceMinutes = labor.preparation + if (settings.includeDesign) labor.design else 0.0
        val perUnitMinutes = labor.launch + labor.supportRemoval + labor.postProcessing + labor.assembly
        val laborHours = (onceMinutes.coerceAtLeast(0.0) + perUnitMinutes.coerceAtLeast(0.0) * qty) / 60.0
        val laborCost = if (qty > 0) laborHours * settings.hourlyRate else 0.0

        // 7. Taux d'échec : la matière et le temps machine d'une impression ratée sont perdus.
        val failurePct = settings.failureRateOverridePct
            ?: part.filamentLines.mapNotNull { filaments[it.filamentId]?.effectiveFailureRatePct }.maxOrNull()
            ?: 5.0
        val failureBase = filamentCost + electricityCost + depreciation + maintenance
        val failureCost = failureBase * (failurePct.coerceIn(0.0, 95.0) / 100.0)

        // 9. Frais fixes
        val fixed = settings.fixedCosts.perPrintHour * hours

        val amounts = mapOf(
            CostCategory.FILAMENT to filamentCost,
            CostCategory.ELECTRICITY to electricityCost,
            CostCategory.DEPRECIATION to depreciation,
            CostCategory.MAINTENANCE to maintenance,
            CostCategory.CONSUMABLES to consumables,
            CostCategory.LABOR to laborCost,
            CostCategory.FAILURE to failureCost,
            CostCategory.PACKAGING to 0.0,
            CostCategory.FIXED to fixed,
        )
        return PartCost(
            partId = part.id,
            name = part.name,
            quantity = qty,
            amounts = amounts,
            printHours = hours,
            filamentGrams = totalGramsUnit * qty,
            laborHours = if (qty > 0) laborHours else 0.0,
            energyKwh = energyKwh,
        )
    }

    companion object {
        val FALLBACK_PRINTER = Printer(brand = "Générique", model = "FDM", averagePowerW = 120.0, purchasePrice = 300.0)
    }
}
