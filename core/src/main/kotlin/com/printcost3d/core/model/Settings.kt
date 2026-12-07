package com.printcost3d.core.model

import kotlinx.serialization.Serializable

@Serializable
data class ElectricitySettings(
    /** Prix du kWh (heures pleines ou tarif base). */
    val pricePerKwh: Double = 0.1952,
    val useOffPeak: Boolean = false,
    val offPeakPricePerKwh: Double = 0.1635,
    /** Part des impressions réalisées en heures creuses (%). */
    val offPeakSharePct: Double = 50.0,
    /** Intégrer une part de l'abonnement électrique. */
    val includeSubscription: Boolean = false,
    val subscriptionMonthly: Double = 15.0,
    /** Chambre chauffée / sécheur de filament actif pendant l'impression. */
    val accessoryEnabled: Boolean = false,
    val accessoryPowerW: Double = 50.0,
) {
    val effectivePricePerKwh: Double
        get() = if (useOffPeak) {
            val share = (offPeakSharePct / 100.0).coerceIn(0.0, 1.0)
            pricePerKwh * (1 - share) + offPeakPricePerKwh * share
        } else {
            pricePerKwh
        }
}

@Serializable
data class LaborMinutes(
    /** Préparation / slicing (une fois par pièce). */
    val preparation: Double = 5.0,
    /** Lancement et retrait du plateau (par exemplaire). */
    val launch: Double = 2.0,
    /** Retrait des supports (par exemplaire). */
    val supportRemoval: Double = 0.0,
    /** Post-traitement : ponçage, peinture… (par exemplaire). */
    val postProcessing: Double = 0.0,
    /** Assemblage (par exemplaire). */
    val assembly: Double = 0.0,
    /** Modélisation / design (une fois par pièce, si activé). */
    val design: Double = 0.0,
)

@Serializable
data class ConsumableItem(
    val name: String,
    val cost: Double,
    /** true : coût par exemplaire imprimé ; false : forfait par projet. */
    val perUnit: Boolean = true,
    val enabled: Boolean = true,
)

@Serializable
data class PackagingSettings(
    val enabled: Boolean = false,
    val boxCost: Double = 0.60,
    val fillingCost: Double = 0.20,
    val labelCost: Double = 0.10,
    val shippingEnabled: Boolean = false,
    val shippingCost: Double = 4.99,
) {
    val packagingTotal: Double get() = if (enabled) boxCost + fillingCost + labelCost else 0.0
    val shippingTotal: Double get() = if (shippingEnabled) shippingCost else 0.0
}

@Serializable
data class FixedCostSettings(
    val enabled: Boolean = false,
    val monthlyRent: Double = 0.0,
    val monthlySoftware: Double = 0.0,
    val monthlyInsurance: Double = 0.0,
    val monthlyOther: Double = 0.0,
    /** Heures d'impression par mois sur lesquelles répartir les frais fixes. */
    val monthlyPrintHours: Double = 100.0,
) {
    val monthlyTotal: Double get() = monthlyRent + monthlySoftware + monthlyInsurance + monthlyOther
    val perPrintHour: Double get() = if (enabled && monthlyPrintHours > 0) monthlyTotal / monthlyPrintHours else 0.0
}

@Serializable
data class CostSettings(
    val electricity: ElectricitySettings = ElectricitySettings(),
    /** Taux horaire de la main-d'œuvre (€/h). */
    val hourlyRate: Double = 20.0,
    val labor: LaborMinutes = LaborMinutes(),
    val includeDesign: Boolean = false,
    /** Déchet de filament (%), bouts de bobine, purge de démarrage… */
    val wastePct: Double = 3.0,
    /** Taux d'échec global (%) : null = valeur du matériau. */
    val failureRateOverridePct: Double? = null,
    val consumables: List<ConsumableItem> = DEFAULT_CONSUMABLES,
    val packaging: PackagingSettings = PackagingSettings(),
    val fixedCosts: FixedCostSettings = FixedCostSettings(),
    /** Heures d'impression par mois (sert aussi à répartir l'abonnement électrique). */
    val monthlyPrintHours: Double = 100.0,
) {
    companion object {
        val DEFAULT_CONSUMABLES = listOf(
            ConsumableItem("Colle / laque pour plateau", 0.05, perUnit = true, enabled = true),
            ConsumableItem("Alcool isopropylique (IPA)", 0.03, perUnit = true, enabled = true),
            ConsumableItem("Papier de verre", 0.10, perUnit = true, enabled = false),
            ConsumableItem("Inserts filetés", 0.40, perUnit = true, enabled = false),
            ConsumableItem("Aimants", 0.30, perUnit = true, enabled = false),
            ConsumableItem("Peinture / apprêt", 1.50, perUnit = true, enabled = false),
        )
    }
}

