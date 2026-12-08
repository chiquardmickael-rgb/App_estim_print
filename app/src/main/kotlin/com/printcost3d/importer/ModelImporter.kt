package com.printcost3d.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.printcost3d.core.mesh.Mesh
import com.printcost3d.core.mesh.MeshAnalyzer
import com.printcost3d.core.mesh.MeshObject
import com.printcost3d.core.mesh.MeshParseException
import com.printcost3d.core.mesh.SlicerPlate
import com.printcost3d.core.mesh.StlParser
import com.printcost3d.core.mesh.ThreeMfParser
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

enum class ModelFormat { STL, THREE_MF }

class ImportedModel(
    val fileName: String,
    val format: ModelFormat,
    val localPath: String,
    val objects: List<MeshObject>,
    val plates: List<SlicerPlate>,
    val slicer: String?,
    val printerModel: String?,
    val warnings: List<String>,
    val fileSizeBytes: Long
) {
    val hasSlicerData: Boolean get() = plates.any { it.weightG > 0 || it.printSeconds > 0 }
}

/**
 * Importe un fichier STL / 3MF : copie locale (aperçu ultérieur), puis analyse en arrière-plan
 * avec progression (0–0,3 copie, 0,3–1 analyse).
 */
@Singleton
class ModelImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val meshCache: MeshCache
) {
    private val modelsDir: File get() = File(context.filesDir, "models").apply { mkdirs() }

    suspend fun import(uri: Uri, displayName: String? = null, onProgress: (Float) -> Unit): ImportedModel = withContext(Dispatchers.IO) {
        val (queriedName, declaredSize) = queryNameAndSize(uri)
        val name = displayName ?: queriedName
        val resolver = context.contentResolver
        val tmp = File(modelsDir, "${UUID.randomUUID()}.tmp")
        try {
            val input = resolver.openInputStream(uri) ?: throw MeshParseException("Impossible d'ouvrir le fichier.")
            input.use { inp ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(256 * 1024)
                    var copied = 0L
                    while (true) {
                        ensureActive()
                        val r = inp.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                        copied += r
                        if (declaredSize > 0) onProgress(0.3f * (copied.toFloat() / declaredSize).coerceIn(0f, 1f))
                    }
                }
            }
        } catch (e: SecurityException) {
            tmp.delete()
            throw MeshParseException("Accès au fichier refusé.", e)
        } catch (e: java.io.IOException) {
            tmp.delete()
            throw MeshParseException("Lecture du fichier impossible : ${e.message ?: ""}", e)
        }
        val size = tmp.length()
        if (size == 0L) {
            tmp.delete()
            throw MeshParseException("Le fichier est vide.")
        }
        val format = detectFormat(name, tmp)
        val ext = if (format == ModelFormat.STL) "stl" else "3mf"
        val local = File(modelsDir, "${UUID.randomUUID()}.$ext")
        tmp.renameTo(local)
        try {
            withContext(Dispatchers.Default) {
                parseFile(local, format, name) { f -> onProgress(0.3f + 0.7f * f) }
            }
        } catch (e: MeshParseException) {
            local.delete()
            throw e
        } catch (e: OutOfMemoryError) {
            local.delete()
            throw MeshParseException("Fichier trop volumineux pour la mémoire de l'appareil.")
        } catch (e: Exception) {
            local.delete()
            throw MeshParseException("Fichier illisible : ${e.message ?: e.javaClass.simpleName}", e)
        }
    }

    private fun parseFile(file: File, format: ModelFormat, name: String, onProgress: (Float) -> Unit): ImportedModel {
        val size = file.length()
        return when (format) {
            ModelFormat.STL -> {
                val mesh = FileInputStream(file).use { StlParser.parse(it, size) { f -> onProgress(f * 0.8f) } }
                val info = MeshAnalyzer.analyze(mesh)
                onProgress(1f)
                val warnings = buildList {
                    if (info.closed == false) add("Maillage non fermé : ${info.boundaryEdges} arêtes ouvertes. Le volume peut être faux.")
                }
                meshCache.put(file.absolutePath, null, mesh)
                ImportedModel(
                    fileName = name,
                    format = format,
                    localPath = file.absolutePath,
                    objects = listOf(MeshObject(name.substringBeforeLast('.'), mesh, 1, info)),
                    plates = emptyList(),
                    slicer = null,
                    printerModel = null,
                    warnings = warnings,
                    fileSizeBytes = size
                )
            }
            ModelFormat.THREE_MF -> {
                val r = FileInputStream(file).use { ThreeMfParser.parse(it, size) { f -> onProgress(f) } }
                r.objects.forEachIndexed { i, o -> meshCache.put(file.absolutePath, i, o.mesh) }
                if (r.objects.isNotEmpty()) meshCache.put(file.absolutePath, null, Mesh.merge(r.objects.map { it.mesh }))
                ImportedModel(
                    fileName = name,
                    format = format,
                    localPath = file.absolutePath,
                    objects = r.objects,
                    plates = r.plates,
                    slicer = r.slicer,
                    printerModel = r.printerModel,
                    warnings = r.warnings,
                    fileSizeBytes = size
                )
            }
        }
    }

    /** Charge (ou recharge depuis le disque) le maillage d'aperçu d'une pièce. */
    suspend fun loadPreview(path: String, objectIndex: Int?): Mesh? = withContext(Dispatchers.Default) {
        meshCache.get(path, objectIndex)?.let { return@withContext it }
        val file = File(path)
        if (!file.exists()) return@withContext null
        try {
            if (path.endsWith(".stl", ignoreCase = true)) {
                val mesh = FileInputStream(file).use { StlParser.parse(it, file.length()) }
                meshCache.put(path, null, mesh)
                mesh
            } else {
                val r = FileInputStream(file).use { ThreeMfParser.parse(it, file.length()) }
                r.objects.forEachIndexed { i, o -> meshCache.put(path, i, o.mesh) }
                val merged = if (r.objects.isEmpty()) null else Mesh.merge(r.objects.map { it.mesh })
                merged?.let { meshCache.put(path, null, it) }
                if (objectIndex != null) r.objects.getOrNull(objectIndex)?.mesh else merged
            }
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun detectFormat(name: String, file: File): ModelFormat {
        val lower = name.lowercase()
        if (lower.endsWith(".3mf")) return ModelFormat.THREE_MF
        if (lower.endsWith(".stl")) return ModelFormat.STL
        val magic = ByteArray(2)
        FileInputStream(file).use { it.read(magic) }
        return if (magic[0] == 'P'.code.toByte() && magic[1] == 'K'.code.toByte()) ModelFormat.THREE_MF else ModelFormat.STL
    }

    private fun queryNameAndSize(uri: Uri): Pair<String, Long> {
        var name: String? = null
        var size = -1L
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = c.getString(ni)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        } catch (_: Exception) {
            // Certains fournisseurs ne gèrent pas la requête : on se rabat sur le chemin.
        }
        if (name == null) name = uri.lastPathSegment?.substringAfterLast('/')
        return (name ?: "modele") to size
    }
}
