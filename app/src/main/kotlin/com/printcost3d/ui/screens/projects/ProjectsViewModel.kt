package com.printcost3d.ui.screens.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.printcost3d.data.ProjectRepository
import com.printcost3d.data.ProjectSummary
import com.printcost3d.data.SettingsRepository
import com.printcost3d.export.Exporter
import com.printcost3d.export.SharePayload
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProjectsViewModel @Inject constructor(
    private val repository: ProjectRepository,
    private val settings: SettingsRepository,
    private val exporter: Exporter
) : ViewModel() {
    val query = MutableStateFlow("")

    val projects: StateFlow<List<ProjectSummary>?> = query.flatMapLatest { repository.search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _share = MutableSharedFlow<SharePayload>(extraBufferCapacity = 2)
    val share: SharedFlow<SharePayload> = _share

    fun setQuery(q: String) {
        query.value = q
    }

    fun delete(id: Long) = viewModelScope.launch { repository.delete(id) }

    fun duplicate(id: Long, suffix: String) = viewModelScope.launch { repository.duplicate(id, suffix) }

    fun exportCsv() = viewModelScope.launch {
        val items = repository.allSummaries()
        val currency = settings.current().currencyCode
        _share.emit(exporter.historyCsvFile(items, currency))
    }
}
