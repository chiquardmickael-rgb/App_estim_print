package com.printcost3d.core.estimate

import com.printcost3d.core.model.AdhesionType
import com.printcost3d.core.model.MeshInfo
import com.printcost3d.core.model.SliceSettings

data class WeightEstimate(
    val shellVolumeMm3: Double,
    val infillVolumeMm3: Double,
    val supportVolumeMm3: Double,
    val adhesionVolumeMm3: Double,
    val density: Double,
) {
    val extrudedVolumeMm3: Double get() = shellVolumeMm3 + infillVolumeMm3 + supportVolumeMm3 + adhesionVolumeMm3
    val grams: Double get() = extrudedVolumeMm3 / 1000.0 * density
}

/**
 * Estimation du poids et du temps sans données de slicer.
 *
 * Coques = aire verticale × (parois × largeur de ligne) + aire horizontale × épaisseur haut/bas,
 * plafonnées au volume de la pièce ; intérieur = (volume − coques) × remplissage.
 * Supports = % de matière en plus ; jupe / bordure / radeau d'après l'emprise au sol.
 */
object Estimator {

    /** Largeur de ligne usuelle ≈ 1,125 × diamètre de buse. */
    fun lineWidth(nozzle: Double): Double = nozzle * 1.125

    fun estimateWeight(info: MeshInfo, settings: SliceSettings, density: Double): WeightEstimate {
        val volume = info.volumeMm3.coerceAtLeast(0.0)
        val wallThickness = settings.wallCount.coerceAtLeast(0) * lineWidth(settings.nozzleDiameter)
        // Haut + bas : l'aire horizontale compte déjà les deux faces.
        val topBottom = settings.topBottomThicknessMm.coerceAtLeast(0.0)
        val shellRaw = info.verticalAreaMm2 * wallThickness + info.horizontalAreaMm2 * topBottom
        val shell = shellRaw.coerceAtMost(volume)
        val interior = (volume - shell).coerceAtLeast(0.0)
        val infill = interior * (settings.infillPct.coerceIn(0.0, 100.0) / 100.0)
        val support = (shell + infill) * (settings.supportExtraPct.coerceAtLeast(0.0) / 100.0)
        val adhesion = adhesionVolume(info, settings)
        return WeightEstimate(shell, infill, support, adhesion, density)
    }

    private fun adhesionVolume(info: MeshInfo, s: SliceSettings): Double {
        val perimeter = 2 * (info.sizeX + info.sizeY)
        val lw = lineWidth(s.nozzleDiameter)
        val h = s.layerHeight
        return when (s.adhesion) {
            AdhesionType.NONE -> 0.0
            // Jupe : 1 tour à 3 mm, sur une couche.
            AdhesionType.SKIRT -> (perimeter + 8 * 3.0) * lw * h
            // Bordure : 5 mm de large, une couche.
            AdhesionType.BRIM -> (perimeter * 5.0 + 4 * 25.0) * h
            // Radeau : emprise + 3 mm de marge, ~1 mm d'épaisseur rempli à 50 %.
            AdhesionType.RAFT -> (info.sizeX + 6) * (info.sizeY + 6) * 1.0 * 0.5
        }
    }

    /**
     * Temps (minutes) = volume extrudé / débit volumique moyen × coefficient de correction,
     * plus le temps des déplacements et changements de couche (≈ 6 s par couche).
     */
    fun estimateMinutes(extrudedVolumeMm3: Double, flowMm3s: Double, settings: SliceSettings, heightMm: Double): Double {
        val flow = flowMm3s.coerceAtLeast(0.5)
        val extrusionSeconds = extrudedVolumeMm3 / flow
        val layers = if (settings.layerHeight > 0) heightMm / settings.layerHeight else 0.0
        val layerChangeSeconds = layers * 6.0
        return (extrusionSeconds + layerChangeSeconds) * settings.timeCorrection.coerceAtLeast(0.05) / 60.0
    }
}
