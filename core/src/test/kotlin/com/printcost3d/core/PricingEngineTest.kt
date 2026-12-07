package com.printcost3d.core

import com.printcost3d.core.engine.CostBreakdown
import com.printcost3d.core.engine.CostCategory
import com.printcost3d.core.engine.PricingEngine
import com.printcost3d.core.model.FeeProfile
import com.printcost3d.core.model.FiscalStatus
import com.printcost3d.core.model.MarginType
import com.printcost3d.core.model.PricingMode
import com.printcost3d.core.model.PricingSettings
import com.printcost3d.core.model.QuantityTier
import com.printcost3d.core.model.RoundingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PricingEngineTest {

    private fun breakdown(total: Double = 10.0, labor: Double = 2.0, laborHours: Double = 0.1, printHours: Double = 2.0, qty: Int = 1) =
        CostBreakdown(
            parts = emptyList(),
            amounts = CostCategory.entries.associateWith { 0.0 } + mapOf(CostCategory.FILAMENT to total - labor, CostCategory.LABOR to labor),
            totalQuantity = qty,
            printHours = printHours,
            filamentGrams = 0.0,
            laborHours = laborHours,
            energyKwh = 0.0,
        )

    @Test
    fun `cost plus markup without fees`() {
        val r = PricingEngine(PricingSettings(marginPct = 50.0)).price(breakdown())
        assertEquals(15.0, r.recommended.priceTtc, 1e-9)
        assertEquals(5.0, r.recommended.netProfit, 1e-9)
        assertEquals(50.0, r.recommended.markupPct, 1e-9)
        assertEquals(100.0 / 3.0, r.recommended.realMarginPct, 1e-9)
        assertFalse(r.showVat)
        // (5 € de bénéfice + 2 € de main-d'œuvre) / 0,1 h
        assertEquals(70.0, r.recommended.effectiveHourlyRate, 1e-9)
        assertEquals(2.5, r.recommended.profitPerPrintHour, 1e-9)
    }

    @Test
    fun `target margin mode`() {
        val r = PricingEngine(PricingSettings(marginType = MarginType.TARGET_MARGIN, marginPct = 50.0)).price(breakdown())
        assertEquals(20.0, r.recommended.priceTtc, 1e-9)
        assertEquals(50.0, r.recommended.realMarginPct, 1e-9)
    }

    @Test
    fun `inverse calculation guarantees the net margin despite fees and contributions`() {
        val s = PricingSettings(
            marginPct = 40.0,
            platforms = listOf(FeeProfile("etsy", "Etsy", 10.5, 0.49)),
            selectedPlatformId = "etsy",
            payments = listOf(FeeProfile("paypal", "PayPal", 2.9, 0.35)),
            selectedPaymentId = "paypal",
            fiscalStatus = FiscalStatus.MICRO_ENTREPRENEUR,
            urssafPct = 12.3,
        )
        val r = PricingEngine(s).price(breakdown()).recommended
        assertEquals(4.0, r.netProfit, 0.01)
        assertEquals(r.priceTtc * 0.123, r.contributions, 1e-9)
        assertTrue(r.feasible)
    }

    @Test
    fun `vat only for companies and shown only when above zero`() {
        val company = PricingEngine(PricingSettings(marginPct = 0.0, fiscalStatus = FiscalStatus.SOCIETE, vatPct = 20.0)).price(breakdown())
        assertEquals(12.0, company.recommended.priceTtc, 1e-9)
        assertEquals(10.0, company.recommended.priceHt, 1e-9)
        assertEquals(2.0, company.recommended.vat, 1e-9)
        assertTrue(company.showVat)

        val individual = PricingEngine(PricingSettings(marginPct = 0.0, fiscalStatus = FiscalStatus.PARTICULIER, vatPct = 20.0)).price(breakdown())
        assertEquals(10.0, individual.recommended.priceTtc, 1e-9)
        assertFalse(individual.showVat)
    }

    @Test
    fun `defaults are particulier with zero contributions and zero vat`() {
        val s = PricingSettings()
        assertEquals(FiscalStatus.PARTICULIER, s.fiscalStatus)
        assertEquals(0.0, s.urssafPct, 0.0)
        assertEquals(0.0, s.vatPct, 0.0)
    }

    @Test
    fun `commercial rounding`() {
        fun r(mode: RoundingMode, v: Double) = PricingEngine(PricingSettings(rounding = mode)).round(v)
        assertEquals(12.90, r(RoundingMode.X90, 12.34), 1e-9)
        assertEquals(13.90, r(RoundingMode.X90, 12.95), 1e-9)
        assertEquals(12.99, r(RoundingMode.X99, 12.34), 1e-9)
        assertEquals(13.0, r(RoundingMode.INTEGER, 12.01), 1e-9)
        assertEquals(12.0, r(RoundingMode.INTEGER, 12.0), 1e-9)
        assertEquals(12.34, r(RoundingMode.NONE, 12.3449), 1e-9)
    }

    @Test
    fun `floor, recommended and premium are ordered`() {
        val r = PricingEngine(PricingSettings(mode = PricingMode.TIERS)).price(breakdown())
        assertTrue(r.floor.priceTtc < r.recommended.priceTtc)
        assertTrue(r.recommended.priceTtc < r.premium.priceTtc)
    }

    @Test
    fun `machine hourly mode`() {
        val s = PricingSettings(mode = PricingMode.MACHINE_HOURLY, machineHourlyRate = 3.0)
        val r = PricingEngine(s).price(breakdown()).recommended
        // 2 h × 3 €/h + coûts directs (8 € filament + 2 € main-d'œuvre)
        assertEquals(16.0, r.priceTtc, 1e-9)
    }

    @Test
    fun `impossible fees are reported`() {
        val s = PricingSettings(
            platforms = listOf(FeeProfile("x", "X", 100.0, 0.0)),
            selectedPlatformId = "x",
        )
        assertFalse(PricingEngine(s).price(breakdown()).recommended.feasible)
    }

    @Test
    fun `quantity tiers are degressive`() {
        val s = PricingSettings(marginPct = 50.0, quantityTiers = listOf(QuantityTier(1, 0.0), QuantityTier(10, 10.0)))
        val tiers = PricingEngine(s).quantityTiers { m -> breakdown(total = 5.0 + 5.0 * m, qty = m) }
        assertEquals(2, tiers.size)
        assertEquals(15.0, tiers[0].unitPrice, 1e-9)
        assertTrue(tiers[1].unitPrice < tiers[0].unitPrice)
        assertEquals(10, tiers[1].quantity)
    }
}
