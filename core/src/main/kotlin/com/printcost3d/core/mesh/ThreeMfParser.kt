package com.printcost3d.core.mesh

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.w3c.dom.Element
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.SAXParserFactory

/** Filament consommé sur une plaque, d'après le slicer. */
data class SlicerFilament(
    val index: Int,
    val type: String,
    val colorHex: String?,
    val grams: Double,
    val meters: Double,
)

/** Plaque tranchée par un slicer : poids et temps réels. */
data class SlicerPlate(
    val index: Int,
    val name: String,
    val printSeconds: Double,
    val weightG: Double,
    val filaments: List<SlicerFilament>,
    val objectNames: List<String>,
)

data class ThreeMfResult(
    val objects: List<MeshObject>,
    val plates: List<SlicerPlate>,
    val slicer: String?,
    val printerModel: String?,
    val filamentTypes: List<String>,
    val filamentColors: List<String>,
    val filamentDensities: List<Double>,
    val filamentCosts: List<Double>,
    val warnings: List<String>,
) {
    val hasSlicerData: Boolean get() = plates.any { it.weightG > 0 || it.printSeconds > 0 }
}

/**
 * Lecteur 3MF : archive ZIP contenant `3D/3dmodel.model` (XML), éventuellement des sous-modèles
 * (extension Production : Bambu Studio / OrcaSlicer) et des métadonnées de slicer.
 */
object ThreeMfParser {

    private const val MAX_METADATA_BYTES = 32L * 1024 * 1024
    private const val MAX_DEPTH = 16

    private class ObjectDef(
        val id: String,
        val name: String?,
        val vertices: FloatArray?,
        val triangles: IntArray?,
        val components: List<ComponentRef>,
    )

    private class ComponentRef(val objectId: String, val transform: DoubleArray, val path: String?)

    private class BuildItem(val objectId: String, val transform: DoubleArray, val path: String?)

    private class ModelDoc(val unitScale: Double, val objects: Map<String, ObjectDef>, val build: List<BuildItem>)

