// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thewolf1724.stickytask.atajos.Borrador
import com.thewolf1724.stickytask.atajos.aplicarComponente
import com.thewolf1724.stickytask.avisos.GestorAvisos
import com.thewolf1724.stickytask.avisos.Motivo
import com.thewolf1724.stickytask.avisos.Notificaciones
import com.thewolf1724.stickytask.avisos.repartirAvisos
import com.thewolf1724.stickytask.datos.Completado
import com.thewolf1724.stickytask.datos.CopiaAutomatica
import com.thewolf1724.stickytask.datos.CopiaJson
import com.thewolf1724.stickytask.datos.CopiaRechazada
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.TaskDatabase
import java.io.FileNotFoundException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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

    private val marcas = MarcasLocales(application)

    private val _funciones = MutableStateFlow(marcas.activas())

    /** Lo que está encendido en el menú. */
    val funciones = _funciones.asStateFlow()

    private val _estadoCopia = MutableStateFlow(textoCopia())

    /** Cómo ha ido la copia automática, para enseñarlo en el menú. */
    val estadoCopia = _estadoCopia.asStateFlow()

    private val _borrador = MutableStateFlow<Borrador?>(null)

    /** Tarea nueva pedida desde fuera (Compartir, ajustes rápidos o widget), aún sin atender. */
    val borrador = _borrador.asStateFlow()

    fun pedirNueva(borrador: Borrador) {
        _borrador.value = borrador
    }

    fun borradorAtendido() {
        _borrador.value = null
    }

    fun cambiarFuncion(funcion: Funcion, activa: Boolean) {
        marcas.cambiar(funcion, activa)
        _funciones.value = marcas.activas()
        aplicarComponente(contexto, funcion, activa)
        when (funcion) {
            // Para que el widget se entere.
            Funcion.WIDGET -> revisarAvisos()
            Funcion.COPIA -> if (activa) copiarAhora()
            else -> Unit
        }
    }

    /** La carpeta elegida para la copia automática: se guarda el permiso y se hace la primera. */
    fun elegirCarpeta(carpeta: Uri) {
        val permisos = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val resolver = contexto.contentResolver
        try {
            resolver.takePersistableUriPermission(carpeta, permisos)
        } catch (e: SecurityException) {
            Log.e(REGISTRO, "No se puede conservar el permiso de la carpeta", e)
            Avisador.mostrar(contexto, "No se puede usar esa carpeta")
            return
        }
        val anterior = marcas.carpetaCopia
        if (anterior != null && anterior != carpeta.toString()) {
            try {
                resolver.releasePersistableUriPermission(Uri.parse(anterior), permisos)
            } catch (e: SecurityException) {
                Log.w(REGISTRO, "El permiso de la carpeta anterior ya no existía", e)
            }
        }
        marcas.carpetaCopia = carpeta.toString()
        cambiarFuncion(Funcion.COPIA, true)
    }

    private fun copiarAhora() = trabajar("La copia automática ha fallado") {
        // Sin tareas no se escribe nada, así que tampoco se anuncia.
        if (dao.todas().isEmpty()) return@trabajar null
        val bien = CopiaAutomatica.tras(contexto)
        _estadoCopia.value = textoCopia()
        if (bien) "Copia guardada" else "La copia automática ha fallado"
    }

    private fun textoCopia(): String {
        val instante = marcas.ultimaCopia
        val cuando = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(instante))
        return when {
            marcas.carpetaCopia == null -> "Sin carpeta elegida"
            instante == 0L -> "Aún no se ha guardado ninguna copia"
            marcas.ultimaCopiaFallo -> "La última copia ha fallado ($cuando). Prueba a elegir otra vez la carpeta."
            else -> "Última copia: $cuando"
        }
    }

    private val aplazadas = marcas.observarPospuestas()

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

    fun revisarAvisos() {
        _avisosActivos.value = Notificaciones.activas(contexto)
        _estadoCopia.value = textoCopia()
        _alarmasExactas.value = Permisos.alarmasExactas(contexto)
        // La que falló se reintenta al volver a la aplicación.
        if (marcas.ultimaCopiaFallo && marcas.activa(Funcion.COPIA)) copiarAhora()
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

    fun crear(
        sesion: Long,
        titulo: String,
        descripcion: String,
        vencimiento: Long,
        preaviso: Long,
        repeticion: Int = 0,
    ) = guardar(sesion) {
        val nueva = Task(
            title = titulo,
            description = descripcion,
            dueDate = vencimiento,
            notifyBefore = preaviso,
            repeticion = repeticion,
            ancla = if (repeticion == 0) 0 else vencimiento,
        )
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
        repeticion: Int = 0,
        vencimientoInicial: Long? = null,
    ) = guardar(sesion) {
        val actual = dao.porId(id) ?: return@guardar "Esta tarea ya no existe"
        // Si no se ha tocado la fecha, vale la de ahora: desde la notificación puede haber avanzado.
        val vence = if (vencimiento == vencimientoInicial) actual.dueDate else vencimiento
        val cambiada = actual.copy(
            title = titulo,
            description = descripcion,
            dueDate = vence,
            notifyBefore = preaviso,
            repeticion = repeticion,
            // Si no cambian ni la fecha ni la repetición, se sigue contando desde donde se empezó.
            ancla = when {
                repeticion == 0 -> 0
                repeticion == actual.repeticion && vence == actual.dueDate && actual.ancla != 0L -> actual.ancla
                else -> vence
            },
        )
        if (!dao.actualizarSiEsUnica(cambiada)) return@guardar YA_EXISTE
        _guardada.value = sesion
        conAviso(listOf(id), "Tarea actualizada")
    }

    // Solo se usa en el hilo principal.
    private val ultimaHecha = mutableMapOf<Long, Long>()

    fun marcar(tarea: Task) {
        // Una repetitiva sigue en la lista con otra fecha: un segundo toque seguido se saltaría una.
        if (!tarea.done && tarea.repeticion != 0) {
            val ahora = SystemClock.elapsedRealtime()
            val anterior = ultimaHecha.put(tarea.id, ahora)
            if (anterior != null && ahora - anterior < DOBLE_TOQUE) return
        }
        cambiarHecha(tarea)
    }

    private fun cambiarHecha(tarea: Task) = trabajar("No se ha podido cambiar la tarea") {
        if (tarea.done) {
            dao.marcar(tarea.id, false)
            return@trabajar conAviso(listOf(tarea.id), "Tarea deshecha")
        }
        val repetir = marcas.activa(Funcion.REPETIR)
        when (val hecho = dao.completar(tarea.id, tarea.dueDate, repetir, System.currentTimeMillis())) {
            Completado.Nada -> null
            Completado.Hecha -> conAviso(listOf(tarea.id), "Tarea hecha")
            is Completado.Repetida -> {
                val proxima = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(hecho.vence))
                conAviso(listOf(tarea.id), "Hecha. Próxima: $proxima")
            }
        }
    }

    fun borrar(id: Long) = trabajar("No se ha podido eliminar la tarea") {
        dao.borrar(id)
        conAviso(listOf(id), "Tarea eliminada")
    }

    /** Con el cambio ya guardado, pone al día los avisos; si eso falla, lo dice sin dar por perdido el cambio. */
    private suspend fun conAviso(ids: List<Long>, hecho: String): String {
        val mensaje = try {
            GestorAvisos.revisarVarias(contexto, ids, Motivo.GUARDADA)
            hecho
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(REGISTRO, "No se pudo poner al día el aviso", e)
            "$hecho, pero su aviso no se ha podido poner al día"
        }
        val copiada = CopiaAutomatica.tras(contexto)
        _estadoCopia.value = textoCopia()
        return if (copiada) mensaje else "$mensaje. La copia automática ha fallado"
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
        const val DOBLE_TOQUE = 1_500L
        const val YA_EXISTE = "Ya existe una tarea idéntica"
    }
}
