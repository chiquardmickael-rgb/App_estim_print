package com.printcost3d.core

import com.printcost3d.core.engine.PartFactory
import com.printcost3d.core.estimate.Estimator
import com.printcost3d.core.mesh.MeshAnalyzer
import com.printcost3d.core.mesh.SlicerFilament
import com.printcost3d.core.mesh.StlParser
import com.printcost3d.core.model.AdhesionType
import com.printcost3d.core.model.FilamentType
import com.printcost3d.core.model.SliceSettings
import com.printcost3d.core.model.SupportLevel
import com.printcost3d.core.presets.Presets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EstimatorTest {

    private val cube = MeshAnalyzer.analyze(StlParser.parse(TestUtils.resource("cube20_binary.stl")))

    @Test
    fun `shell plus infill model on the 20 mm cube`() {
        val s = SliceSettings(infillPct = 15.0, wallCount = 2, topBottomThicknessMm = 0.8, nozzleDiameter = 0.4, adhesion = AdhesionType.NONE)
        val e = Estimator.estimateWeight(cube, s, 1.24)
        assertEquals(2080.0, e.shellVolumeMm3, 1e-6)
        assertEquals(888.0, e.infillVolumeMm3, 1e-6)
        assertEquals(2.968 * 1.24, e.grams, 1e-9)
    }

    @Test
    fun `full infill equals solid volume and supports add matter`() {
        val solid = Estimator.estimateWeight(cube, SliceSettings(infillPct = 100.0, adhesion = AdhesionType.NONE), 1.0)
        assertEquals(8000.0, solid.extrudedVolumeMm3, 1e-6)
        val supported = Estimator.estimateWeight(cube, SliceSettings(infillPct = 100.0, support = SupportLevel.HEAVY, adhesion = AdhesionType.NONE), 1.0)
        assertEquals(10000.0, supported.extrudedVolumeMm3, 1e-6)
    }

    @Test
    fun `time estimate follows volumetric flow`() {
        val s = SliceSettings(layerHeight = 0.2, timeCorrection = 1.0)
        val minutes = Estimator.estimateMinutes(6000.0, 10.0, s, 20.0)
        assertEquals((600.0 + 100 * 6.0) / 60.0, minutes, 1e-9)
        assertEquals(minutes * 1.5, Estimator.estimateMinutes(6000.0, 10.0, s.copy(timeCorrection = 1.5), 20.0), 1e-9)
    }

    @Test
    fun `part factory picks the closest filament`() {
        val lib = Presets.filaments.mapIndexed { i, f -> f.copy(id = i + 1L) }
        val white = PartFactory.bestMatch(SlicerFilament(1, "PLA", "#FFFFFF", 10.0, 0.0), lib, null)!!
        assertEquals("#F2F2F2", white.colorHex)
        val petg = PartFactory.bestMatch(SlicerFilament(1, "PETG", null, 10.0, 0.0), lib, null)!!
        assertEquals(FilamentType.PETG, petg.type)
    }

    @Test
    fun `presets are realistic`() {
        assertTrue(Presets.printers.size >= 12)
        assertTrue(Presets.printers.all { it.depreciationPerHour in 0.01..1.0 })
        assertTrue(Presets.printers.all { it.maintenancePerHour in 0.01..0.5 })
    }
}
