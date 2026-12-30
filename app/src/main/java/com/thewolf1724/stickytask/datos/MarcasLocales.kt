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

/**
 * Lo necesario para deshacer una «Hecha» de una repetitiva: vencía en [antes], contando desde [ancla], y pasó a
 * vencer en [despues] en el momento [instante].
 */
data class Deshacible(val antes: Long, val ancla: Long, val despues: Long, val instante: Long) {
    fun vigente(ahora: Long): Boolean = ahora - instante < PLAZO

    private companion object {
        const val PLAZO = 24 * 60 * 60 * 1000L
    }
}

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

    /** La base estaba dañada y el usuario aún no lo ha visto. */
    var baseDanada: Boolean
        get() = valores.getBoolean("base_danada", false)
        set(valor) = valores.edit(commit = true) { putBoolean("base_danada", valor) }

    /** Tras perder la base, la próxima copia aparta la que haya en vez de sustituirla. */
    var copiaAparte: Boolean
        get() = valores.getBoolean("copia_aparte", false)
        set(valor) = valores.edit(commit = true) { putBoolean("copia_aparte", valor) }

    /** Lo que dice su interruptor, con o sin modo sencillo. */
    fun encendida(funcion: Funcion): Boolean = valores.getBoolean(funcion.clave, funcion.deFabrica)

    fun activa(funcion: Funcion): Boolean = encendida(funcion) && !(funcion.avanzada && sencillo)

    /** Oculta las funciones avanzadas sin tocar sus interruptores. */
    var sencillo: Boolean
        get() = valores.getBoolean("sencillo", false)
        set(valor) = valores.edit { putBoolean("sencillo", valor) }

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

    /** La última «Hecha» de cada tarea repetitiva, por su id. */
    fun deshacibles(): Map<Long, Deshacible> = valores.all.mapNotNull { (clave, valor) ->
        val id = clave.removePrefix(DESHACER).takeIf { clave.startsWith(DESHACER) }?.toLongOrNull()
        val partes = (valor as? String)?.split(',')?.mapNotNull { it.toLongOrNull() }
        if (id == null || partes?.size != 4) null else id to Deshacible(partes[0], partes[1], partes[2], partes[3])
    }.toMap()

    /** Con null se olvida. Al anotar se limpian las que ya han caducado. */
    fun anotarDeshacer(id: Long, nueva: Deshacible?, ahora: Long = System.currentTimeMillis()) = valores.edit {
        deshacibles().filterValues { !it.vigente(ahora) }.keys.forEach { remove(DESHACER + it) }
        if (nueva == null) {
            remove(DESHACER + id)
        } else {
            putString(DESHACER + id, "${nueva.antes},${nueva.ancla},${nueva.despues},${nueva.instante}")
        }
    }

    fun observarDeshacibles(): Flow<Map<Long, Deshacible>> = callbackFlow {
        val alCambiar = SharedPreferences.OnSharedPreferenceChangeListener { _, clave ->
            if (clave == null || clave.startsWith(DESHACER)) trySend(deshacibles())
        }
        valores.registerOnSharedPreferenceChangeListener(alCambiar)
        send(deshacibles())
        awaitClose { valores.unregisterOnSharedPreferenceChangeListener(alCambiar) }
    }.conflate()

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
        const val DESHACER = "deshacer_"
        const val FICHERO = "estado_local"
    }
}
