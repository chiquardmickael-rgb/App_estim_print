package com.printcost3d.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val settingsKey = stringPreferencesKey("app_settings_json")
    private val seededKey = booleanPreferencesKey("library_seeded")

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        prefs[settingsKey]?.let { decode(it) } ?: AppSettings()
    }

    private fun decode(raw: String): AppSettings = try {
        json.decodeFromString(AppSettings.serializer(), raw)
    } catch (_: Exception) {
        AppSettings()
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = prefs[settingsKey]?.let { decode(it) } ?: AppSettings()
            prefs[settingsKey] = json.encodeToString(AppSettings.serializer(), transform(current))
        }
    }

    suspend fun replace(settings: AppSettings) = update { settings }

    suspend fun isSeeded(): Boolean = context.dataStore.data.first()[seededKey] == true

    suspend fun markSeeded() {
        context.dataStore.edit { it[seededKey] = true }
    }

    /** Renvoie le numéro de devis courant et incrémente le compteur. */
    suspend fun nextQuoteNumber(): Int {
        var number = 1
        update {
            number = it.quoteCounter
            it.copy(quoteCounter = it.quoteCounter + 1)
        }
        return number
    }
}