    fun parse(input: InputStream, totalSize: Long = -1L, progress: ProgressListener? = null): ThreeMfResult {
        val counting = CountingInputStream(input, totalSize, progress)
        val docs = mutableMapOf<String, ModelDoc>()
        val metadata = mutableMapOf<String, ByteArray>()
        val gcodeStats = mutableMapOf<Int, GcodeStats>()
        var rootPath: String? = null
        var entries = 0
        try {
            ZipInputStream(counting).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries++
                    val name = normalize(entry.name)
                    val lower = name.lowercase()
                    when {
                        entry.isDirectory -> Unit
                        lower.endsWith(".model") -> docs[lower] = parseModel(NonClosingInputStream(zip))
                        lower == "_rels/.rels" -> rootPath = findRootModel(readLimited(zip))
                        lower.startsWith("metadata/") && lower.endsWith(".gcode") -> {
                            val idx = Regex("plate_(\\d+)").find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                            gcodeStats[idx] = scanGcode(NonClosingInputStream(zip))
                        }
                        lower.startsWith("metadata/") &&
                            (lower.endsWith(".config") || lower.endsWith(".json") || lower.endsWith(".xml")) ->
                            metadata[lower] = readLimited(zip)
                        else -> Unit
                    }
                    zip.closeEntry()
                }
            }
        } catch (e: ZipException) {
            throw MeshParseException("Ce fichier 3MF est corrompu (archive ZIP illisible).", e)
        } catch (e: SAXException) {
            throw MeshParseException("Le modèle 3D du fichier 3MF est illisible (XML invalide).", e)
        } catch (e: MeshParseException) {
            throw e
        } catch (e: OutOfMemoryError) {
            throw MeshParseException("Fichier 3MF trop volumineux pour la mémoire disponible.")
        } catch (e: Exception) {
            throw MeshParseException("Impossible de lire le fichier 3MF : ${e.message ?: e.javaClass.simpleName}", e)
        }
        if (entries == 0) throw MeshParseException("Ce fichier n'est pas un 3MF valide (archive vide ou non ZIP).")

        val warnings = mutableListOf<String>()
        val rootKey = (rootPath ?: "3d/3dmodel.model").lowercase()
        val root = docs[rootKey] ?: docs.entries.firstOrNull { it.key.startsWith("3d/") && it.key.endsWith("3dmodel.model") }?.value
        val modelNames = parseModelSettingsNames(metadata["metadata/model_settings.config"])
        val objects = if (root != null) buildObjects(root, docs, modelNames, warnings) else emptyList()

        val projectSettings = parseProjectSettings(metadata)
        val plates = parseSliceInfo(metadata["metadata/slice_info.config"], projectSettings, gcodeStats)
        if (root == null && plates.isEmpty()) {
            throw MeshParseException("Aucun modèle 3D trouvé dans le fichier 3MF (3D/3dmodel.model manquant).")
        }
        if (objects.isEmpty() && plates.isEmpty()) {
            throw MeshParseException("Le fichier 3MF ne contient aucun objet imprimable.")
        }
        progress?.onProgress(1f)
        return ThreeMfResult(
            objects = objects,
            plates = plates,
            slicer = projectSettings.slicer,
            printerModel = projectSettings.printerModel,
            filamentTypes = projectSettings.types,
            filamentColors = projectSettings.colors,
            filamentDensities = projectSettings.densities,
            filamentCosts = projectSettings.costs,
            warnings = warnings,
        )
    }

    // ---------------------------------------------------------------- Modèle 3D

    private fun normalize(path: String): String = path.replace('\\', '/').trimStart('/')

    private fun readLimited(input: InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val r = input.read(buf)
            if (r < 0) break
            total += r
            if (total > MAX_METADATA_BYTES) throw MeshParseException("Métadonnées 3MF anormalement volumineuses.")
            out.write(buf, 0, r)
        }
        return out.toByteArray()
    }

    private fun newSaxParser() = SAXParserFactory.newInstance().apply {
        isNamespaceAware = false
        isValidating = false
        trySetFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        trySetFeature("http://xml.org/sax/features/external-general-entities", false)
        trySetFeature("http://xml.org/sax/features/external-parameter-entities", false)
    }.newSAXParser()

    private fun SAXParserFactory.trySetFeature(name: String, value: Boolean) {
        try {
            setFeature(name, value)
        } catch (_: Exception) {
            // Fonctionnalité non supportée par l'implémentation (Android) : ignorée.
        }
    }

    private fun parseModel(input: InputStream): ModelDoc {
        val handler = ModelHandler()
        newSaxParser().parse(InputSource(input), handler)
        return ModelDoc(handler.unitScale, handler.objects, handler.build)
    }

    private class ModelHandler : DefaultHandler() {
        var unitScale = 1.0
        val objects = mutableMapOf<String, ObjectDef>()
        val build = mutableListOf<BuildItem>()
        private var currentId: String? = null
        private var currentName: String? = null
        private var vertices: FloatList? = null
        private var triangles: IntList? = null
        private var components: MutableList<ComponentRef>? = null

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
            when (local(qName)) {
                "model" -> unitScale = unitToMm(attr(attributes, "unit"))
                "object" -> {
                    currentId = attr(attributes, "id")
                    currentName = attr(attributes, "name")
                    vertices = null
                    triangles = null
                    components = null
                }
                "vertices" -> if (vertices == null) vertices = FloatList(3 * 4096)
                "triangles" -> if (triangles == null) triangles = IntList(3 * 4096)
                "vertex" -> vertices?.let { v ->
                    v.add(number(attributes, "x"))
                    v.add(number(attributes, "y"))
                    v.add(number(attributes, "z"))
                }
                "triangle" -> triangles?.let { t ->
                    t.add(index(attributes, "v1"))
                    t.add(index(attributes, "v2"))
                    t.add(index(attributes, "v3"))
                }
                "components" -> if (components == null) components = mutableListOf()
                "component" -> components?.add(
                    ComponentRef(
                        objectId = attr(attributes, "objectid") ?: return,
                        transform = parseTransform(attr(attributes, "transform")),
                        path = attr(attributes, "path")?.let { normalize(it).lowercase() },
                    ),
                )
                "item" -> build += BuildItem(
                    objectId = attr(attributes, "objectid") ?: return,
                    transform = parseTransform(attr(attributes, "transform")),
                    path = attr(attributes, "path")?.let { normalize(it).lowercase() },
                )
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            if (local(qName) == "object") {
                val id = currentId ?: return
                val v = vertices
                val t = triangles
                objects[id] = ObjectDef(
                    id = id,
                    name = currentName,
                    vertices = v?.toArray(),
                    triangles = t?.let { it.data.copyOf(it.size) },
                    components = components.orEmpty(),
                )
                currentId = null
            }
        }

        private fun local(q: String) = q.substringAfter(':')

        private fun attr(a: Attributes, name: String): String? {
            for (i in 0 until a.length) {
                val q = a.getQName(i)
                if (q == name || q.endsWith(":$name")) return a.getValue(i)
            }
            return null
        }

        private fun number(a: Attributes, name: String): Float {
            val v = attr(a, name)?.toFloatOrNull() ?: throw MeshParseException("Sommet invalide dans le fichier 3MF.")
            if (v.isNaN() || v.isInfinite()) throw MeshParseException("Coordonnée invalide dans le fichier 3MF.")
            return v
        }

        private fun index(a: Attributes, name: String): Int =
            attr(a, name)?.toIntOrNull() ?: throw MeshParseException("Triangle invalide dans le fichier 3MF.")
    }

    private fun unitToMm(unit: String?): Double = when (unit?.lowercase()) {
        null, "", "millimeter" -> 1.0
        "micron" -> 0.001
        "centimeter" -> 10.0
        "meter" -> 1000.0
        "inch" -> 25.4
        "foot" -> 304.8
        else -> 1.0
    }

    /** Matrice 3MF 4×3 (ligne par ligne) : x' = m00·x + m10·y + m20·z + m30… */
    private fun parseTransform(raw: String?): DoubleArray {
        if (raw.isNullOrBlank()) return IDENTITY.copyOf()
        val v = raw.trim().split(Regex("\\s+")).mapNotNull { it.toDoubleOrNull() }
        return if (v.size == 12) v.toDoubleArray() else IDENTITY.copyOf()
    }

    private val IDENTITY = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0)

    /** Composition : appliquer [inner] puis [outer]. */
    private fun compose(inner: DoubleArray, outer: DoubleArray): DoubleArray {
        val r = DoubleArray(12)
        for (row in 0 until 4) {
            for (col in 0 until 3) {
                var s = 0.0
                for (k in 0 until 3) s += inner[row * 3 + k] * outer[k * 3 + col]
                if (row == 3) s += outer[9 + col]
                r[row * 3 + col] = s
            }
        }
        return r
    }

    private fun determinant(m: DoubleArray): Double =
        m[0] * (m[4] * m[8] - m[5] * m[7]) - m[1] * (m[3] * m[8] - m[5] * m[6]) + m[2] * (m[3] * m[7] - m[4] * m[6])

    private fun buildObjects(
        root: ModelDoc,
        docs: Map<String, ModelDoc>,
        modelNames: Map<String, String>,
        warnings: MutableList<String>,
    ): List<MeshObject> {
        data class Key(val objectId: String, val path: String?, val scale: Long)
        val grouped = LinkedHashMap<Key, Pair<BuildItem, Int>>()
        root.build.forEach { item ->
            val scale = Math.round(determinant(item.transform) * 1000)
            val key = Key(item.objectId, item.path, scale)
            val prev = grouped[key]
            grouped[key] = if (prev == null) item to 1 else prev.first to prev.second + 1
        }
        val rootKey = docs.entries.firstOrNull { it.value === root }?.key
        return grouped.values.mapNotNull { (item, count) ->
            val out = FloatList(9 * 1024)
            val docKey = item.path ?: rootKey
            resolve(docKey, item.objectId, item.transform, docs, root, out, 0)
            val triangles = out.size / 9
            if (triangles == 0) {
                warnings += "Objet ${item.objectId} vide, ignoré."
                return@mapNotNull null
            }
            val mesh = Mesh(out.toArray(), triangles)
            val doc = docKey?.let { docs[it] } ?: root
            val name = modelNames[item.objectId] ?: doc.objects[item.objectId]?.name ?: root.objects[item.objectId]?.name
            val info = MeshAnalyzer.analyze(mesh)
            if (info.closed == false) warnings += "« ${name ?: item.objectId} » : maillage non fermé (${info.boundaryEdges} arêtes ouvertes)."
            MeshObject(name?.takeIf { it.isNotBlank() } ?: "Objet ${item.objectId}", mesh, count, info)
        }
    }

    private fun resolve(
        docKey: String?,
        objectId: String,
        transform: DoubleArray,
        docs: Map<String, ModelDoc>,
        root: ModelDoc,
        out: FloatList,
        depth: Int,
    ) {
        if (depth > MAX_DEPTH) throw MeshParseException("Fichier 3MF invalide : composants imbriqués à l'infini.")
        val doc = docKey?.let { docs[it] } ?: root
        val obj = doc.objects[objectId] ?: return
        val v = obj.vertices
        val t = obj.triangles
        if (v != null && t != null) {
            val s = doc.unitScale
            val vertexCount = v.size / 3
            var i = 0
            while (i + 2 < t.size) {
                for (k in 0 until 3) {
                    val idx = t[i + k]
                    if (idx < 0 || idx >= vertexCount) throw MeshParseException("Fichier 3MF corrompu : indice de sommet hors limites.")
                    val x = v[idx * 3] * s
                    val y = v[idx * 3 + 1] * s
                    val z = v[idx * 3 + 2] * s
                    val m = transform
                    out.add((m[0] * x + m[3] * y + m[6] * z + m[9]).toFloat())
                    out.add((m[1] * x + m[4] * y + m[7] * z + m[10]).toFloat())
                    out.add((m[2] * x + m[5] * y + m[8] * z + m[11]).toFloat())
                }
                i += 3
            }
        }
        obj.components.forEach { c ->
            val childDoc = c.path ?: docKey
            resolve(childDoc, c.objectId, compose(c.transform, transform), docs, root, out, depth + 1)
        }
    }

    private fun findRootModel(bytes: ByteArray): String? {
        val doc = parseDom(bytes) ?: return null
        val rels = doc.getElementsByTagName("Relationship")
        for (i in 0 until rels.length) {
            val el = rels.item(i) as Element
            if (el.getAttribute("Type").endsWith("/3dmodel")) return normalize(el.getAttribute("Target"))
        }
        return null
    }

    private fun parseDom(bytes: ByteArray): org.w3c.dom.Document? = try {
        val factory = DocumentBuilderFactory.newInstance()
        try {
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        } catch (_: Exception) {
            // non supporté
        }
        factory.isExpandEntityReferences = false
        factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    } catch (_: Exception) {
        null
    }

    // ---------------------------------------------------------------- Métadonnées slicer

    private class ProjectSettings(
        val slicer: String?,
        val printerModel: String?,
        val types: List<String>,
        val colors: List<String>,
        val densities: List<Double>,
        val costs: List<Double>,
    )

    private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun parseProjectSettings(metadata: Map<String, ByteArray>): ProjectSettings {
        // Bambu Studio / OrcaSlicer : JSON
        metadata["metadata/project_settings.config"]?.let { bytes ->
            val obj = try {
                lenientJson.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
            } catch (_: Exception) {
                null
            }
            if (obj != null) {
                return ProjectSettings(
                    slicer = sliceInfoSlicer(metadata) ?: "Bambu Studio / OrcaSlicer",
                    printerModel = obj["printer_model"].asStringList().firstOrNull(),
                    types = obj["filament_type"].asStringList(),
                    colors = obj["filament_colour"].asStringList(),
                    densities = obj["filament_density"].asStringList().mapNotNull { it.toDoubleOrNull() },
                    costs = obj["filament_cost"].asStringList().mapNotNull { it.toDoubleOrNull() },
                )
            }
        }
        // PrusaSlicer : « ; clé = valeur »
        val prusa = metadata["metadata/slic3r_pe.config"] ?: metadata["metadata/prusaslicer.config"]
        if (prusa != null) {
            val map = prusa.toString(Charsets.UTF_8).lineSequence()
                .map { it.trim().removePrefix(";").trim() }
                .filter { "=" in it }
                .associate { it.substringBefore("=").trim() to it.substringAfter("=").trim() }
            fun list(key: String) = map[key]?.split(';', ',')?.map { it.trim().trim('"') }?.filter { it.isNotEmpty() }.orEmpty()
            return ProjectSettings(
                slicer = "PrusaSlicer",
                printerModel = map["printer_model"],
                types = list("filament_type"),
                colors = list("filament_colour"),
                densities = list("filament_density").mapNotNull { it.toDoubleOrNull() },
                costs = list("filament_cost").mapNotNull { it.toDoubleOrNull() },
            )
        }
        return ProjectSettings(sliceInfoSlicer(metadata), null, emptyList(), emptyList(), emptyList(), emptyList())
    }

    private fun sliceInfoSlicer(metadata: Map<String, ByteArray>): String? {
        val bytes = metadata["metadata/slice_info.config"] ?: return null
        val doc = parseDom(bytes) ?: return null
        val items = doc.getElementsByTagName("header_item")
        for (i in 0 until items.length) {
            val el = items.item(i) as Element
            if (el.getAttribute("key") == "X-BBL-Client-Type") return "Bambu Studio"
        }
        return null
    }

    private fun JsonElement?.asStringList(): List<String> = when (this) {
        is JsonArray -> mapNotNull { (it as? JsonPrimitive)?.content }
        is JsonPrimitive -> listOf(content)
        else -> emptyList()
    }

    private fun parseModelSettingsNames(bytes: ByteArray?): Map<String, String> {
        if (bytes == null) return emptyMap()
        val doc = parseDom(bytes) ?: return emptyMap()
        val result = mutableMapOf<String, String>()
        val objects = doc.getElementsByTagName("object")
        for (i in 0 until objects.length) {
            val el = objects.item(i) as Element
            val id = el.getAttribute("id")
            val children = el.childNodes
            for (j in 0 until children.length) {
                val c = children.item(j) as? Element ?: continue
                if (c.tagName == "metadata" && c.getAttribute("key") == "name") {
                    result[id] = c.getAttribute("value")
                    break
                }
            }
        }
        return result
    }

    private fun parseSliceInfo(
        bytes: ByteArray?,
        settings: ProjectSettings,
        gcode: Map<Int, GcodeStats>,
    ): List<SlicerPlate> {
        val plates = mutableListOf<SlicerPlate>()
        val doc = bytes?.let { parseDom(it) }
        if (doc != null) {
            val nodes = doc.getElementsByTagName("plate")
            for (i in 0 until nodes.length) {
                val plate = nodes.item(i) as Element
                val meta = mutableMapOf<String, String>()
                val filaments = mutableListOf<SlicerFilament>()
                val objectNames = mutableListOf<String>()
                val children = plate.childNodes
                for (j in 0 until children.length) {
                    val c = children.item(j) as? Element ?: continue
                    when (c.tagName) {
                        "metadata" -> meta[c.getAttribute("key")] = c.getAttribute("value")
                        "object" -> if (c.getAttribute("skipped") != "true") objectNames += c.getAttribute("name")
                        "filament" -> {
                            val idx = c.getAttribute("id").toIntOrNull() ?: (filaments.size + 1)
                            val grams = c.getAttribute("used_g").toDoubleOrNull() ?: 0.0
                            if (grams > 0) {
                                filaments += SlicerFilament(
                                    index = idx,
                                    type = c.getAttribute("type").ifBlank { settings.types.getOrNull(idx - 1) ?: "PLA" },
                                    colorHex = c.getAttribute("color").ifBlank { settings.colors.getOrNull(idx - 1) }?.let(::normalizeColor),
                                    grams = grams,
                                    meters = c.getAttribute("used_m").toDoubleOrNull() ?: 0.0,
                                )
                            }
                        }
                    }
                }
                val index = meta["index"]?.toIntOrNull() ?: (i + 1)
                val g = gcode[index]
                val seconds = meta["prediction"]?.toDoubleOrNull()?.takeIf { it > 0 } ?: g?.seconds ?: 0.0
                val weight = meta["weight"]?.toDoubleOrNull()?.takeIf { it > 0 } ?: filaments.sumOf { it.grams }.takeIf { it > 0 } ?: g?.grams ?: 0.0
                if (seconds <= 0 && weight <= 0) continue
                plates += SlicerPlate(
                    index = index,
                    name = objectNames.distinct().joinToString(", ").ifBlank { "Plaque $index" },
                    printSeconds = seconds,
                    weightG = weight,
                    filaments = filaments.ifEmpty { fallbackFilaments(weight, settings) },
                    objectNames = objectNames,
                )
            }
        }
        // Pas de slice_info mais du G-code embarqué (PrusaSlicer, export « plaque tranchée »).
        if (plates.isEmpty()) {
            gcode.toSortedMap().forEach { (index, g) ->
                if (g.grams > 0 || g.seconds > 0) {
                    val perExtruder = g.gramsPerExtruder.filter { it > 0 }
                    val filaments = if (perExtruder.size > 1) {
                        g.gramsPerExtruder.mapIndexedNotNull { k, grams ->
                            if (grams <= 0) {
                                null
                            } else {
                                SlicerFilament(k + 1, settings.types.getOrNull(k) ?: "PLA", settings.colors.getOrNull(k)?.let(::normalizeColor), grams, 0.0)
                            }
                        }
                    } else {
                        fallbackFilaments(g.grams, settings)
                    }
                    plates += SlicerPlate(index, "Plaque $index", g.seconds, g.grams, filaments, emptyList())
                }
            }
        }
        return plates
    }

    private fun fallbackFilaments(grams: Double, settings: ProjectSettings): List<SlicerFilament> =
        if (grams > 0) {
            listOf(SlicerFilament(1, settings.types.firstOrNull() ?: "PLA", settings.colors.firstOrNull()?.let(::normalizeColor), grams, 0.0))
        } else {
            emptyList()
        }

    private fun normalizeColor(raw: String): String? {
        val s = raw.trim().removePrefix("#")
        return when (s.length) {
            6 -> "#${s.uppercase()}"
            8 -> "#${s.substring(0, 6).uppercase()}" // RRGGBBAA
            else -> null
        }
    }

    // ---------------------------------------------------------------- G-code embarqué

    class GcodeStats(val seconds: Double, val grams: Double, val gramsPerExtruder: List<Double>)

    private val timeRegex = Regex("(?:(\\d+)d)?\\s*(?:(\\d+)h)?\\s*(?:(\\d+)m)?\\s*(?:(\\d+)s)?")

    fun parseDuration(raw: String): Double {
        val s = raw.trim()
        val m = timeRegex.find(s) ?: return 0.0
        val (d, h, min, sec) = m.destructured
        return (d.toDoubleOrNull() ?: 0.0) * 86400 + (h.toDoubleOrNull() ?: 0.0) * 3600 +
            (min.toDoubleOrNull() ?: 0.0) * 60 + (sec.toDoubleOrNull() ?: 0.0)
    }

    /** Lit uniquement les commentaires « ; clé = valeur » utiles d'un G-code. */
    fun scanGcode(input: InputStream): GcodeStats {
        val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8), 1 shl 16)
        var seconds = 0.0
        var grams = 0.0
        var perExtruder = emptyList<Double>()
        while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty() || line[0] != ';') continue
            val l = line.lowercase()
            when {
                "total estimated time" in l -> {
                    val v = parseDuration(l.substringAfter("total estimated time").trimStart(':', ' ', '='))
                    if (v > 0) seconds = v
                }
                "estimated printing time (normal mode)" in l -> {
                    val v = parseDuration(l.substringAfter("=").trim())
                    if (v > 0) seconds = v
                }
                "model printing time" in l && seconds == 0.0 -> {
                    seconds = parseDuration(l.substringAfter(":").substringBefore(";"))
                }
                "total filament weight [g]" in l || "total filament used [g]" in l -> {
                    l.substringAfterLast(':').substringAfterLast('=').split(',').mapNotNull { it.trim().toDoubleOrNull() }.let {
                        if (it.isNotEmpty()) grams = it.sum()
                    }
                }
                "filament used [g]" in l -> {
                    val values = l.substringAfter("=").split(',').mapNotNull { it.trim().toDoubleOrNull() }
                    if (values.isNotEmpty()) {
                        perExtruder = values
                        if (grams == 0.0) grams = values.sum()
                    }
                }
            }
        }
        return GcodeStats(seconds, grams, perExtruder)
    }
}
