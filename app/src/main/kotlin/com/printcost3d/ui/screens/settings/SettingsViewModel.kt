package com.printcost3d.ui.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.printcost3d.data.AppSettings
import com.printcost3d.data.BackupManager
import com.printcost3d.data.ProjectRepository
import com.printcost3d.data.SettingsRepository
import com.printcost3d.export.Exporter
import com.printcost3d.export.SharePayload
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SettingsEvent {
    data class Message(val text: String) : SettingsEvent
    data class Share(val payload: SharePayload) : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SettingsRepository,
    private val backup: BackupManager,
    private val projects: ProjectRepository,
    private val exporter: Exporter
) : ViewModel() {
    val settings: StateFlow<AppSettings?> = repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<SettingsEvent> = _events

    fun update(transform: (AppSettings) -> AppSettings) = viewModelScope.launch { repository.update(transform) }

    fun reset() = viewModelScope.launch {
        repository.update { AppSettings(lastPrinterId = it.lastPrinterId, lastFilamentId = it.lastFilamentId, company = it.company, quoteCounter = it.quoteCounter) }
        _events.emit(SettingsEvent.Message("Réglages réinitialisés."))
    }

    fun exportBackup(uri: Uri) = viewModelScope.launch {
        try {
            val json = backup.export()
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray()) } ?: error("Écriture impossible")
            }
            _events.emit(SettingsEvent.Message("Sauvegarde enregistrée."))
        } catch (e: Exception) {
            _events.emit(SettingsEvent.Message("Échec de la sauvegarde : ${e.message}"))
        }
    }

    fun restoreBackup(uri: Uri) = viewModelScope.launch {
        try {
            val raw = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("Lecture impossible")
            }
            backup.restore(raw)
            _events.emit(SettingsEvent.Message("Données restaurées."))
        } catch (e: Exception) {
            _events.emit(SettingsEvent.Message("Restauration impossible : ${e.message}"))
        }
    }

    fun exportCsv() = viewModelScope.launch {
        val s = repository.current()
        _events.emit(SettingsEvent.Share(exporter.historyCsvFile(projects.allSummaries(), s.currencyCode)))
    }

    fun setLogo(uri: Uri?) = viewModelScope.launch {
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        repository.update { it.copy(company = it.company.copy(logoUri = uri?.toString())) }
    }
}
