package com.printcost3d.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.printcost3d.core.model.Filament
import com.printcost3d.core.model.Printer
import com.printcost3d.data.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class LibraryViewModel @Inject constructor(private val repository: LibraryRepository) : ViewModel() {
    val printers: StateFlow<List<Printer>> = repository.printers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val filaments: StateFlow<List<Filament>> = repository.filaments.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { repository.seedIfNeeded() }
    }

    fun savePrinter(p: Printer) = viewModelScope.launch { repository.savePrinter(p) }
    fun deletePrinter(id: Long) = viewModelScope.launch { repository.deletePrinter(id) }
    fun saveFilament(f: Filament) = viewModelScope.launch { repository.saveFilament(f) }
    fun deleteFilament(id: Long) = viewModelScope.launch { repository.deleteFilament(id) }
}
