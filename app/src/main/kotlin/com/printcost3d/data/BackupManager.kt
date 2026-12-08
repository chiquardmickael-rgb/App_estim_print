package com.printcost3d.data

import com.printcost3d.core.engine.QuoteCalculator
import com.printcost3d.core.model.Filament
import com.printcost3d.core.model.Printer
import com.printcost3d.core.model.Project
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupData(
    val format: String = "printcost3d-backup",
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: AppSettings,
    val printers: List<Printer>,
    val filaments: List<Filament>,
    val projects: List<Project>
)

/** Sauvegarde et restauration complètes au format JSON. */
@Singleton
class BackupManager @Inject constructor(
    private val settings: SettingsRepository,
    private val library: LibraryRepository,
    private val projects: ProjectRepository,
    json: Json
) {
    private val prettyJson = Json(json) { prettyPrint = true }

    suspend fun export(): String {
        val data = BackupData(
            settings = settings.current(),
            printers = library.allPrinters(),
            filaments = library.allFilaments(),
            projects = projects.all()
        )
        return prettyJson.encodeToString(BackupData.serializer(), data)
    }

    /** @throws IllegalArgumentException si le fichier n'est pas une sauvegarde valide. */
    suspend fun restore(raw: String) {
        val data = try {
            prettyJson.decodeFromString(BackupData.serializer(), raw)
        } catch (e: Exception) {
            throw IllegalArgumentException("Fichier de sauvegarde invalide.", e)
        }
        require(data.format == "printcost3d-backup") { "Ce fichier n'est pas une sauvegarde PrintCost 3D." }
        settings.replace(data.settings)
        library.replaceAll(data.printers, data.filaments)
        projects.replaceAll(data.projects)
        // Recalcule les totaux mémorisés de chaque projet.
        val s = data.settings
        data.projects.forEach { p ->
            val result = runCatching { QuoteCalculator.compute(p, data.printers, data.filaments, s.cost, s.pricing) }.getOrNull()
            projects.save(p, result)
        }
        settings.markSeeded()
    }
}
