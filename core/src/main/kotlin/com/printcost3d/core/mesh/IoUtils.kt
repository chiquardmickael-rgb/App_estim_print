package com.printcost3d.core.mesh

import java.io.FilterInputStream
import java.io.InputStream

/** Flux qui compte les octets lus pour publier la progression. */
class CountingInputStream(
    input: InputStream,
    private val totalSize: Long,
    private val listener: ProgressListener?,
) : FilterInputStream(input) {
    var count: Long = 0
        private set
    private var lastReported = -1

    override fun read(): Int {
        val b = super.read()
        if (b >= 0) advance(1)
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val r = super.read(b, off, len)
        if (r > 0) advance(r.toLong())
        return r
    }

    override fun skip(n: Long): Long {
        val r = super.skip(n)
        if (r > 0) advance(r)
        return r
    }

    private fun advance(n: Long) {
        count += n
        if (listener != null && totalSize > 0) {
            val pct = ((count * 100) / totalSize).toInt().coerceIn(0, 100)
            if (pct != lastReported) {
                lastReported = pct
                listener.onProgress(pct / 100f)
            }
        }
    }
}

/** Empêche un parseur (SAX…) de fermer le flux ZIP sous-jacent. */
class NonClosingInputStream(input: InputStream) : FilterInputStream(input) {
    override fun close() = Unit
}

/** Tableau de flottants extensible, sans boxing. */
class FloatList(initialCapacity: Int = 1024) {
    var data = FloatArray(initialCapacity.coerceAtLeast(16))
        private set
    var size = 0
        private set

    fun add(v: Float) {
        if (size == data.size) data = data.copyOf(grow(data.size))
        data[size++] = v
    }

    fun toArray(): FloatArray = data.copyOf(size)

    private fun grow(current: Int): Int {
        val next = current.toLong() * 2
        if (next > Int.MAX_VALUE - 16) throw MeshParseException("Fichier trop volumineux pour la mémoire disponible.")
        return next.toInt()
    }
}

class IntList(initialCapacity: Int = 1024) {
    var data = IntArray(initialCapacity.coerceAtLeast(16))
        private set
    var size = 0
        private set

    fun add(v: Int) {
        if (size == data.size) data = data.copyOf((data.size.toLong() * 2).coerceAtMost(Int.MAX_VALUE - 16L).toInt())
        data[size++] = v
    }

    operator fun get(i: Int): Int = data[i]
}
