package com.printcost3d.ui.screens.editor

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.printcost3d.R
import com.printcost3d.core.engine.PartFactory
import com.printcost3d.core.engine.QuoteCalculator
import com.printcost3d.core.engine.QuoteResult
import com.printcost3d.core.mesh.Mesh
import com.printcost3d.core.mesh.MeshParseException
import com.printcost3d.core.model.CostSettings
import com.printcost3d.core.model.Filament
import com.printcost3d.core.model.FilamentLine
import com.printcost3d.core.model.FilamentType
import com.printcost3d.core.model.Part
import com.printcost3d.core.model.PartSource
import com.printcost3d.core.model.PricingSettings
import com.printcost3d.core.model.Printer
import com.printcost3d.core.model.Project
import com.printcost3d.core.model.SliceSettings
import com.printcost3d.data.AppSettings
import com.printcost3d.data.LibraryRepository
import com.printcost3d.data.ProjectRepository
import com.printcost3d.data.SettingsRepository
import com.printcost3d.export.Exporter
import com.printcost3d.export.SharePayload
import com.printcost3d.importer.ImportedModel
import com.printcost3d.importer.ModelFormat
import com.printcost3d.importer.ModelImporter
import com.printcost3d.importer.PendingImport
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ImportProgress(val fileName: String, val progress: Float)

sealed interface EditorMessage {
    data class Text(val text: String) : EditorMessage
    data class Res(val resId: Int, val arg: String? = null) : EditorMessage
    data class Share(val payload: SharePayload) : EditorMessage
    data class Saved(val projectId: Long) : EditorMessage
}

data class EditorUiState(
    val project: Project,
    val printers: List<Printer> = emptyList(),
    val filaments: List<Filament> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val result: QuoteResult? = null,
    val importing: ImportProgress? = null,
    val selectedPartId: String? = null,
    val preview: Mesh? = null,
    val importWarnings: List<String> = emptyList(),
    val importInfo: String? = null,
    val dirty: Boolean = false,
    val loaded: Boolean = false
) {
    val selectedPart: Part? get() = project.parts.firstOrNull { it.id == selectedPartId } ?: project.parts.firstOrNull()
    fun printer(id: Long): Printer? = printers.firstOrNull { it.id == id }
    fun filament(id: Long): Filament? = filaments.firstOrNull { it.id == id }
}

