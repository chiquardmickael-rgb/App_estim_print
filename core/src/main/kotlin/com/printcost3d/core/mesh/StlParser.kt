package com.printcost3d.core.mesh

import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.EOFException
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Lecteur STL maison (binaire et ASCII), en flux, sans dépendance.
 */
object StlParser {

    private const val HEADER_SIZE = 80
    private const val TRIANGLE_SIZE = 50
    private const val MAX_TRIANGLES = 40_000_000L

    fun parse(input: InputStream, totalSize: Long = -1L, progress: ProgressListener? = null): Mesh {
        val counting = CountingInputStream(input, totalSize, progress)
        val stream = BufferedInputStream(counting, 1 shl 16)
        stream.mark(2048)
        val preview = ByteArray(1024)
        val previewLen = readFully(stream, preview, 0, preview.size)
        stream.reset()
        if (previewLen == 0) throw MeshParseException("Le fichier STL est vide.")

        val binaryCount = if (previewLen >= HEADER_SIZE + 4) {
            ByteBuffer.wrap(preview, HEADER_SIZE, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
        } else {
            -1L
        }
        val sizeMatchesBinary = totalSize > 0 && binaryCount >= 0 && totalSize == HEADER_SIZE + 4 + binaryCount * TRIANGLE_SIZE
        val text = String(preview, 0, previewLen, Charsets.ISO_8859_1).trimStart()
        val looksAscii = text.startsWith("solid", ignoreCase = true) &&
            (text.contains("facet", ignoreCase = true) || text.contains("endsolid", ignoreCase = true))

        val mesh = when {
            sizeMatchesBinary -> parseBinary(stream, totalSize)
            looksAscii -> parseAscii(stream)
            binaryCount >= 0 -> parseBinary(stream, totalSize)
            else -> throw MeshParseException("Ce fichier n'est pas un STL valide.")
        }
        progress?.onProgress(1f)
        if (mesh.triangleCount == 0) throw MeshParseException("Le fichier STL ne contient aucun triangle.")
        return mesh
    }

    private fun parseBinary(stream: InputStream, totalSize: Long): Mesh {
        val header = ByteArray(HEADER_SIZE + 4)
        if (readFully(stream, header, 0, header.size) < header.size) throw MeshParseException("En-tête STL incomplet.")
        var count = ByteBuffer.wrap(header, HEADER_SIZE, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
        if (totalSize > 0) {
            val available = (totalSize - HEADER_SIZE - 4) / TRIANGLE_SIZE
            if (count > available) {
                // Nombre de triangles annoncé incohérent : on lit ce qui est réellement présent.
                count = available
            }
        }
        if (count <= 0L) throw MeshParseException("Le fichier STL ne contient aucun triangle.")
        if (count > MAX_TRIANGLES) throw MeshParseException("Fichier STL trop volumineux ($count triangles).")
        val n = count.toInt()
        val positions = FloatArray(n * 9)
        val chunkTriangles = 4096
        val buffer = ByteArray(chunkTriangles * TRIANGLE_SIZE)
        val bb = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN)
        var read = 0
        var out = 0
        while (read < n) {
            val batch = minOf(chunkTriangles, n - read)
            val bytes = batch * TRIANGLE_SIZE
            val got = readFully(stream, buffer, 0, bytes)
            val complete = got / TRIANGLE_SIZE
            for (t in 0 until complete) {
                val base = t * TRIANGLE_SIZE + 12 // on saute la normale
                for (k in 0 until 9) {
                    val f = bb.getFloat(base + k * 4)
                    if (f.isNaN() || f.isInfinite()) throw MeshParseException("Le fichier STL est corrompu (coordonnées invalides).")
                    positions[out++] = f
                }
            }
            read += complete
            if (got < bytes) {
                if (read == 0) throw MeshParseException("Le fichier STL est tronqué.")
                return Mesh(positions.copyOf(read * 9), read)
            }
        }
        return Mesh(positions, n)
    }

    private fun parseAscii(stream: InputStream): Mesh {
        val reader = BufferedReader(InputStreamReader(stream, Charsets.ISO_8859_1), 1 shl 16)
        val list = FloatList(9 * 4096)
        var vertexInFacet = 0
        var lineNo = 0
        while (true) {
            val raw = reader.readLine() ?: break
            lineNo++
            val line = raw.trim()
            if (line.length > 6 && line.regionMatches(0, "vertex", 0, 6, ignoreCase = true)) {
                val parts = line.substring(6).trim().split(WHITESPACE)
                if (parts.size < 3) throw MeshParseException("STL ASCII invalide à la ligne $lineNo.")
                for (k in 0 until 3) {
                    val v = parts[k].toFloatOrNull() ?: throw MeshParseException("Coordonnée illisible à la ligne $lineNo.")
                    if (v.isNaN() || v.isInfinite()) throw MeshParseException("Coordonnée invalide à la ligne $lineNo.")
                    list.add(v)
                }
                vertexInFacet++
            } else if (line.startsWith("endfacet", ignoreCase = true)) {
                if (vertexInFacet != 3) throw MeshParseException("Facette incomplète à la ligne $lineNo.")
                vertexInFacet = 0
            }
        }
        val triangles = list.size / 9
        return Mesh(list.toArray().copyOf(triangles * 9), triangles)
    }

    private val WHITESPACE = Regex("\\s+")

    internal fun readFully(stream: InputStream, buf: ByteArray, off: Int, len: Int): Int {
        var total = 0
        while (total < len) {
            val r = try {
                stream.read(buf, off + total, len - total)
            } catch (e: EOFException) {
                -1
            }
            if (r < 0) break
            total += r
        }
        return total
    }
}
