package com.printcost3d.core

import com.printcost3d.core.engine.CostCategory
import com.printcost3d.core.engine.CostEngine
import com.printcost3d.core.model.ConsumableItem
import com.printcost3d.core.model.CostSettings
import com.printcost3d.core.model.ElectricitySettings
import com.printcost3d.core.model.Filament
import com.printcost3d.core.model.FilamentLine
import com.printcost3d.core.model.FilamentType
import com.printcost3d.core.model.FixedCostSettings
import com.printcost3d.core.model.LaborMinutes
import com.printcost3d.core.model.MaintenanceItem
import com.printcost3d.core.model.PackagingSettings
import com.printcost3d.core.model.Part
import com.printcost3d.core.model.Printer
import com.printcost3d.core.model.Project
import org.junit.Assert.assertEquals
import org.junit.Test

class CostEngineTest {

    private val printer = Printer(
        id = 1,
        brand = "Test",
        model = "P",
        averagePowerW = 100.0,
        preheatPowerW = 0.0,
        preheatMinutes = 0.0,
        purchasePrice = 500.0,
        lifetimeHours = 5000.0,
        maintenance = listOf(MaintenanceItem("Buse", 10.0, 100.0)),
        purgePerChangeG = 1.0,
    )
    private val pla = Filament(id = 7, brand = "B", name = "PLA", type = FilamentType.PLA, spoolPrice = 20.0, spoolWeightG = 1000.0)

    private val settings = CostSettings(
        electricity = ElectricitySettings(pricePerKwh = 0.20),
        hourlyRate = 20.0,
        labor = LaborMinutes(preparation = 6.0, launch = 3.0),
        wastePct = 0.0,
        consumables = listOf(
            ConsumableItem("Colle", 0.10, perUnit = true),
            ConsumableItem("Forfait", 1.0, perUnit = false),
            ConsumableItem("Désactivé", 99.0, perUnit = true, enabled = false),
        ),
    )

    private val part = Part(
        id = "p1",
        name = "Pièce",
        quantity = 2,
        printerId = 1,
        filamentLines = listOf(FilamentLine(7, 50.0)),
        printMinutes = 120.0,
    )

    private fun compute(s: CostSettings = settings, p: Part = part) =
        CostEngine(s).computeProject(Project(name = "T", parts = listOf(p)), mapOf(1L to printer), mapOf(7L to pla))

    @Test
    fun `every cost category is computed`() {
        val r = compute()
        assertEquals(2.0, r.amounts[CostCategory.FILAMENT]!!, 1e-9)
        assertEquals(0.08, r.amounts[CostCategory.ELECTRICITY]!!, 1e-9)
        assertEquals(0.4, r.amounts[CostCategory.DEPRECIATION]!!, 1e-9)
        assertEquals(0.4, r.amounts[CostCategory.MAINTENANCE]!!, 1e-9)
        assertEquals(1.2, r.amounts[CostCategory.CONSUMABLES]!!, 1e-9)
        assertEquals(4.0, r.amounts[CostCategory.LABOR]!!, 1e-9)
        assertEquals(0.144, r.amounts[CostCategory.FAILURE]!!, 1e-9)
        assertEquals(0.0, r.amounts[CostCategory.PACKAGING]!!, 1e-9)
        assertEquals(0.0, r.amounts[CostCategory.FIXED]!!, 1e-9)
        assertEquals(8.224, r.total, 1e-9)
        assertEquals(4.112, r.perUnit, 1e-9)
        assertEquals(4.0, r.printHours, 1e-9)
        assertEquals(100.0, r.filamentGrams, 1e-9)
        assertEquals(0.4, r.energyKwh, 1e-9)
        assertEquals(1.0, CostCategory.entries.sumOf { r.share(it) }, 1e-9)
    }

    @Test
    fun `purge, purge tower and waste are added to filament`() {
        val r = compute(settings.copy(wastePct = 10.0), part.copy(colorChanges = 5, purgeTowerG = 5.0))
        // (50 g + 5×1 g + 5 g) × 1,10 × 0,02 €/g × 2
        assertEquals(60.0 * 1.1 * 0.02 * 2, r.amounts[CostCategory.FILAMENT]!!, 1e-9)
        assertEquals(60.0 * 1.1 * 2, r.filamentGrams, 1e-9)
    }

    @Test
    fun `electricity handles preheat, off-peak, accessory and subscription`() {
        val p = printer.copy(preheatPowerW = 300.0, preheatMinutes = 10.0)
        val s = settings.copy(
            electricity = ElectricitySettings(
                pricePerKwh = 0.25,
                useOffPeak = true,
                offPeakPricePerKwh = 0.15,
                offPeakSharePct = 50.0,
                accessoryEnabled = true,
                accessoryPowerW = 50.0,
                includeSubscription = true,
                subscriptionMonthly = 10.0,
            ),
            monthlyPrintHours = 100.0,
        )
        val r = CostEngine(s).computeProject(Project(name = "T", parts = listOf(part)), mapOf(1L to p), mapOf(7L to pla))
        val kwh = (0.05 + 0.2 + 0.1) * 2 // préchauffe + impression + accessoire, × 2 exemplaires
        val expected = kwh * 0.20 + 10.0 / 100.0 * 4.0
        assertEquals(expected, r.amounts[CostCategory.ELECTRICITY]!!, 1e-9)
    }

    @Test
    fun `depreciation uses purchase, upgrades and resale value`() {
        val p = printer.copy(purchasePrice = 1000.0, upgradesPrice = 200.0, resaleValue = 200.0, lifetimeHours = 1000.0)
        assertEquals(1.0, p.depreciationPerHour, 1e-9)
    }

    @Test
    fun `packaging, shipping and fixed costs`() {
        val s = settings.copy(
            packaging = PackagingSettings(enabled = true, boxCost = 1.0, fillingCost = 0.5, labelCost = 0.5, shippingEnabled = true, shippingCost = 5.0),
            fixedCosts = FixedCostSettings(enabled = true, monthlyRent = 100.0, monthlySoftware = 50.0, monthlyInsurance = 50.0, monthlyPrintHours = 200.0),
        )
        val r = compute(s)
        assertEquals(7.0, r.amounts[CostCategory.PACKAGING]!!, 1e-9)
        assertEquals(4.0, r.amounts[CostCategory.FIXED]!!, 1e-9)
    }

    @Test
    fun `design time only when enabled and failure override`() {
        val labor = LaborMinutes(preparation = 0.0, launch = 0.0, design = 60.0)
        assertEquals(0.0, compute(settings.copy(labor = labor)).amounts[CostCategory.LABOR]!!, 1e-9)
        assertEquals(20.0, compute(settings.copy(labor = labor, includeDesign = true)).amounts[CostCategory.LABOR]!!, 1e-9)
        val f = compute(settings.copy(failureRateOverridePct = 10.0)).amounts[CostCategory.FAILURE]!!
        assertEquals(0.288, f, 1e-9)
    }

    @Test
    fun `quantity multiplier scales per unit costs but not one-off costs`() {
        val engine = CostEngine(settings)
        val project = Project(name = "T", parts = listOf(part))
        val x1 = engine.computeProject(project, mapOf(1L to printer), mapOf(7L to pla), 1)
        val x5 = engine.computeProject(project, mapOf(1L to printer), mapOf(7L to pla), 5)
        assertEquals(10, x5.totalQuantity)
        assertEquals(x1.amounts[CostCategory.FILAMENT]!! * 5, x5.amounts[CostCategory.FILAMENT]!!, 1e-9)
        assertEquals(true, x5.perUnit < x1.perUnit)
    }
}
