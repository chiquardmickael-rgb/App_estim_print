package com.printcost3d.core.model

import kotlinx.serialization.Serializable

/** Pièce d'usure : prix / durée de vie (h) = coût par heure d'impression. */
@Serializable
data class MaintenanceItem(
    val name: String,
    val price: Double,
    val lifetimeHours: Double,
) {
    val costPerHour: Double get() = if (lifetimeHours > 0) price / lifetimeHours else 0.0
}

@Serializable
data class Printer(
    val id: Long = 0,
    val brand: String,
    val model: String,
    /** Puissance moyenne pendant l'impression (W). */
    val averagePowerW: Double,
    /** Puissance pendant la préchauffe (W). */
    val preheatPowerW: Double = 300.0,
    /** Durée de préchauffe par impression (min). */
    val preheatMinutes: Double = 4.0,
    val purchasePrice: Double,
    val upgradesPrice: Double = 0.0,
    val resaleValue: Double = 0.0,
    /** Durée de vie estimée (heures d'impression). */
    val lifetimeHours: Double = 5000.0,
    val maintenance: List<MaintenanceItem> = emptyList(),
    /** Débit volumique moyen réel (mm³/s) utilisé pour estimer le temps. */
    val volumetricFlowMm3s: Double = 10.0,
    /** Diamètre de buse (mm). */
    val nozzleDiameter: Double = 0.4,
    /** Système multicolore (AMS, MMU…). */
    val multiMaterial: Boolean = false,
    /** Matière purgée à chaque changement de couleur (g). */
    val purgePerChangeG: Double = 1.0,
    val enclosed: Boolean = false,
) {
    val displayName: String get() = "$brand $model".trim()

    val depreciationPerHour: Double
        get() = if (lifetimeHours > 0) ((purchasePrice + upgradesPrice - resaleValue).coerceAtLeast(0.0)) / lifetimeHours else 0.0

    val maintenancePerHour: Double get() = maintenance.sumOf { it.costPerHour }
}
