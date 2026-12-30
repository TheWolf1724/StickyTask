// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import kotlinx.coroutines.flow.onEach
import java.io.IOException
import android.database.sqlite.SQLiteFullException
import com.thewolf1724.stickytask.datos.Registro
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thewolf1724.stickytask.atajos.Borrador
import com.thewolf1724.stickytask.atajos.aplicarComponente
import com.thewolf1724.stickytask.avisos.GestorAvisos
import com.thewolf1724.stickytask.avisos.Motivo
import com.thewolf1724.stickytask.avisos.Notificaciones
import com.thewolf1724.stickytask.avisos.repartirAvisos
import com.thewolf1724.stickytask.datos.Categoria
import com.thewolf1724.stickytask.datos.Completado
import com.thewolf1724.stickytask.datos.CopiaAutomatica
import com.thewolf1724.stickytask.datos.CopiaJson
import com.thewolf1724.stickytask.datos.CopiaRechazada
import com.thewolf1724.stickytask.datos.Deshacible
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.Limites
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Repeticion
import com.thewolf1724.stickytask.datos.SIN_FECHA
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

/** [categoria] 0 es cualquiera; [texto] se busca en el título y la descripción, sin distinguir acentos. */
fun filtrar(
    tareas: List<Task>,
    conHechas: Boolean,
    filtro: FilterType,
    ahora: Long,
    categoria: Long = 0,
    texto: String = "",
): List<Task> {
    val buscado = llano(texto.trim())
    return tareas.filter {
        (conHechas || !it.done) &&
            (categoria == 0L || it.categoria == categoria) &&
            (buscado.isEmpty() || buscado in llano(it.title) || buscado in llano(it.description.orEmpty())) &&
            when (filtro) {
                FilterType.ALL -> true
                FilterType.PENDING -> it.dueDate >= ahora
                FilterType.OVERDUE -> it.dueDate < ahora
            }
    }
}

/** Lo que se acaba de mandar a la papelera y todavía se puede deshacer. */
class Eliminada(val id: Long, val instante: Long)

class RecienHecha(val id: Long)

/** Lo que el usuario puede hacer algo por arreglar; null si la causa no le dice nada. */
internal fun causaDe(e: Throwable): String? = when {
    e is SQLiteFullException || e is IOException && e.message.orEmpty().contains("ENOSPC") ->
        "No queda espacio en el móvil"
    e is SecurityException -> "Android no ha dado permiso"
    e is FileNotFoundException -> "No se encuentra el fichero"
    else -> null
}

/** El historial que se está enseñando. */
class HistorialDe(val titulo: String, val veces: List<Long>)

