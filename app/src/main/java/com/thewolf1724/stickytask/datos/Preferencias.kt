// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import android.content.Context
import android.content.res.Configuration
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

enum class ThemePreference(val label: String, val value: Int) {
    SYSTEM("Sistema", -1),
    LIGHT("Claro", 1),
    DARK("Oscuro", 2);

    fun esOscuro(context: Context): Boolean = when (this) {
        LIGHT -> false
        DARK -> true
        SYSTEM -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
    }
}

private val Context.almacen: DataStore<Preferences> by preferencesDataStore(
    name = "theme_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

object Preferencias {
    private val TEMA = intPreferencesKey("theme_option")

    private fun leer(context: Context): Flow<Preferences> =
        context.applicationContext.almacen.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    fun tema(context: Context): Flow<ThemePreference> = leer(context).map { valores ->
        ThemePreference.entries.find { it.value == valores[TEMA] } ?: ThemePreference.SYSTEM
    }

    suspend fun guardarTema(context: Context, tema: ThemePreference) {
        context.applicationContext.almacen.edit { it[TEMA] = tema.value }
    }
}
