package com.printcost3d.core.model

import kotlinx.serialization.Serializable

/** Famille de matériau, avec densité (g/cm³) et taux d'échec par défaut (%). */
@Serializable
enum class FilamentType(val label: String, val defaultDensity: Double, val defaultFailureRatePct: Double) {
    PLA("PLA", 1.24, 5.0),
    PLA_SILK("PLA Silk", 1.24, 6.0),
    PLA_CF("PLA-CF", 1.29, 7.0),
    PETG("PETG", 1.27, 7.0),
    PETG_CF("PETG-CF", 1.30, 8.0),
    ABS("ABS", 1.04, 10.0),
    ASA("ASA", 1.07, 10.0),
    TPU("TPU", 1.21, 10.0),
    PA("PA (Nylon)", 1.14, 12.0),
    PA_CF("PA-CF", 1.20, 12.0),
    PC("PC", 1.20, 12.0),
    PVA("PVA", 1.23, 10.0),
    HIPS("HIPS", 1.04, 8.0),
    OTHER("Autre", 1.24, 8.0),
    ;

    companion object {
        /** Associe un libellé de slicer (« PLA », « PETG-CF », « PA6-CF »…) au type le plus proche. */
        fun fromLabel(raw: String?): FilamentType {
            if (raw.isNullOrBlank()) return PLA
            val s = raw.uppercase().replace(" ", "").replace("_", "-")
            return when {
                s.startsWith("PLA") && "CF" in s -> PLA_CF
                s.startsWith("PLA") && "SILK" in s -> PLA_SILK
                s.startsWith("PLA") -> PLA
                s.startsWith("PETG") && "CF" in s -> PETG_CF
                s.startsWith("PETG") || s.startsWith("PET") -> PETG
                s.startsWith("ABS") -> ABS
                s.startsWith("ASA") -> ASA
                s.startsWith("TPU") || s.startsWith("TPE") -> TPU
                (s.startsWith("PA") || s.startsWith("NYLON")) && "CF" in s -> PA_CF
                s.startsWith("PA") || s.startsWith("NYLON") -> PA
                s.startsWith("PC") -> PC
                s.startsWith("PVA") -> PVA
                s.startsWith("HIPS") -> HIPS
                else -> OTHER
            }
        }
    }
}

@Serializable
data class Filament(
    val id: Long = 0,
    val brand: String,
    val name: String,
    val type: FilamentType,
    /** Couleur au format #RRGGBB. */
    val colorHex: String = "#00E5FF",
    val spoolPrice: Double,
    /** Poids net de filament sur la bobine (g). */
    val spoolWeightG: Double = 1000.0,
    val density: Double = type.defaultDensity,
    /** Stock restant (g), optionnel. */
    val stockRemainingG: Double? = null,
    /** Taux d'échec spécifique (%) ; null = valeur par défaut du matériau. */
    val failureRatePct: Double? = null,
) {
    val pricePerGram: Double get() = if (spoolWeightG > 0) spoolPrice / spoolWeightG else 0.0
    val effectiveFailureRatePct: Double get() = failureRatePct ?: type.defaultFailureRatePct
    val displayName: String get() = listOf(brand, name).filter { it.isNotBlank() }.joinToString(" ")
}
