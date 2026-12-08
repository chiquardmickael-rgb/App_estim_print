package com.printcost3d.importer

import android.net.Uri
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Fichier reçu via « Ouvrir avec » / « Partager », en attente de traitement par l'écran de calcul. */
@Singleton
class PendingImport @Inject constructor() {
    private val _uri = MutableStateFlow<Uri?>(null)
    val uri: StateFlow<Uri?> = _uri

    fun offer(uri: Uri) {
        _uri.value = uri
    }

    fun consume(): Uri? {
        val u = _uri.value
        _uri.value = null
        return u
    }
}
