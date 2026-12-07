package com.printcost3d.core.mesh

import com.printcost3d.core.model.MeshInfo

/** Maillage triangulaire : 9 flottants (3 sommets x,y,z) par triangle, en millimètres. */
class Mesh(val positions: FloatArray, val triangleCount: Int) {
    init {
        require(positions.size >= triangleCount * 9) { "Tableau de sommets trop court" }
    }

    companion object {
        val EMPTY = Mesh(FloatArray(0), 0)

        fun merge(meshes: List<Mesh>): Mesh {
            val total = meshes.sumOf { it.triangleCount }
            val out = FloatArray(total * 9)
            var offset = 0
            meshes.forEach { m ->
                System.arraycopy(m.positions, 0, out, offset, m.triangleCount * 9)
                offset += m.triangleCount * 9
            }
            return Mesh(out, total)
        }
    }
}

/** Objet importé : un maillage, son nom, son nombre d'instances et ses statistiques. */
class MeshObject(
    val name: String,
    val mesh: Mesh,
    val quantity: Int,
    val info: MeshInfo,
)

/** Erreur lisible remontée à l'utilisateur pour un fichier illisible ou corrompu. */
class MeshParseException(message: String, cause: Throwable? = null) : Exception(message, cause)

fun interface ProgressListener {
    /** [fraction] entre 0 et 1. */
    fun onProgress(fraction: Float)
}
