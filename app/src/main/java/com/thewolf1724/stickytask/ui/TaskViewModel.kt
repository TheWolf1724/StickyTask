// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thewolf1724.stickytask.avisos.GestorAvisos
import com.thewolf1724.stickytask.avisos.Motivo
import com.thewolf1724.stickytask.avisos.Notificaciones
import com.thewolf1724.stickytask.avisos.repartirAvisos
import com.thewolf1724.stickytask.datos.CopiaJson
import com.thewolf1724.stickytask.datos.CopiaRechazada
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.TaskDatabase
import java.io.FileNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FilterType(val description: String) {
    ALL("Todas"),
    PENDING("Sin atrasar"),
    OVERDUE("Atrasadas"),
}

fun filtrar(tareas: List<Task>, conHechas: Boolean, filtro: FilterType, ahora: Long): List<Task> = tareas.filter {
    (conHechas || !it.done) && when (filtro) {
        FilterType.ALL -> true
        FilterType.PENDING -> it.dueDate >= ahora
        FilterType.OVERDUE -> it.dueDate < ahora
    }
}

class TaskViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = TaskDatabase.dao(application)
    private val contexto: Context get() = getApplication()

    private val _conHechas = MutableStateFlow(false)
    val conHechas = _conHechas.asStateFlow()

    private val _filtro = MutableStateFlow(FilterType.ALL)
    val filtro = _filtro.asStateFlow()

    /** Hora actual: se renueva al volver a la aplicación y al empezar cada minuto. */
    val ahora: StateFlow<Long> = flow {
        while (true) {
            val instante = System.currentTimeMillis()
            emit(instante)
            delay(60_000 - instante % 60_000 + 50)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), System.currentTimeMillis())

    /** Si falla la lectura se conserva lo que hubiera en pantalla y se vuelve a intentar. */
    private val todas = dao.observarTodas().retryWhen { e, intento ->
        if (e !is Exception) return@retryWhen false
        Log.e(REGISTRO, "No se pueden leer las tareas", e)
        if (intento == 0L) Avisador.mostrar(contexto, "No se pueden leer las tareas")
        delay(5_000)
        true
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    val tareas: StateFlow<List<Task>> = combine(todas, _conHechas, _filtro, ahora, ::filtrar)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val aplazadas = MarcasLocales(application).observarPospuestas()

    /** Hasta cuándo está pospuesto el aviso de cada tarea que aún no ha vuelto a avisar. */
    val pospuestas: StateFlow<Map<Long, Long>> = combine(aplazadas, ahora) { lista, instante ->
        lista.filterValues { !it.avisada && it.hasta > instante }.mapValues { it.value.hasta }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Tareas cuyo aviso ha salido, pero que no caben entre las notificaciones a la vista. */
    val enResumen: StateFlow<Set<Long>> = combine(todas, ahora, aplazadas) { lista, instante, pospuestas ->
        repartirAvisos(lista.filterNot { it.done }, instante, pospuestas).enResumen.mapTo(HashSet()) { it.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun mostrarHechas(valor: Boolean) {
        _conHechas.value = valor
    }

    fun filtrarPor(tipo: FilterType) {
        _filtro.value = tipo
    }

    private val _avisosActivos = MutableStateFlow(Notificaciones.activas(application))

    /** false si Android tiene bloqueadas las notificaciones de las tareas. */
    val avisosActivos = _avisosActivos.asStateFlow()

    private val _alarmasExactas: MutableStateFlow<Boolean> = MutableStateFlow(Permisos.alarmasExactas(application))

    /** false si Android 12 puede retrasar los avisos por falta del permiso. */
    val alarmasExactas: StateFlow<Boolean> = _alarmasExactas.asStateFlow()

    /** Las notificaciones a la vista se vuelven a publicar para que sus botones cambien. */
    fun pedirDesbloqueo(valor: Boolean) {
        MarcasLocales(contexto).pedirDesbloqueo = valor
        revisarAvisos()
    }

    fun revisarAvisos() {
        _avisosActivos.value = Notificaciones.activas(contexto)
        _alarmasExactas.value = Permisos.alarmasExactas(contexto)
        trabajar("No se han podido revisar los avisos") {
            GestorAvisos.revisarTodas(contexto, Motivo.APERTURA)
            null
        }
    }

    private val _guardada = MutableStateFlow<Long?>(null)

    /** Sesión del último formulario que ha quedado guardado: es la señal para cerrarlo. */
    val guardada = _guardada.asStateFlow()

    // Solo se usa en el hilo principal: evita que una doble pulsación guarde dos veces.
    private var guardando: Long? = null

    private fun guardar(sesion: Long, accion: suspend () -> String) {
        if (guardando == sesion || _guardada.value == sesion) return
        guardando = sesion
        trabajar("No se ha podido guardar la tarea", alTerminar = { guardando = null }, accion = accion)
    }

    fun crear(sesion: Long, titulo: String, descripcion: String, vencimiento: Long, preaviso: Long) = guardar(sesion) {
        val nueva = Task(title = titulo, description = descripcion, dueDate = vencimiento, notifyBefore = preaviso)
        val id = dao.insertarSiEsUnica(nueva) ?: return@guardar YA_EXISTE
        _guardada.value = sesion
        conAviso(listOf(id), "Tarea añadida")
    }

    fun editar(
        sesion: Long,
        id: Long,
        titulo: String,
        descripcion: String,
        vencimiento: Long,
        preaviso: Long,
    ) = guardar(sesion) {
        val actual = dao.porId(id) ?: return@guardar "Esta tarea ya no existe"
        val cambiada = actual.copy(
            title = titulo,
            description = descripcion,
            dueDate = vencimiento,
            notifyBefore = preaviso,
        )
        if (!dao.actualizarSiEsUnica(cambiada)) return@guardar YA_EXISTE
        _guardada.value = sesion
        conAviso(listOf(id), "Tarea actualizada")
    }

    fun marcar(tarea: Task) = trabajar("No se ha podido cambiar la tarea") {
        dao.marcar(tarea.id, !tarea.done)
        conAviso(listOf(tarea.id), if (tarea.done) "Tarea deshecha" else "Tarea hecha")
    }

    fun borrar(id: Long) = trabajar("No se ha podido eliminar la tarea") {
        dao.borrar(id)
        conAviso(listOf(id), "Tarea eliminada")
    }

    /** Con el cambio ya guardado, pone al día los avisos; si eso falla, lo dice sin dar por perdido el cambio. */
    private suspend fun conAviso(ids: List<Long>, hecho: String): String = try {
        GestorAvisos.revisarVarias(contexto, ids, Motivo.GUARDADA)
        hecho
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(REGISTRO, "No se pudo poner al día el aviso", e)
        "$hecho, pero su aviso no se ha podido poner al día"
    }

    fun exportar(destino: Uri) = trabajar("Error al exportar") {
        val tareas = dao.todas()
        val json = CopiaJson.escribir(tareas).toByteArray()
        // "wt" vacía el fichero antes de escribir; con "w" podrían quedar restos de una copia más larga.
        val salida = contexto.contentResolver.openOutputStream(destino, "wt") ?: throw FileNotFoundException()
        salida.use { it.write(json) }
        CopiaJson.impedimento(tareas, json.size)?.let { "Exportado, pero no se podrá importar: $it" }
            ?: "Exportación completada"
    }

    fun importar(origen: Uri) = trabajar("Error al importar") {
        val entrada = contexto.contentResolver.openInputStream(origen) ?: throw FileNotFoundException()
        val leidas = try {
            entrada.use(CopiaJson::leer)
        } catch (e: CopiaRechazada) {
            return@trabajar "No se ha importado nada: ${e.causa}"
        }
        val ids = dao.insertarNuevas(leidas)
        val repetidas = leidas.size - ids.size
        conAviso(
            ids,
            if (repetidas == 0) "Importación completada"
            else "Importación completada, $repetidas/${leidas.size} tareas repetidas",
        )
    }

    /**
     * Ejecuta [accion] fuera del hilo principal y enseña el mensaje que devuelva, o [error] si falla.
     * Una vez empezada llega hasta el final aunque se cierre la pantalla: si no, podría quedar guardada
     * la tarea y sin programar su aviso.
     */
    private fun trabajar(error: String, alTerminar: () -> Unit = {}, accion: suspend () -> String?) {
        viewModelScope.launch {
            val mensaje = try {
                withContext(Dispatchers.IO + NonCancellable) { accion() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(REGISTRO, error, e)
                error
            } finally {
                alTerminar()
            }
            mensaje?.let { Avisador.mostrar(contexto, it) }
        }
    }

    private companion object {
        const val REGISTRO = "TaskViewModel"
        const val YA_EXISTE = "Ya existe una tarea idéntica"
    }
}
