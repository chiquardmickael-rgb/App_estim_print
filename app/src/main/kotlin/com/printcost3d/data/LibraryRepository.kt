package com.printcost3d.data

import com.printcost3d.core.model.Filament
import com.printcost3d.core.model.Printer
import com.printcost3d.core.presets.Presets
import com.printcost3d.data.db.FilamentDao
import com.printcost3d.data.db.FilamentEntity
import com.printcost3d.data.db.PrinterDao
import com.printcost3d.data.db.PrinterEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

@Singleton
class LibraryRepository @Inject constructor(
    private val printerDao: PrinterDao,
    private val filamentDao: FilamentDao,
    private val settings: SettingsRepository,
    private val json: Json
) {
    private val seedMutex = Mutex()

    val printers: Flow<List<Printer>> = printerDao.observeAll().map { list -> list.mapNotNull { it.toPrinter() } }
    val filaments: Flow<List<Filament>> = filamentDao.observeAll().map { list -> list.mapNotNull { it.toFilament() } }

    private fun PrinterEntity.toPrinter(): Printer? = try {
        this@LibraryRepository.json.decodeFromString(Printer.serializer(), this.json).copy(id = id)
    } catch (_: Exception) {
        null
    }

    private fun FilamentEntity.toFilament(): Filament? = try {
        this@LibraryRepository.json.decodeFromString(Filament.serializer(), this.json).copy(id = id)
    } catch (_: Exception) {
        null
    }

    /** Pré-remplit la bibliothèque avec les imprimantes et filaments courants au premier lancement. */
    suspend fun seedIfNeeded() = seedMutex.withLock {
        if (settings.isSeeded()) return@withLock
        if (printerDao.getAll().isEmpty()) {
            Presets.printers.forEachIndexed { i, p -> savePrinter(p.copy(id = 0), position = i) }
        }
        if (filamentDao.getAll().isEmpty()) {
            Presets.filaments.forEachIndexed { i, f -> saveFilament(f.copy(id = 0), position = i) }
        }
        settings.markSeeded()
    }

    suspend fun savePrinter(printer: Printer, position: Int? = null): Long {
        val body = json.encodeToString(Printer.serializer(), printer.copy(id = 0))
        return if (printer.id == 0L) {
            printerDao.insert(PrinterEntity(name = printer.displayName, json = body, position = position ?: printerDao.getAll().size))
        } else {
            val existing = printerDao.getAll().firstOrNull { it.id == printer.id }
            printerDao.update(PrinterEntity(id = printer.id, name = printer.displayName, json = body, position = existing?.position ?: 0))
            printer.id
        }
    }

    suspend fun saveFilament(filament: Filament, position: Int? = null): Long {
        val body = json.encodeToString(Filament.serializer(), filament.copy(id = 0))
        return if (filament.id == 0L) {
            filamentDao.insert(FilamentEntity(name = filament.displayName, json = body, position = position ?: filamentDao.getAll().size))
        } else {
            val existing = filamentDao.getAll().firstOrNull { it.id == filament.id }
            filamentDao.update(FilamentEntity(id = filament.id, name = filament.displayName, json = body, position = existing?.position ?: 0))
            filament.id
        }
    }

    suspend fun deletePrinter(id: Long) = printerDao.delete(id)

    suspend fun deleteFilament(id: Long) = filamentDao.delete(id)

    suspend fun allPrinters(): List<Printer> = printerDao.getAll().mapNotNull { it.toPrinter() }

    suspend fun allFilaments(): List<Filament> = filamentDao.getAll().mapNotNull { it.toFilament() }

    /** Décrémente le stock d'un filament (si le suivi du stock est activé). */
    suspend fun consumeStock(usage: Map<Long, Double>) {
        allFilaments().forEach { f ->
            val used = usage[f.id] ?: return@forEach
            val stock = f.stockRemainingG ?: return@forEach
            saveFilament(f.copy(stockRemainingG = (stock - used).coerceAtLeast(0.0)))
        }
    }

    suspend fun replaceAll(printers: List<Printer>, filaments: List<Filament>) {
        printerDao.clear()
        filamentDao.clear()
        printers.forEachIndexed { i, p ->
            val body = json.encodeToString(Printer.serializer(), p.copy(id = 0))
            printerDao.insert(PrinterEntity(id = p.id, name = p.displayName, json = body, position = i))
        }
        filaments.forEachIndexed { i, f ->
            val body = json.encodeToString(Filament.serializer(), f.copy(id = 0))
            filamentDao.insert(FilamentEntity(id = f.id, name = f.displayName, json = body, position = i))
        }
    }
}
