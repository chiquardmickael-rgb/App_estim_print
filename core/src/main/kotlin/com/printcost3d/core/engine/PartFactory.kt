package com.printcost3d.core.engine

import com.printcost3d.core.estimate.Estimator
import com.printcost3d.core.mesh.MeshObject
import com.printcost3d.core.mesh.SlicerFilament
import com.printcost3d.core.mesh.SlicerPlate
import com.printcost3d.core.model.Filament
import com.printcost3d.core.model.FilamentLine
import com.printcost3d.core.model.MeshInfo
import com.printcost3d.core.model.Part
import com.printcost3d.core.model.PartSource
import com.printcost3d.core.model.Printer
import com.printcost3d.core.model.SliceSettings
import java.util.UUID

/** Transforme des objets importés (maillages ou plaques tranchées) en pièces chiffrables. */
object PartFactory {

    fun newId(): String = UUID.randomUUID().toString()

    /** Pièce estimée à partir d'un maillage (STL ou 3MF sans données de slicer). */
    fun fromMesh(
        name: String,
        info: MeshInfo,
        quantity: Int,
        printer: Printer,
        filament: Filament,
        slice: SliceSettings,
        source: PartSource,
        fileName: String? = null,
    ): Part {
        val estimate = Estimator.estimateWeight(info, slice, filament.density)
        val minutes = Estimator.estimateMinutes(estimate.extrudedVolumeMm3, printer.volumetricFlowMm3s, slice, info.sizeZ)
        return Part(
            id = newId(),
            name = name,
            quantity = quantity.coerceAtLeast(1),
            printerId = printer.id,
            source = source,
            filamentLines = listOf(FilamentLine(filament.id, round2(estimate.grams), filament.displayName)),
            printMinutes = round2(minutes),
            meshInfo = info,
            sliceSettings = slice,
            sourceFileName = fileName,
        )
    }

    /** Ré-estime une pièce après modification des paramètres de tranchage, de l'imprimante ou du filament. */
    fun reestimate(part: Part, printer: Printer, filament: Filament, slice: SliceSettings): Part {
        val info = part.meshInfo ?: return part
        val fresh = fromMesh(part.name, info, part.quantity, printer, filament, slice, part.source, part.sourceFileName)
        return part.copy(
            printerId = printer.id,
            filamentLines = fresh.filamentLines,
            printMinutes = fresh.printMinutes,
            sliceSettings = slice,
        )
    }

    fun fromMeshObject(obj: MeshObject, printer: Printer, filament: Filament, slice: SliceSettings, source: PartSource, fileName: String?): Part =
        fromMesh(obj.name, obj.info, obj.quantity, printer, filament, slice, source, fileName)

    /** Pièce issue d'une plaque tranchée : poids et temps réels du slicer (prioritaires). */
    fun fromPlate(
        plate: SlicerPlate,
        printer: Printer,
        resolveFilament: (SlicerFilament) -> Filament,
        fileName: String?,
        meshInfo: MeshInfo? = null,
    ): Part {
        val lines = plate.filaments.map { sf ->
            val f = resolveFilament(sf)
            FilamentLine(f.id, round2(sf.grams), listOfNotNull(sf.type, sf.colorHex).joinToString(" "))
        }
        return Part(
            id = newId(),
            name = plate.name,
            quantity = 1,
            printerId = printer.id,
            source = PartSource.SLICER,
            filamentLines = lines,
            printMinutes = round2(plate.printSeconds / 60.0),
            colorChanges = 0,
            meshInfo = meshInfo,
            sourceFileName = fileName,
        )
    }

    /**
     * Choisit le filament de la bibliothèque le plus proche d'un filament de slicer :
     * même type, puis couleur la plus proche.
     */
    fun bestMatch(sf: SlicerFilament, library: List<Filament>, preferred: Filament?): Filament? {
        val type = com.printcost3d.core.model.FilamentType.fromLabel(sf.type)
        val sameType = library.filter { it.type == type }
        if (sameType.isEmpty()) return preferred ?: library.firstOrNull()
        if (preferred != null && preferred.type == type && sf.colorHex == null) return preferred
        val target = sf.colorHex?.let(::rgb) ?: return sameType.firstOrNull { it.id == preferred?.id } ?: sameType.first()
        return sameType.minByOrNull { f -> rgb(f.colorHex)?.let { distance(it, target) } ?: Int.MAX_VALUE }
    }

    private fun rgb(hex: String): Triple<Int, Int, Int>? {
        val s = hex.removePrefix("#")
        if (s.length < 6) return null
        return try {
            Triple(s.substring(0, 2).toInt(16), s.substring(2, 4).toInt(16), s.substring(4, 6).toInt(16))
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun distance(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>): Int {
        val dr = a.first - b.first
        val dg = a.second - b.second
        val db = a.third - b.third
        return dr * dr + dg * dg + db * db
    }

    private fun round2(v: Double) = Math.round(v * 100.0) / 100.0
}