@HiltViewModel
class EditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val library: LibraryRepository,
    private val projects: ProjectRepository,
    private val settingsRepo: SettingsRepository,
    private val importer: ModelImporter,
    private val exporter: Exporter,
    private val pendingImport: PendingImport,
    @ApplicationContext private val appContext: Context
) : ViewModel() {

    /** 0 = nouveau projet, -1 = calcul rapide. */
    private val projectId: Long = savedStateHandle.get<String>("id")?.toLongOrNull() ?: QUICK_ID
    val isQuick: Boolean = projectId == QUICK_ID

    private val project = MutableStateFlow<Project?>(null)
    private val transient = MutableStateFlow(TransientState())

    private data class TransientState(
        val importing: ImportProgress? = null,
        val selectedPartId: String? = null,
        val preview: Mesh? = null,
        val importWarnings: List<String> = emptyList(),
        val importInfo: String? = null,
        val dirty: Boolean = false
    )

    private val _messages = MutableSharedFlow<EditorMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<EditorMessage> = _messages

    private var importJob: Job? = null

    private val resultFlow = combine(project.filterNotNull(), library.printers, library.filaments, settingsRepo.settings) { p, printers, filaments, s ->
        if (printers.isEmpty() || filaments.isEmpty()) {
            null
        } else {
            runCatching { QuoteCalculator.compute(p, printers, filaments, s.cost, s.pricing) }.getOrNull()
        }
    }.flowOn(Dispatchers.Default)

    val state: StateFlow<EditorUiState> = combine(
        project,
        library.printers,
        library.filaments,
        settingsRepo.settings,
        combine(resultFlow, transient) { r, t -> r to t }
    ) { p, printers, filaments, s, (r, t) ->
        EditorUiState(
            project = p ?: Project(name = "", parts = emptyList()),
            printers = printers,
            filaments = filaments,
            settings = s,
            result = r,
            importing = t.importing,
            selectedPartId = t.selectedPartId,
            preview = t.preview,
            importWarnings = t.importWarnings,
            importInfo = t.importInfo,
            dirty = t.dirty,
            loaded = p != null && printers.isNotEmpty()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditorUiState(project = Project(name = "", parts = emptyList())))

    init {
        viewModelScope.launch {
            library.seedIfNeeded()
            val printers = library.printers.first { it.isNotEmpty() }
            val filaments = library.filaments.first { it.isNotEmpty() }
            val s = settingsRepo.current()
            val loaded = when {
                projectId > 0 -> projects.get(projectId)
                else -> null
            }
            project.value = loaded?.let { fixReferences(it, printers, filaments, s) } ?: newProject(printers, filaments, s)
            loaded?.parts?.firstOrNull()?.let { selectPart(it.id) }
        }
        // Fichiers reçus via « Ouvrir avec » : traités par l'écran de calcul rapide.
        if (isQuick) {
            viewModelScope.launch {
                pendingImport.uri.filterNotNull().collect {
                    project.first { p -> p != null }
                    pendingImport.consume()?.let { uri -> importUri(uri) }
                }
            }
        }
        // Garde les références valides si la bibliothèque change (suppression d'un filament…).
        viewModelScope.launch {
            combine(library.printers, library.filaments) { a, b -> a to b }.collect { (printers, filaments) ->
                val p = project.value ?: return@collect
                if (printers.isEmpty() || filaments.isEmpty()) return@collect
                val fixed = fixReferences(p, printers, filaments, settingsRepo.current())
                if (fixed != p) project.value = fixed
            }
        }
    }

    private fun defaultPrinter(printers: List<Printer>, s: AppSettings) = printers.firstOrNull { it.id == s.lastPrinterId } ?: printers.first()
    private fun defaultFilament(filaments: List<Filament>, s: AppSettings) = filaments.firstOrNull { it.id == s.lastFilamentId } ?: filaments.first()

    private fun newProject(printers: List<Printer>, filaments: List<Filament>, s: AppSettings): Project {
        val printer = defaultPrinter(printers, s)
        val filament = defaultFilament(filaments, s)
        val part = Part(
            id = PartFactory.newId(),
            name = "Pièce 1",
            printerId = printer.id,
            filamentLines = listOf(FilamentLine(filament.id, 25.0)),
            printMinutes = 90.0,
            previewColor = filament.colorHex
        )
        return Project(name = if (isQuick) "" else "Nouveau projet", parts = listOf(part))
    }

    private fun fixReferences(p: Project, printers: List<Printer>, filaments: List<Filament>, s: AppSettings): Project {
        val printerIds = printers.map { it.id }.toSet()
        val filamentIds = filaments.map { it.id }.toSet()
        val dp = defaultPrinter(printers, s)
        val df = defaultFilament(filaments, s)
        return p.copy(
            parts = p.parts.map { part ->
                part.copy(
                    printerId = if (part.printerId in printerIds) part.printerId else dp.id,
                    filamentLines = part.filamentLines.map { l -> if (l.filamentId in filamentIds) l else l.copy(filamentId = df.id) }
                )
            }
        )
    }

    // ------------------------------------------------------------------ Édition

    private fun edit(transform: (Project) -> Project) {
        project.update { it?.let(transform) }
        transient.update { it.copy(dirty = true) }
    }

    fun setName(name: String) = edit { it.copy(name = name) }
    fun setClient(client: String) = edit { it.copy(client = client) }
    fun setNotes(notes: String) = edit { it.copy(notes = notes) }

    fun updatePart(id: String, transform: (Part) -> Part) = edit { p -> p.copy(parts = p.parts.map { if (it.id == id) transform(it) else it }) }

    fun addManualPart() {
        val s = state.value
        if (s.printers.isEmpty() || s.filaments.isEmpty()) return
        val printer = s.selectedPart?.let { s.printer(it.printerId) } ?: defaultPrinter(s.printers, s.settings)
        val filament = defaultFilament(s.filaments, s.settings)
        val part = Part(
            id = PartFactory.newId(),
            name = "Pièce ${s.project.parts.size + 1}",
            printerId = printer.id,
            filamentLines = listOf(FilamentLine(filament.id, 20.0)),
            printMinutes = 60.0,
            previewColor = filament.colorHex
        )
        edit { it.copy(parts = it.parts + part) }
        selectPart(part.id)
    }

    fun removePart(id: String) {
        edit { it.copy(parts = it.parts.filterNot { p -> p.id == id }) }
        if (transient.value.selectedPartId == id) selectPart(project.value?.parts?.firstOrNull()?.id)
    }

    fun duplicatePart(id: String) = edit { p ->
        val src = p.parts.firstOrNull { it.id == id } ?: return@edit p
        val idx = p.parts.indexOf(src)
        val copy = src.copy(id = PartFactory.newId(), name = "${src.name} (copie)")
        p.copy(parts = p.parts.toMutableList().apply { add(idx + 1, copy) })
    }

    fun setQuantity(id: String, qty: Int) = updatePart(id) { it.copy(quantity = qty.coerceIn(1, 100_000)) }

    fun setPrinter(id: String, printerId: Long) {
        val s = state.value
        val printer = s.printer(printerId) ?: return
        updatePart(id) { part -> reestimateIfMesh(part.copy(printerId = printerId), printer, s) }
        viewModelScope.launch { settingsRepo.update { it.copy(lastPrinterId = printerId) } }
    }

    fun setFilament(id: String, lineIndex: Int, filamentId: Long) {
        val s = state.value
        val filament = s.filament(filamentId) ?: return
        updatePart(id) { part ->
            val lines = part.filamentLines.toMutableList()
            if (lineIndex in lines.indices) lines[lineIndex] = lines[lineIndex].copy(filamentId = filamentId, label = filament.displayName)
            val updated = part.copy(filamentLines = lines, previewColor = if (lineIndex == 0) filament.colorHex else part.previewColor)
            if (lineIndex == 0) reestimateIfMesh(updated, s.printer(part.printerId), s) else updated
        }
        viewModelScope.launch { settingsRepo.update { it.copy(lastFilamentId = filamentId) } }
    }

    fun setGrams(id: String, lineIndex: Int, grams: Double) = updatePart(id) { part ->
        val lines = part.filamentLines.toMutableList()
        if (lineIndex in lines.indices) lines[lineIndex] = lines[lineIndex].copy(grams = grams)
        part.copy(filamentLines = lines)
    }

    fun addFilamentLine(id: String) {
        val s = state.value
        val f = defaultFilament(s.filaments, s.settings)
        updatePart(id) { it.copy(filamentLines = it.filamentLines + FilamentLine(f.id, 5.0, f.displayName), colorChanges = it.colorChanges + 1) }
    }

    fun removeFilamentLine(id: String, lineIndex: Int) = updatePart(id) { part ->
        if (part.filamentLines.size <= 1) part else part.copy(filamentLines = part.filamentLines.filterIndexed { i, _ -> i != lineIndex }, colorChanges = (part.colorChanges - 1).coerceAtLeast(0))
    }

    fun setMinutes(id: String, minutes: Double) = updatePart(id) { it.copy(printMinutes = minutes.coerceAtLeast(0.0)) }

    fun setSlice(id: String, slice: SliceSettings) {
        val s = state.value
        updatePart(id) { part ->
            val printer = s.printer(part.printerId) ?: return@updatePart part
            val filament = part.filamentLines.firstOrNull()?.let { s.filament(it.filamentId) } ?: return@updatePart part
            if (part.meshInfo != null && part.source != PartSource.SLICER) PartFactory.reestimate(part, printer, filament, slice) else part.copy(sliceSettings = slice)
        }
    }

    private fun reestimateIfMesh(part: Part, printer: Printer?, s: EditorUiState): Part {
        if (part.meshInfo == null || part.source == PartSource.SLICER || part.source == PartSource.MANUAL || printer == null) return part
        val filament = part.filamentLines.firstOrNull()?.let { s.filament(it.filamentId) } ?: return part
        return PartFactory.reestimate(part, printer, filament, part.sliceSettings ?: s.settings.defaultSlice)
    }

    /** Repasse une pièce issue d'un fichier en saisie manuelle (on garde les valeurs actuelles). */
    fun detachToManual(id: String) = updatePart(id) { it.copy(source = PartSource.MANUAL) }

    fun updateCost(transform: (CostSettings) -> CostSettings) = viewModelScope.launch { settingsRepo.update { it.copy(cost = transform(it.cost)) } }
    fun updatePricing(transform: (PricingSettings) -> PricingSettings) = viewModelScope.launch { settingsRepo.update { it.copy(pricing = transform(it.pricing)) } }

    // ------------------------------------------------------------------ Aperçu

    fun selectPart(id: String?) {
        transient.update { it.copy(selectedPartId = id) }
        val part = project.value?.parts?.firstOrNull { it.id == id } ?: run {
            transient.update { it.copy(preview = null) }
            return
        }
        val path = part.modelPath
        if (path == null) {
            transient.update { it.copy(preview = null) }
            return
        }
        viewModelScope.launch {
            val mesh = importer.loadPreview(path, part.modelObjectIndex)
            if (transient.value.selectedPartId == id) transient.update { it.copy(preview = mesh) }
        }
    }

    // ------------------------------------------------------------------ Import

    /** Modèle d'exemple embarqué, pour essayer l'application sans fichier. */
    fun importSample() {
        viewModelScope.launch {
            // Copie du modèle embarqué vers le cache : l'import passe ensuite par le chemin habituel.
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    File(appContext.cacheDir, "sample_vase.stl").also { f ->
                        appContext.resources.openRawResource(R.raw.sample_vase).use { inp -> f.outputStream().use { inp.copyTo(it) } }
                    }
                }
            }.getOrElse {
                _messages.emit(EditorMessage.Text("Modèle d'exemple indisponible : ${it.message}"))
                return@launch
            }
            importUri(Uri.fromFile(file), "Vase exemple.stl")
        }
    }

    fun importUri(uri: Uri, displayName: String? = null) {
        importJob?.cancel()
        importJob = viewModelScope.launch {
            transient.update { it.copy(importing = ImportProgress("", 0f), importWarnings = emptyList(), importInfo = null) }
            try {
                val model = importer.import(uri, displayName) { f ->
                    transient.update { it.copy(importing = ImportProgress(it.importing?.fileName ?: "", f)) }
                }
                applyImport(model)
            } catch (e: MeshParseException) {
                _messages.emit(EditorMessage.Text(e.message ?: "Fichier illisible."))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.emit(EditorMessage.Text("Import impossible : ${e.message ?: e.javaClass.simpleName}"))
            } finally {
                transient.update { it.copy(importing = null) }
            }
        }
    }

    fun cancelImport() {
        importJob?.cancel()
        transient.update { it.copy(importing = null) }
    }

    private suspend fun applyImport(model: ImportedModel) {
        val s = state.value
        val settings = settingsRepo.current()
        val printers = library.allPrinters()
        var filaments = library.allFilaments()
        val currentPart = s.selectedPart
        val printer = currentPart?.let { p -> printers.firstOrNull { it.id == p.printerId } }
            ?: model.printerModel?.let { pm -> printers.firstOrNull { pm.contains(it.model, ignoreCase = true) } }
            ?: defaultPrinter(printers, settings)
        val preferred = currentPart?.filamentLines?.firstOrNull()?.let { l -> filaments.firstOrNull { it.id == l.filamentId } } ?: defaultFilament(filaments, settings)
        val slice = settings.defaultSlice.copy(nozzleDiameter = printer.nozzleDiameter)

        val parts = mutableListOf<Part>()
        if (model.hasSlicerData) {
            model.plates.forEach { plate ->
                // Filaments absents de la bibliothèque : ajout automatique (prix par défaut, modifiable).
                plate.filaments.forEach { sf ->
                    val type = FilamentType.fromLabel(sf.type)
                    if (filaments.none { it.type == type }) {
                        val created = Filament(brand = "Import", name = "${type.label} ${sf.colorHex ?: ""}".trim(), type = type, colorHex = sf.colorHex ?: "#00E5FF", spoolPrice = 20.0)
                        val newId = library.saveFilament(created)
                        filaments = filaments + created.copy(id = newId)
                    }
                }
                val single = model.objects.singleOrNull()
                val part = PartFactory.fromPlate(
                    plate = plate,
                    printer = printer,
                    resolveFilament = { sf -> PartFactory.bestMatch(sf, filaments, preferred) ?: preferred },
                    fileName = model.fileName,
                    meshInfo = single?.info
                )
                val first = part.filamentLines.firstOrNull()?.let { l -> filaments.firstOrNull { it.id == l.filamentId } }
                parts += part.copy(
                    colorChanges = 0,
                    modelPath = model.localPath,
                    modelObjectIndex = if (model.objects.size > 1) null else 0.takeIf { model.objects.isNotEmpty() },
                    previewColor = plate.filaments.firstOrNull()?.colorHex ?: first?.colorHex
                )
            }
            transient.update { it.copy(importInfo = "slicer:${model.slicer ?: ""}") }
        } else {
            val source = if (model.format == ModelFormat.STL) PartSource.STL else PartSource.THREE_MF
            model.objects.forEachIndexed { i, obj ->
                val part = PartFactory.fromMeshObject(obj, printer, preferred, slice, source, model.fileName)
                parts += part.copy(
                    modelPath = model.localPath,
                    modelObjectIndex = if (model.format == ModelFormat.STL) null else i,
                    previewColor = preferred.colorHex
                )
            }
            transient.update { it.copy(importInfo = "estimate") }
        }
        if (parts.isEmpty()) {
            _messages.emit(EditorMessage.Text("Aucune pièce imprimable trouvée dans ${model.fileName}."))
            return
        }
        val baseName = model.fileName.substringBeforeLast('.')
        edit { p ->
            if (isQuick) {
                p.copy(name = baseName, parts = parts)
            } else {
                val existing = if (p.parts.size == 1 && p.parts[0].source == PartSource.MANUAL && p.parts[0].modelPath == null && !transient.value.dirty) emptyList() else p.parts
                p.copy(name = p.name.ifBlank { baseName }, parts = existing + parts)
            }
        }
        transient.update { it.copy(importWarnings = model.warnings) }
        selectPart(parts.first().id)
    }

    // ------------------------------------------------------------------ Enregistrement / export

    fun save(onSaved: ((Long) -> Unit)? = null) = viewModelScope.launch {
        val p = project.value ?: return@launch
        val toSave = if (isQuick) p.copy(id = 0, name = p.name.ifBlank { "Calcul du ${java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.FRANCE).format(java.util.Date())}" }) else p
        val id = projects.save(toSave, state.value.result)
        if (!isQuick) project.update { it?.copy(id = id) }
        transient.update { it.copy(dirty = false) }
        _messages.emit(EditorMessage.Saved(id))
        onSaved?.invoke(id)
    }

    fun consumeStock() = viewModelScope.launch {
        val p = project.value ?: return@launch
        val usage = mutableMapOf<Long, Double>()
        p.parts.forEach { part -> part.filamentLines.forEach { l -> usage[l.filamentId] = (usage[l.filamentId] ?: 0.0) + l.grams * part.quantity } }
        library.consumeStock(usage)
        _messages.emit(EditorMessage.Text("Stock de filament mis à jour."))
    }

    fun exportPdf() = viewModelScope.launch {
        val s = state.value
        val r = s.result ?: return@launch
        val number = settingsRepo.nextQuoteNumber()
        runCatching { exporter.pdfQuote(s.project, r, s.settings, number) }
            .onSuccess { _messages.emit(EditorMessage.Share(it)) }
            .onFailure { _messages.emit(EditorMessage.Text("Export PDF impossible : ${it.message}")) }
    }

    fun shareImage() = viewModelScope.launch {
        val s = state.value
        val r = s.result ?: return@launch
        runCatching { exporter.shareImage(s.project, r, s.settings) }
            .onSuccess { _messages.emit(EditorMessage.Share(it)) }
            .onFailure { _messages.emit(EditorMessage.Text("Partage impossible : ${it.message}")) }
    }

    fun shareText() = viewModelScope.launch {
        val s = state.value
        val r = s.result ?: return@launch
        _messages.emit(EditorMessage.Share(SharePayload(null, "text/plain", exporter.shareText(s.project, r, s.settings), "PrintCost 3D")))
    }

    fun resetQuick() = viewModelScope.launch {
        val printers = library.allPrinters()
        val filaments = library.allFilaments()
        if (printers.isEmpty() || filaments.isEmpty()) return@launch
        project.value = newProject(printers, filaments, settingsRepo.current())
        transient.value = TransientState()
    }

    val currencySymbol: StateFlow<String> = settingsRepo.settings.map { it.currencySymbol }.stateIn(viewModelScope, SharingStarted.Eagerly, "€")

    companion object {
        const val QUICK_ID = -1L
    }
}