@Serializable
enum class PricingMode { COST_PLUS_MARGIN, MACHINE_HOURLY, TIERS }

@Serializable
enum class MarginType {
    /** Prix = coût × (1 + marge). */
    MARKUP,

    /** Marge cible sur le prix : prix = coût / (1 − marge). */
    TARGET_MARGIN,
}

@Serializable
enum class FiscalStatus { PARTICULIER, MICRO_ENTREPRENEUR, SOCIETE }

@Serializable
enum class RoundingMode { NONE, X90, X99, INTEGER }

@Serializable
data class FeeProfile(
    val id: String,
    val name: String,
    val percentFee: Double = 0.0,
    val fixedFee: Double = 0.0,
)

@Serializable
data class QuantityTier(val quantity: Int, val discountPct: Double)

@Serializable
data class PricingSettings(
    val mode: PricingMode = PricingMode.COST_PLUS_MARGIN,
    val marginType: MarginType = MarginType.MARKUP,
    val marginPct: Double = 40.0,
    /** Taux horaire machine facturé (€/h d'impression) pour le mode « Taux horaire machine ». */
    val machineHourlyRate: Double = 2.5,
    val floorMarginPct: Double = 15.0,
    val premiumMarginPct: Double = 100.0,
    val platforms: List<FeeProfile> = DEFAULT_PLATFORMS,
    val selectedPlatformId: String = "direct",
    val payments: List<FeeProfile> = DEFAULT_PAYMENTS,
    val selectedPaymentId: String = "none",
    val fiscalStatus: FiscalStatus = FiscalStatus.PARTICULIER,
    /** Cotisations sociales URSSAF (%) du chiffre d'affaires, micro-entrepreneur. */
    val urssafPct: Double = 0.0,
    /** TVA (%) ; affichage HT/TTC seulement si > 0. */
    val vatPct: Double = 0.0,
    val rounding: RoundingMode = RoundingMode.NONE,
    val quantityTiers: List<QuantityTier> = DEFAULT_TIERS,
) {
    val platform: FeeProfile get() = platforms.firstOrNull { it.id == selectedPlatformId } ?: DEFAULT_PLATFORMS.first()
    val payment: FeeProfile get() = payments.firstOrNull { it.id == selectedPaymentId } ?: DEFAULT_PAYMENTS.first()

    /** TVA effectivement appliquée (jamais pour un particulier). */
    val effectiveVatPct: Double get() = if (fiscalStatus == FiscalStatus.PARTICULIER) 0.0 else vatPct.coerceAtLeast(0.0)

    /** Cotisations effectivement appliquées (micro-entrepreneur uniquement). */
    val effectiveContributionPct: Double get() = if (fiscalStatus == FiscalStatus.MICRO_ENTREPRENEUR) urssafPct.coerceAtLeast(0.0) else 0.0

    companion object {
        val DEFAULT_PLATFORMS = listOf(
            FeeProfile("direct", "Vente directe", 0.0, 0.0),
            FeeProfile("etsy", "Etsy", 10.5, 0.49),
            FeeProfile("vinted", "Vinted", 0.0, 0.0),
            FeeProfile("leboncoin", "Leboncoin", 0.0, 0.0),
        )
        val DEFAULT_PAYMENTS = listOf(
            FeeProfile("none", "Espèces / virement", 0.0, 0.0),
            FeeProfile("paypal", "PayPal", 2.9, 0.35),
            FeeProfile("stripe", "Stripe / SumUp", 1.5, 0.25),
        )
        val DEFAULT_TIERS = listOf(
            QuantityTier(1, 0.0),
            QuantityTier(5, 5.0),
            QuantityTier(10, 10.0),
            QuantityTier(50, 20.0),
        )
    }
}
