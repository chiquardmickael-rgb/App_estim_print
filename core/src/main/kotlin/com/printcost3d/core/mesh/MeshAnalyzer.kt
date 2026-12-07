package com.printcost3d.core.mesh

import com.printcost3d.core.model.MeshInfo
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Calcule volume (somme des tétraèdres signés), surface, aires horizontale/verticale,
 * boîte englobante, et vérifie que le maillage est fermé (chaque arête partagée par 2 triangles).
 */
object MeshAnalyzer {

    /** Au-delà, la vérification d'étanchéité est ignorée pour économiser la mémoire. */
    const val MAX_TRIANGLES_FOR_CLOSURE_CHECK = 3_000_000

    fun analyze(mesh: Mesh, checkClosed: Boolean = true): MeshInfo {
        val p = mesh.positions
        val n = mesh.triangleCount
        var volume6 = 0.0
        var area = 0.0
        var horizontal = 0.0
        var vertical = 0.0
        var minX = Double.POSITIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var minZ = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        var maxZ = Double.NEGATIVE_INFINITY
        for (t in 0 until n) {
            val o = t * 9
            val ax = p[o].toDouble()
            val ay = p[o + 1].toDouble()
            val az = p[o + 2].toDouble()
            val bx = p[o + 3].toDouble()
            val by = p[o + 4].toDouble()
            val bz = p[o + 5].toDouble()
            val cx = p[o + 6].toDouble()
            val cy = p[o + 7].toDouble()
            val cz = p[o + 8].toDouble()
            // Volume signé du tétraèdre (origine, a, b, c) × 6 = a · (b × c)
            volume6 += ax * (by * cz - bz * cy) - ay * (bx * cz - bz * cx) + az * (bx * cy - by * cx)
            // Normale non normalisée
            val ux = bx - ax
            val uy = by - ay
            val uz = bz - az
            val vx = cx - ax
            val vy = cy - ay
            val vz = cz - az
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            val a = len / 2.0
            area += a
            if (len > 0) {
                val cosZ = abs(nz) / len
                horizontal += a * cosZ
                vertical += a * sqrt((1.0 - cosZ * cosZ).coerceAtLeast(0.0))
            }
            if (ax < minX) minX = ax
            if (bx < minX) minX = bx
            if (cx < minX) minX = cx
            if (ay < minY) minY = ay
            if (by < minY) minY = by
            if (cy < minY) minY = cy
            if (az < minZ) minZ = az
            if (bz < minZ) minZ = bz
            if (cz < minZ) minZ = cz
            if (ax > maxX) maxX = ax
            if (bx > maxX) maxX = bx
            if (cx > maxX) maxX = cx
            if (ay > maxY) maxY = ay
            if (by > maxY) maxY = by
            if (cy > maxY) maxY = cy
            if (az > maxZ) maxZ = az
            if (bz > maxZ) maxZ = bz
            if (cz > maxZ) maxZ = cz
        }
        val boundary = if (checkClosed && n in 1..MAX_TRIANGLES_FOR_CLOSURE_CHECK) countOpenEdges(mesh) else -1
        return MeshInfo(
            volumeMm3 = abs(volume6) / 6.0,
            surfaceMm2 = area,
            horizontalAreaMm2 = horizontal,
            verticalAreaMm2 = vertical,
            sizeX = if (n > 0) maxX - minX else 0.0,
            sizeY = if (n > 0) maxY - minY else 0.0,
            sizeZ = if (n > 0) maxZ - minZ else 0.0,
            triangleCount = n,
            closed = if (boundary < 0) null else boundary == 0,
            boundaryEdges = boundary.coerceAtLeast(0),
        )
    }

    /**
     * Soude les sommets identiques puis compte les arêtes qui ne sont pas partagées
     * par exactement deux triangles. 0 = maillage fermé (étanche).
     */
    fun countOpenEdges(mesh: Mesh): Int {
        val n = mesh.triangleCount
        val ids = weldVertices(mesh)
        val edges = LongArray(n * 3)
        var e = 0
        for (t in 0 until n) {
            val a = ids[t * 3]
            val b = ids[t * 3 + 1]
            val c = ids[t * 3 + 2]
            edges[e++] = edgeKey(a, b)
            edges[e++] = edgeKey(b, c)
            edges[e++] = edgeKey(c, a)
        }
        edges.sort()
        var open = 0
        var i = 0
        while (i < edges.size) {
            var j = i + 1
            while (j < edges.size && edges[j] == edges[i]) j++
            val run = j - i
            // Arête dégénérée (deux sommets identiques) : ignorée.
            val k = edges[i]
            val lo = (k and 0xFFFFFFFFL).toInt()
            val hi = (k ushr 32).toInt()
            if (lo != hi && run != 2) open++
            i = j
        }
        return open
    }

    /** Bits du flottant, avec -0.0 normalisé en 0.0. */
    private fun bits(f: Float): Int = (f + 0f).toRawBits()

    private fun edgeKey(a: Int, b: Int): Long {
        val lo = minOf(a, b).toLong()
        val hi = maxOf(a, b).toLong()
        return (hi shl 32) or lo
    }

    /** Table de hachage à adressage ouvert sur les coordonnées exactes des sommets. */
    private fun weldVertices(mesh: Mesh): IntArray {
        val p = mesh.positions
        val vertexCount = mesh.triangleCount * 3
        var capacity = 16
        while (capacity < vertexCount * 2) capacity = capacity shl 1
        val mask = capacity - 1
        val table = IntArray(capacity) { -1 }
        val uniqueRef = IntArray(vertexCount)
        var uniqueCount = 0
        val result = IntArray(vertexCount)
        for (v in 0 until vertexCount) {
            val o = v * 3
            val x = bits(p[o])
            val y = bits(p[o + 1])
            val z = bits(p[o + 2])
            var h = x * 73856093 xor (y * 19349663) xor (z * 83492791)
            h = h xor (h ushr 16)
            var slot = h and mask
            while (true) {
                val ref = table[slot]
                if (ref == -1) {
                    table[slot] = uniqueCount
                    uniqueRef[uniqueCount] = v
                    result[v] = uniqueCount
                    uniqueCount++
                    break
                }
                val ro = uniqueRef[ref] * 3
                if (bits(p[ro]) == x && bits(p[ro + 1]) == y && bits(p[ro + 2]) == z) {
                    result[v] = ref
                    break
                }
                slot = (slot + 1) and mask
            }
        }
        return result
    }
}
