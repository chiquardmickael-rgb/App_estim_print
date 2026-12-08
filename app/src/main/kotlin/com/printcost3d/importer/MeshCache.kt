package com.printcost3d.importer

import android.util.LruCache
import com.printcost3d.core.mesh.Mesh
import javax.inject.Inject
import javax.inject.Singleton

/** Cache mémoire des maillages d'aperçu, borné en nombre de triangles. */
@Singleton
class MeshCache @Inject constructor() {
    private val cache = object : LruCache<String, Mesh>(MAX_TRIANGLES) {
        override fun sizeOf(key: String, value: Mesh): Int = value.triangleCount.coerceAtLeast(1)
    }

    private fun key(path: String, index: Int?) = "$path#${index ?: -1}"

    fun get(path: String, index: Int?): Mesh? = cache.get(key(path, index))

    fun put(path: String, index: Int?, mesh: Mesh) {
        if (mesh.triangleCount in 1..MAX_TRIANGLES) cache.put(key(path, index), mesh)
    }

    companion object {
        private const val MAX_TRIANGLES = 4_000_000
    }
}
