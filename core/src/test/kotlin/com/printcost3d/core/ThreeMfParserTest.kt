package com.printcost3d.core

import com.printcost3d.core.mesh.MeshParseException
import com.printcost3d.core.mesh.ThreeMfParser
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreeMfParserTest {

    @Test
    fun `multi object 3mf groups instances and applies transforms`() {
        val result = ThreeMfParser.parse(TestUtils.resource("multi_objects.3mf"), TestUtils.size("multi_objects.3mf"))
        assertFalse(result.hasSlicerData)
        assertEquals(3, result.objects.size)

        val big = result.objects[0]
        assertEquals("Grand cube", big.name)
        assertEquals(1, big.quantity)
        assertEquals(8000.0, big.info.volumeMm3, 1e-3)

        val small = result.objects[1]
        assertEquals("Petit cube", small.name)
        assertEquals(2, small.quantity)
        assertEquals(1000.0, small.info.volumeMm3, 1e-3)

        val scaled = result.objects[2]
        assertEquals(1, scaled.quantity)
        assertEquals(8000.0, scaled.info.volumeMm3, 1e-3)
        assertEquals(20.0, scaled.info.sizeX, 1e-4)
        assertTrue(result.objects.all { it.info.closed == true })
    }

    @Test
    fun `bambu sliced 3mf exposes plates, real weight and time`() {
        val result = ThreeMfParser.parse(TestUtils.resource("bambu_sliced.3mf"), TestUtils.size("bambu_sliced.3mf"))
        assertTrue(result.hasSlicerData)
        assertEquals("Bambu Studio", result.slicer)
        assertEquals("Bambu Lab A1", result.printerModel)
        assertEquals(2, result.plates.size)

        val p1 = result.plates[0]
        assertEquals(5400.0, p1.printSeconds, 1e-9)
        assertEquals(42.5, p1.weightG, 1e-9)
        assertEquals(2, p1.filaments.size)
        assertEquals("#000000", p1.filaments[1].colorHex)
        assertEquals("Support téléphone", p1.name)

        val p2 = result.plates[1]
        assertEquals("PETG", p2.filaments.single().type)
        assertEquals(12.0, p2.weightG, 1e-9)

        // Le maillage passe par l'extension Production (composant dans un autre fichier).
        assertEquals(1, result.objects.size)
        assertEquals("Support téléphone", result.objects[0].name)
        assertEquals(8000.0, result.objects[0].info.volumeMm3, 1e-3)
    }

    @Test
    fun `prusa 3mf with embedded gcode uses gcode totals`() {
        val result = ThreeMfParser.parse(TestUtils.resource("prusa_gcode.3mf"))
        assertEquals("PrusaSlicer", result.slicer)
        val plate = result.plates.single()
        assertEquals(21.37, plate.weightG, 1e-9)
        assertEquals(3750.0, plate.printSeconds, 1e-9)
        assertEquals("PETG", plate.filaments.single().type)
        assertEquals("#FF8000", plate.filaments.single().colorHex)
    }

    @Test(expected = MeshParseException::class)
    fun `non zip file throws a readable error`() {
        ThreeMfParser.parse(TestUtils.resource("not_a_zip.3mf"))
    }

    @Test(expected = MeshParseException::class)
    fun `empty stream throws`() {
        ThreeMfParser.parse(ByteArrayInputStream(ByteArray(0)))
    }

    @Test
    fun `durations are parsed`() {
        assertEquals(3723.0, ThreeMfParser.parseDuration("1h 2m 3s"), 1e-9)
        assertEquals(90061.0, ThreeMfParser.parseDuration("1d 1h 1m 1s"), 1e-9)
        assertEquals(300.0, ThreeMfParser.parseDuration("5m"), 1e-9)
    }
}