/** Lo del formulario que no tienen todas las tareas. */
data class Extra(
    val categoria: Long = 0,
    val sinFecha: Boolean = false,
    val fija: Boolean = false,
    val cada: Int = 1,
    val diasSemana: Int = 0,
) {
    /** El vencimiento que se guarda: en una semanal con días, el primero de ellos desde el elegido. */
    fun vence(elegido: Long, repeticion: Int): Long = when {
        sinFecha -> SIN_FECHA
        repeticion != Repeticion.SEMANAL.valor || diasSemana == 0 -> elegido
        else -> Repeticion.SEMANAL.siguiente(elegido, elegido - 1, dias = diasSemana)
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

    private val marcas = MarcasLocales(application)

    private val _baseDanada = MutableStateFlow(false)
    val baseDanada = _baseDanada.asStateFlow()

    private val _lecturaFallida = MutableStateFlow(false)

    /** true mientras las tareas no se puedan leer. */
    val lecturaFallida = _lecturaFallida.asStateFlow()

    private val _cargada = MutableStateFlow(false)

    /** false hasta la primera lectura: antes no se puede decir que no haya nada. */
    val cargada = _cargada.asStateFlow()

    /** Si falla la lectura se conserva lo que hubiera en pantalla y se vuelve a intentar. */
    private val todas = dao.observarTodas().onEach {
        _lecturaFallida.value = false
        _baseDanada.value = marcas.baseDanada
    }.retryWhen { e, intento ->
        if (e !is Exception) return@retryWhen false
        Registro.error("No se pueden leer las tareas", e)
        _lecturaFallida.value = true
        _cargada.value = true
        _baseDanada.value = marcas.baseDanada
        if (intento == 0L) Avisador.mostrar(contexto, "No se pueden leer las tareas")
        delay(5_000)
        true
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private val _categoriaFiltrada = MutableStateFlow(0L)
    val categoriaFiltrada = _categoriaFiltrada.asStateFlow()

    /** null con el buscador cerrado. */
    private val _busqueda = MutableStateFlow<String?>(null)
    val busqueda = _busqueda.asStateFlow()

    val categorias: StateFlow<List<Categoria>> = dao.observarCategorias()
        .retryWhen { e, _ -> reintentar("No se pueden leer las categorías", e) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val papelera: StateFlow<List<Task>> = dao.observarPapelera()
        .retryWhen { e, _ -> reintentar("No se puede leer la papelera", e) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private suspend fun reintentar(que: String, e: Throwable): Boolean {
        if (e !is Exception) return false
        Registro.error(que, e)
        delay(5_000)
        return true
    }

    private val visibles = combine(todas, _conHechas, _filtro, ahora, ::filtrar)

    val tareas: StateFlow<List<Task>> =
        combine(visibles, ahora, _categoriaFiltrada, _busqueda) { lista, instante, categoria, texto ->
            filtrar(lista, true, FilterType.ALL, instante, categoria, texto.orEmpty())
        }.onEach { _cargada.value = true }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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
            Funcion.WIDGET, Funcion.WIDGET_HECHA -> revisarAvisos()
            // Lo que no se ve no puede seguir filtrando.
            Funcion.CATEGORIAS -> _categoriaFiltrada.value = 0
            Funcion.BUSCADOR -> _busqueda.value = null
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
            Registro.error("No se puede conservar el permiso de la carpeta", e)
            Avisador.mostrar(contexto, "No se puede usar esa carpeta")
            return
        }
        val anterior = marcas.carpetaCopia
        if (anterior != null && anterior != carpeta.toString()) {
            try {
                resolver.releasePersistableUriPermission(Uri.parse(anterior), permisos)
            } catch (e: SecurityException) {
                Registro.error("El permiso de la carpeta anterior ya no existía", e)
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

    private val anotadas = marcas.observarDeshacibles()

    /** Las «Hecha» de repetitivas que todavía se pueden deshacer. */
    val deshacibles: StateFlow<Map<Long, Deshacible>> = combine(anotadas, ahora) { lista, instante ->
        lista.filterValues { it.vigente(instante) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun deshacerHecha(id: Long) = trabajar("No se ha podido deshacer") {
        val ultima = marcas.deshacibles()[id] ?: return@trabajar null
        val hecho = dao.deshacerHecha(id, ultima.despues, ultima.antes, ultima.ancla, ultima.instante)
        marcas.anotarDeshacer(id, null)
        if (!hecho) return@trabajar "La tarea ha cambiado y ya no se puede deshacer"
        conAviso(listOf(id), "Tarea deshecha")
    }

    private val _sencillo = MutableStateFlow(marcas.sencillo)
    val sencillo = _sencillo.asStateFlow()

    fun cambiarSencillo(activo: Boolean) {
        marcas.sencillo = activo
        _sencillo.value = activo
        _funciones.value = marcas.activas()
        if (activo) {
            _categoriaFiltrada.value = 0
            _busqueda.value = null
        }
    }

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

    fun filtrarPorCategoria(id: Long) {
        _categoriaFiltrada.value = id
    }

    fun buscar(texto: String?) {
        _busqueda.value = texto
    }

    fun guardarCategoria(categoria: Categoria) = trabajar("No se ha podido guardar la categoría") {
        if (!dao.guardarCategoria(categoria)) return@trabajar "Ya hay una categoría con ese nombre o no caben más"
        copiar(null)
    }

    fun borrarCategoria(categoria: Categoria) = trabajar("No se ha podido borrar la categoría") {
        dao.borrarCategoria(categoria)
        if (_categoriaFiltrada.value == categoria.id) _categoriaFiltrada.value = 0
        copiar("Categoría borrada")
    }

    private val _historial = MutableStateFlow<HistorialDe?>(null)
    val historial = _historial.asStateFlow()

    fun verHistorial(tarea: Task) = trabajar("No se puede leer el historial") {
        _historial.value = HistorialDe(tarea.title, dao.historial(tarea.id).map { it.instante })
        null
    }

    fun cerrarHistorial() {
        _historial.value = null
    }

    private val _avisosActivos = MutableStateFlow(Notificaciones.activas(application))

    /** false si Android tiene bloqueadas las notificaciones de las tareas. */
    val avisosActivos = _avisosActivos.asStateFlow()

    private val _alarmasExactas: MutableStateFlow<Boolean> = MutableStateFlow(Permisos.alarmasExactas(application))

    /** false si Android 12 puede retrasar los avisos por falta del permiso. */
    val alarmasExactas: StateFlow<Boolean> = _alarmasExactas.asStateFlow()

    fun revisarAvisos() {
        trabajar("No se ha podido limpiar la papelera") {
            dao.purgar(System.currentTimeMillis() - CADUCIDAD_PAPELERA)
            null
        }
        _baseDanada.value = marcas.baseDanada
        // La base se abre con la primera consulta: se vuelve a mirar después.
        trabajar("No se puede abrir la base de datos") {
            dao.pendientes()
            _baseDanada.value = marcas.baseDanada
            null
        }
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
        extra: Extra = Extra(),
    ) = guardar(sesion) {
        val vence = extra.vence(vencimiento, repeticion)
        val repite = repeticion != 0 && !extra.sinFecha
        val nueva = Task(
            title = titulo,
            description = descripcion,
            dueDate = vence,
            notifyBefore = if (extra.sinFecha) 0 else preaviso,
            repeticion = if (repite) repeticion else 0,
            ancla = if (repite) vence else 0,
            categoria = extra.categoria,
            fija = extra.sinFecha && extra.fija,
            cada = if (repite) extra.cada else 1,
            diasSemana = if (repite && repeticion == Repeticion.SEMANAL.valor) extra.diasSemana else 0,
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
        extra: Extra = Extra(),
    ) = guardar(sesion) {
        val actual = dao.porId(id) ?: return@guardar "Esta tarea ya no existe"
        // Si no se ha tocado la fecha, vale la de ahora: desde la notificación puede haber avanzado.
        val elegida = if (vencimiento == vencimientoInicial && !actual.sinFecha) actual.dueDate else vencimiento
        val repite = repeticion != 0 && !extra.sinFecha
        val cada = if (repite) extra.cada else 1
        val dias = if (repite && repeticion == Repeticion.SEMANAL.valor) extra.diasSemana else 0
        val vence = extra.vence(elegida, repeticion)
        // Si no cambian ni la fecha ni la repetición, se sigue contando desde donde se empezó.
        val igual = repeticion == actual.repeticion && cada == actual.cada && dias == actual.diasSemana &&
            vence == actual.dueDate && actual.ancla != 0L
        val cambiada = actual.copy(
            title = titulo,
            description = descripcion,
            dueDate = vence,
            notifyBefore = if (extra.sinFecha) 0 else preaviso,
            repeticion = if (repite) repeticion else 0,
            ancla = if (!repite) 0 else if (igual) actual.ancla else vence,
            categoria = extra.categoria,
            fija = extra.sinFecha && extra.fija,
            cada = cada,
            diasSemana = dias,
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
        when (val hecho = GestorAvisos.completar(contexto, tarea.id, tarea.dueDate)) {
            Completado.Nada -> null
            Completado.Hecha -> {
                // El mensaje es el propio «Deshacer»; solo se avisa si algo ha fallado.
                val ofrecer = marcas.activa(Funcion.DESHACER)
                if (ofrecer) _recienHecha.value = RecienHecha(tarea.id)
                conAviso(listOf(tarea.id), "Tarea hecha").takeUnless { ofrecer && it == "Tarea hecha" }
            }
            is Completado.Repetida -> {
                val proxima = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(hecho.vence))
                conAviso(listOf(tarea.id), "Hecha. Próxima: $proxima")
            }
        }
    }

    private val _recienHecha = MutableStateFlow<RecienHecha?>(null)

    /** La última dada por hecha que no se repite, mientras se ofrezca deshacerlo. */
    val recienHecha = _recienHecha.asStateFlow()

    fun recienHechaAtendida(atendida: RecienHecha) {
        _recienHecha.compareAndSet(atendida, null)
    }

    fun deshacerRecienHecha(id: Long) = trabajar("No se ha podido deshacer") {
        dao.marcar(id, false)
        conAviso(listOf(id), "Tarea deshecha")
    }

    private val _fallo = MutableStateFlow<String?>(null)

    /** Lo que hay que leer con calma: se queda en pantalla hasta cerrarlo. */
    val fallo = _fallo.asStateFlow()

    fun falloVisto() {
        _fallo.value = null
    }

    fun baseDanadaVista() {
        marcas.baseDanada = false
        _baseDanada.value = false
    }

    private val _eliminada = MutableStateFlow<Eliminada?>(null)

    /** La última mandada a la papelera, mientras se ofrezca deshacerlo. */
    val eliminada = _eliminada.asStateFlow()

    /** A la papelera si está encendida; si no, del todo. */
    fun borrar(id: Long) = trabajar("No se ha podido eliminar la tarea") {
        if (marcas.activa(Funcion.PAPELERA)) {
            val instante = System.currentTimeMillis()
            dao.aPapelera(id, instante)
            _eliminada.value = Eliminada(id, instante)
            // El mensaje es el propio «Deshacer»; solo se avisa si algo ha fallado.
            conAviso(listOf(id), "Tarea eliminada").takeUnless { it == "Tarea eliminada" }
        } else {
            dao.borrar(id)
            conAviso(listOf(id), "Tarea eliminada")
        }
    }

    fun eliminadaAtendida(atendida: Eliminada) {
        _eliminada.compareAndSet(atendida, null)
    }

    fun restaurar(id: Long) = trabajar("No se ha podido recuperar la tarea") {
        if (dao.restaurar(id) == 0) return@trabajar "Esa tarea ya se había borrado del todo"
        conAviso(listOf(id), "Tarea recuperada")
    }

    fun borrarDefinitivo(id: Long) = trabajar("No se ha podido borrar la tarea") {
        dao.borrar(id)
        "Borrada"
    }

    fun vaciarPapelera() = trabajar("No se ha podido vaciar la papelera") {
        dao.purgar(Long.MAX_VALUE)
        "Papelera vacía"
    }

    /** Con el cambio ya guardado, pone al día los avisos; si eso falla, lo dice sin dar por perdido el cambio. */
    private suspend fun conAviso(ids: List<Long>, hecho: String): String {
        val mensaje = try {
            GestorAvisos.revisarVarias(contexto, ids, Motivo.GUARDADA)
            hecho
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Registro.error("No se pudo poner al día el aviso", e)
            "$hecho, pero su aviso no se ha podido poner al día"
        }
        return copiar(mensaje)!!
    }

    /** La copia automática tras un cambio; devuelve [mensaje], añadiendo que ha fallado si es así. */
    private suspend fun copiar(mensaje: String?): String? {
        val copiada = CopiaAutomatica.tras(contexto)
        _estadoCopia.value = textoCopia()
        if (copiada) return mensaje
        return listOfNotNull(mensaje, "La copia automática ha fallado").joinToString(". ")
    }

    fun exportar(destino: Uri) = trabajar("Error al exportar", enDialogo = true) {
        val tareas = dao.todas()
        val json = CopiaJson.escribir(tareas, dao.categorias(), dao.todoElHistorial()).toByteArray()
        // "wt" vacía el fichero antes de escribir; con "w" podrían quedar restos de una copia más larga.
        val salida = contexto.contentResolver.openOutputStream(destino, "wt") ?: throw FileNotFoundException()
        salida.use { it.write(json) }
        CopiaJson.impedimento(tareas, json.size)?.let { "Exportado, pero no se podrá importar: $it" }
            ?: "Exportación completada"
    }

    fun importar(origen: Uri) = trabajar("Error al importar", enDialogo = true) {
        val entrada = contexto.contentResolver.openInputStream(origen) ?: throw FileNotFoundException()
        val leidas = try {
            entrada.use(CopiaJson::leerCompleta)
        } catch (e: CopiaRechazada) {
            _fallo.value = "No se ha importado nada: ${e.causa}"
            return@trabajar null
        }
        val ids = dao.importar(leidas)
        // Recuperadas las tareas, la copia puede seguir.
        if (marcas.baseDanada) baseDanadaVista()
        val repetidas = leidas.size - ids.size
        val hay = dao.categorias().map { it.nombre.lowercase() }.toSet()
        val pedidas = leidas.mapNotNull { it.categoria } + leidas.flatMap { it.otras }.map { it.nombre }
        val sinSitio = pedidas.any { it.lowercase() !in hay }
        val mensaje = if (repetidas == 0) "Importación completada"
        else "Importación completada, $repetidas/${leidas.size} tareas repetidas"
        conAviso(
            ids,
            if (sinSitio) "$mensaje. Faltan categorías: no caben más de ${Limites.CATEGORIAS}" else mensaje,
        )
    }

    /**
     * Ejecuta [accion] fuera del hilo principal y enseña el mensaje que devuelva, o [error] si falla.
     * Una vez empezada llega hasta el final aunque se cierre la pantalla: si no, podría quedar guardada
     * la tarea y sin programar su aviso.
     */
    private fun trabajar(
        error: String,
        alTerminar: () -> Unit = {},
        enDialogo: Boolean = false,
        accion: suspend () -> String?,
    ) {
        viewModelScope.launch {
            val mensaje = try {
                withContext(Dispatchers.IO + NonCancellable) { accion() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Registro.error(error, e)
                val explicado = listOfNotNull(error, causaDe(e)).joinToString(". ")
                if (enDialogo) _fallo.value = explicado
                explicado.takeUnless { enDialogo }
            } finally {
                alTerminar()
            }
            mensaje?.let { Avisador.mostrar(contexto, it) }
        }
    }

    private companion object {
        const val DOBLE_TOQUE = 1_500L
        const val YA_EXISTE = "Ya existe una tarea idéntica"
        const val CADUCIDAD_PAPELERA = 30 * 24 * 60 * 60 * 1000L
    }
}
