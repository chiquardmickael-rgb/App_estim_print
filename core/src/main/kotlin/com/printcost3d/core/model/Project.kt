package com.printcost3d.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PartSource { MANUAL, STL, THREE_MF, SLICER }

/** Une ligne « filament + poids » d'une pièce (multicolore / multi-matériau). */
@Serializable
data class FilamentLine(
    val filamentId: Long,
    /** Grammes par exemplaire. */
    val grams: Double,
    val label: String = ""
)

@Serializable
enum class SupportLevel(val label: String, val defaultExtraPct: Double) {
    NONE("Aucun", 0.0),
    LIGHT("Légers", 10.0),
    HEAVY("Importants", 25.0)
}

@Serializable
enum class AdhesionType(val label: String) { NONE("Aucune"), SKIRT("Jupe"), BRIM("Bordure"), RAFT("Radeau") }

/** Paramètres de tranchage pour estimer le poids sans données de slicer. */
@Serializable
data class SliceSettings(
    val infillPct: Double = 15.0,
    val wallCount: Int = 2,
    val topBottomThicknessMm: Double = 0.8,
    val nozzleDiameter: Double = 0.4,
    val layerHeight: Double = 0.2,
    val support: SupportLevel = SupportLevel.NONE,
    val supportExtraPct: Double = support.defaultExtraPct,
    val adhesion: AdhesionType = AdhesionType.SKIRT,
    /** Coefficient de correction du temps estimé. */
    val timeCorrection: Double = 1.0
)

@Serializable
data class MeshInfo(
    val volumeMm3: Double,
    val surfaceMm2: Double,
    val horizontalAreaMm2: Double,
    val verticalAreaMm2: Double,
    val sizeX: Double,
    val sizeY: Double,
    val sizeZ: Double,
    val triangleCount: Int,
    val closed: Boolean?,
    val boundaryEdges: Int = 0
)

@Serializable
data class Part(
    val id: String,
    val name: String,
    val quantity: Int = 1,
    val printerId: Long,
    val source: PartSource = PartSource.MANUAL,
    val filamentLines: List<FilamentLine> = emptyList(),
    /** Temps d'impression par exemplaire (minutes). */
    val printMinutes: Double = 0.0,
    /** Nombre de changements de couleur par exemplaire (AMS/MMU). */
    val colorChanges: Int = 0,
    /** Tour de purge par exemplaire (g). */
    val purgeTowerG: Double = 0.0,
    val labor: LaborMinutes? = null,
    /** Consommables spécifiques à la pièce (par exemplaire). */
    val extraConsumables: Double = 0.0,
    val meshInfo: MeshInfo? = null,
    val sliceSettings: SliceSettings? = null,
    val sourceFileName: String? = null,
    /** Copie locale du fichier 3D (aperçu), dans le stockage privé de l'app. */
    val modelPath: String? = null,
    /** Index de l'objet dans un 3MF multi-objets (null = tout le fichier). */
    val modelObjectIndex: Int? = null,
    /** Couleur d'aperçu (#RRGGBB). */
    val previewColor: String? = null
) {
    val gramsPerUnit: Double get() = filamentLines.sumOf { it.grams }
}

@Serializable
data class Project(
    val id: Long = 0,
    val name: String,
    val client: String = "",
    val notes: String = "",
    val parts: List<Part>,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
) {
    val totalQuantity: Int get() = parts.sumOf { it.quantity.coerceAtLeast(0) }
}
