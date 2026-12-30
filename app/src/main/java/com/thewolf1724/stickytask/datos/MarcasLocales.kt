// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** El aviso no vuelve hasta [hasta]; [avisada] cuando ya ha vuelto. Nunca se espera más de [tope]. */
data class Pospuesta(val hasta: Long, val avisada: Boolean = false, val tope: Long = UNA_HORA)

private const val UNA_HORA = 60 * 60 * 1000L

/** [hasta] va en tiempo desde el arranque. */
data class PorConfirmar(val id: Long, val hasta: Long) {
    /** El reloj vuelve a cero al reiniciar: lo que quede más lejos que [plazo] es de antes. */
    fun vigente(ahora: Long, plazo: Long): Boolean = ahora < hasta && hasta - ahora <= plazo
}

/**
 * Datos que solo valen para este móvil. Van en un fichero aparte, excluido de la copia de seguridad
 * (backup_rules.xml y data_extraction_rules.xml): en un móvil nuevo hay que volver a dar los permisos.
 */
class MarcasLocales(context: Context) {

    private val valores = context.applicationContext.getSharedPreferences(FICHERO, Context.MODE_PRIVATE)

    var guiaVista: Boolean
        get() = valores.getBoolean("guia_vista", false)
        set(valor) = valores.edit { putBoolean("guia_vista", valor) }

    fun activa(funcion: Funcion): Boolean = valores.getBoolean(funcion.clave, funcion.deFabrica)

    fun cambiar(funcion: Funcion, activa: Boolean) = valores.edit { putBoolean(funcion.clave, activa) }

    fun activas(): Set<Funcion> = Funcion.entries.filterTo(mutableSetOf(), ::activa)

    /** Carpeta de la copia automática, como la devuelve el selector de Android. */
    var carpetaCopia: String?
        get() = valores.getString("copia_carpeta", null)
        set(valor) = valores.edit {
            putString("copia_carpeta", valor)
            remove("copia_instante")
            remove("copia_fallo")
        }

    val ultimaCopia: Long get() = valores.getLong("copia_instante", 0)
    val ultimaCopiaFallo: Boolean get() = valores.getBoolean("copia_fallo", false)

    fun anotarCopia(instante: Long, fallo: Boolean) = valores.edit {
        putLong("copia_instante", instante)
        putBoolean("copia_fallo", fallo)
    }

    /** La tarea cuyo «Hecha» del widget está por confirmar; null si no hay ninguna. */
    var porConfirmar: PorConfirmar?
        get() {
            val id = valores.getLong("widget_id", 0)
            return if (id == 0L) null else PorConfirmar(id, valores.getLong("widget_hasta", 0))
        }
        set(valor) = valores.edit(commit = true) {
            putLong("widget_id", valor?.id ?: 0)
            putLong("widget_hasta", valor?.hasta ?: 0)
        }

    /** Buscar actualizaciones al abrir la aplicación. */
    var buscarSolo: Boolean
        get() = valores.getBoolean("buscar_solo", true)
        set(valor) = valores.edit { putBoolean("buscar_solo", valor) }

    val ultimaBusqueda: Long get() = valores.getLong("ultima_busqueda", 0)
    val ultimaBusquedaFallo: Boolean get() = valores.getBoolean("ultima_busqueda_fallo", false)

    fun anotarBusqueda(instante: Long, fallo: Boolean) = valores.edit {
        putLong("ultima_busqueda", instante)
        putBoolean("ultima_busqueda_fallo", fallo)
    }

    /** Búsquedas seguidas sin acceso a las publicaciones: token rechazado o repositorio no encontrado. */
    var fallosDeAcceso: Int
        get() = valores.getInt("fallos_de_acceso", 0)
        set(valor) = valores.edit { putInt("fallos_de_acceso", valor) }

    val versionOmitida: String? get() = valores.getString("version_omitida", null)
    val omitidaDesde: Long get() = valores.getLong("omitida_desde", 0)

    fun omitir(version: String, instante: Long) = valores.edit {
        putString("version_omitida", version)
        putLong("omitida_desde", instante)
    }

    /** Sesión de instalación de la que se esperan respuestas; -1 si ninguna. */
    var sesionInstalacion: Int
        get() = valores.getInt("sesion_instalacion", -1)
        set(valor) = valores.edit { putInt("sesion_instalacion", valor) }

    /** Avisos pospuestos, por el id de su tarea. */
    fun pospuestas(): Map<Long, Pospuesta> = valores.all.mapNotNull { (clave, valor) ->
        val id = clave.removePrefix(POSPUESTA).takeIf { clave.startsWith(POSPUESTA) }?.toLongOrNull()
        // El signo distingue las que ya han vuelto a avisar.
        if (id == null || valor !is Long) {
            null
        } else {
            id to Pospuesta(abs(valor), avisada = valor < 0, tope = valores.getLong(TOPE + id, UNA_HORA))
        }
    }.toMap()

    /** Aplica [cambios], quitando las que vengan a null. Escribe en el momento: un aviso no se puede perder. */
    fun cambiarPospuestas(cambios: Map<Long, Pospuesta?>) {
        if (cambios.isEmpty()) return
        val editor = valores.edit()
        for ((id, nueva) in cambios) {
            if (nueva == null) {
                editor.remove(POSPUESTA + id).remove(TOPE + id)
            } else {
                editor.putLong(POSPUESTA + id, if (nueva.avisada) -nueva.hasta else nueva.hasta)
                    .putLong(TOPE + id, nueva.tope)
            }
        }
        if (!editor.commit()) throw IOException("No se ha podido guardar el aviso pospuesto")
    }

    fun observarPospuestas(): Flow<Map<Long, Pospuesta>> = callbackFlow {
        val alCambiar = SharedPreferences.OnSharedPreferenceChangeListener { _, clave ->
            if (clave == null || clave.startsWith(POSPUESTA)) trySend(pospuestas())
        }
        valores.registerOnSharedPreferenceChangeListener(alCambiar)
        send(pospuestas())
        awaitClose { valores.unregisterOnSharedPreferenceChangeListener(alCambiar) }
    }.conflate()

    private companion object {
        const val POSPUESTA = "pospuesta_"
        const val TOPE = "tope_"
        const val FICHERO = "estado_local"
    }
}
