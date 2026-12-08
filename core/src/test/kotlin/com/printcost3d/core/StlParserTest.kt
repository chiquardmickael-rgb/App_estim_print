package com.printcost3d.core

import com.printcost3d.core.mesh.MeshAnalyzer
import com.printcost3d.core.mesh.MeshParseException
import com.printcost3d.core.mesh.StlParser
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StlParserTest {

    @Test
    fun `binary cube of 20 mm has a volume of 8000 mm3`() {
        val mesh = StlParser.parse(TestUtils.resource("cube20_binary.stl"), TestUtils.size("cube20_binary.stl"))
        val info = MeshAnalyzer.analyze(mesh)
        assertEquals(12, info.triangleCount)
        assertEquals(8000.0, info.volumeMm3, 1e-6)
        assertEquals(2400.0, info.surfaceMm2, 1e-6)
        assertEquals(800.0, info.horizontalAreaMm2, 1e-6)
        assertEquals(1600.0, info.verticalAreaMm2, 1e-6)
        assertEquals(20.0, info.sizeX, 1e-9)
        assertEquals(20.0, info.sizeY, 1e-9)
        assertEquals(20.0, info.sizeZ, 1e-9)
        assertEquals(true, info.closed)
    }

    @Test
    fun `binary detection works without known size`() {
        val mesh = StlParser.parse(TestUtils.resource("cube20_binary.stl"))
        assertEquals(8000.0, MeshAnalyzer.analyze(mesh).volumeMm3, 1e-6)
    }

    @Test
    fun `ascii cube of 20 mm has a volume of 8000 mm3`() {
        var lastProgress = 0f
        val mesh = StlParser.parse(TestUtils.resource("cube20_ascii.stl"), TestUtils.size("cube20_ascii.stl")) { lastProgress = it }
        val info = MeshAnalyzer.analyze(mesh)
        assertEquals(12, info.triangleCount)
        assertEquals(8000.0, info.volumeMm3, 1e-6)
        assertEquals(1f, lastProgress)
        assertTrue(info.closed == true)
    }

    @Test
    fun `open mesh is detected`() {
        val mesh = StlParser.parse(TestUtils.resource("open_box.stl"), TestUtils.size("open_box.stl"))
        val info = MeshAnalyzer.analyze(mesh)
        assertFalse(info.closed!!)
        assertEquals(4, info.boundaryEdges)
    }

    @Test(expected = MeshParseException::class)
    fun `corrupted file throws a readable error`() {
        StlParser.parse(TestUtils.resource("corrupted.stl"), TestUtils.size("corrupted.stl"))
    }

    @Test(expected = MeshParseException::class)
    fun `empty file throws`() {
        StlParser.parse(ByteArrayInputStream(ByteArray(0)), 0)
    }

    @Test(expected = MeshParseException::class)
    fun `nan coordinates throw`() {
        val bytes = ByteArray(84 + 50)
        bytes[80] = 1
        // Premier sommet x = NaN (0x7FC00000 en little-endian)
        bytes[84 + 12] = 0
        bytes[84 + 13] = 0
        bytes[84 + 14] = 0xC0.toByte()
        bytes[84 + 15] = 0x7F
        StlParser.parse(ByteArrayInputStream(bytes), bytes.size.toLong())
    }

    @Test
    fun `truncated binary keeps complete triangles`() {
        val full = TestUtils.resource("cube20_binary.stl").readBytes()
        val truncated = full.copyOf(84 + 50 * 5 + 20)
        val mesh = StlParser.parse(ByteArrayInputStream(truncated), truncated.size.toLong())
        assertEquals(5, mesh.triangleCount)
    }
}
