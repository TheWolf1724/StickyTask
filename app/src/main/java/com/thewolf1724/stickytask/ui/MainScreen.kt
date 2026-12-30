// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.thewolf1724.stickytask.datos.Registro
import java.io.IOException
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.TextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thewolf1724.stickytask.actualizacion.ControlActualizacion
import com.thewolf1724.stickytask.datos.Categoria
import com.thewolf1724.stickytask.datos.Deshacible
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Preferencias
import com.thewolf1724.stickytask.datos.Repeticion
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.ThemePreference
import com.thewolf1724.stickytask.ui.tema.coloresPropios
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.launch

@Composable
fun MainScreen(tema: ThemePreference, viewModel: TaskViewModel, onVerGuia: () -> Unit) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val menu = rememberDrawerState(DrawerValue.Closed)
    val tareas by viewModel.tareas.collectAsStateWithLifecycle()
    val ahora by viewModel.ahora.collectAsStateWithLifecycle()
    val conHechas by viewModel.conHechas.collectAsStateWithLifecycle()
    val filtro by viewModel.filtro.collectAsStateWithLifecycle()
    val enResumen by viewModel.enResumen.collectAsStateWithLifecycle()
    val pospuestas by viewModel.pospuestas.collectAsStateWithLifecycle()
    val alarmasExactas by viewModel.alarmasExactas.collectAsStateWithLifecycle()
    val guardada by viewModel.guardada.collectAsStateWithLifecycle()
    val avisosActivos by viewModel.avisosActivos.collectAsStateWithLifecycle()
    val fase by ControlActualizacion.fase.collectAsStateWithLifecycle()
    // Un SimpleDateFormat se queda con la zona horaria que había al crearlo.
    val zona = remember(ahora) { TimeZone.getDefault().id }
    val formato = remember(zona) { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    val formulario = rememberSaveable(saver = Formulario.Saver) { Formulario() }
    var idParaBorrar by rememberSaveable { mutableStateOf<Long?>(null) }
    var bloqueoAvisado by rememberSaveable { mutableStateOf(false) }
    val marcas = remember { MarcasLocales(context) }
    var buscarSolo by remember { mutableStateOf(marcas.buscarSolo) }
    val funciones by viewModel.funciones.collectAsStateWithLifecycle()
    val estadoCopia by viewModel.estadoCopia.collectAsStateWithLifecycle()
    val borrador by viewModel.borrador.collectAsStateWithLifecycle()
    val categorias by viewModel.categorias.collectAsStateWithLifecycle()
    val categoriaFiltrada by viewModel.categoriaFiltrada.collectAsStateWithLifecycle()
    val busqueda by viewModel.busqueda.collectAsStateWithLifecycle()
    val papelera by viewModel.papelera.collectAsStateWithLifecycle()
    val eliminada by viewModel.eliminada.collectAsStateWithLifecycle()
    val historial by viewModel.historial.collectAsStateWithLifecycle()
    val deshacibles by viewModel.deshacibles.collectAsStateWithLifecycle()
    val sencillo by viewModel.sencillo.collectAsStateWithLifecycle()
    val recienHecha by viewModel.recienHecha.collectAsStateWithLifecycle()
    val fallo by viewModel.fallo.collectAsStateWithLifecycle()
    val baseDanada by viewModel.baseDanada.collectAsStateWithLifecycle()
    val cargada by viewModel.cargada.collectAsStateWithLifecycle()
    val lecturaFallida by viewModel.lecturaFallida.collectAsStateWithLifecycle()
    var verRegistro by rememberSaveable { mutableStateOf(false) }
    var verCategorias by rememberSaveable { mutableStateOf(false) }
    var verPapelera by rememberSaveable { mutableStateOf(false) }
    val mensajes = remember { SnackbarHostState() }
    LaunchedEffect(eliminada) {
        val borrada = eliminada ?: return@LaunchedEffect
        val respuesta = mensajes.showSnackbar("Tarea eliminada", "Deshacer", duration = SnackbarDuration.Long)
        if (respuesta == SnackbarResult.ActionPerformed) viewModel.restaurar(borrada.id)
        viewModel.eliminadaAtendida(borrada)
    }
    LaunchedEffect(recienHecha) {
        val hecha = recienHecha ?: return@LaunchedEffect
        val respuesta = mensajes.showSnackbar("Tarea hecha", "Deshacer", duration = SnackbarDuration.Long)
        if (respuesta == SnackbarResult.ActionPerformed) viewModel.deshacerRecienHecha(hecha.id)
        viewModel.recienHechaAtendida(hecha)
    }
    val carpeta = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::elegirCarpeta)
    }
    val elegirCarpeta = { abrir(context, "Este móvil no permite elegir carpetas") { carpeta.launch(null) } }

    LaunchedEffect(borrador) {
        val pedido = borrador ?: return@LaunchedEffect
        if (formulario.abierto) {
            Avisador.mostrar(context, "Termina antes la tarea que estás escribiendo")
        } else {
            formulario.abrirNueva(pedido)
            alcance.launch { menu.close() }
        }
        viewModel.borradorAtendido()
    }

    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importar)
    }
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(TIPO_JSON)) { uri ->
        uri?.let(viewModel::exportar)
    }

    // Se cierra solo cuando la tarea ya está guardada, también si se ha girado el móvil mientras tanto.
    LaunchedEffect(guardada) {
        if (guardada != null && guardada == formulario.sesion) formulario.abierto = false
    }

    PantallaPrincipal(
        menu = menu,
        tareas = tareas,
        ahora = ahora,
        formato = formato,
        avisosActivos = avisosActivos,
        conHechas = conHechas,
        onConHechas = viewModel::mostrarHechas,
        onAbrirMenu = { alcance.launch { menu.open() } },
        onNueva = formulario::abrirNueva,
        // Con papelera no hace falta preguntar: se puede deshacer.
        onEliminar = {
            if (Funcion.PAPELERA in funciones) viewModel.borrar(it.id) else idParaBorrar = it.id
        },
        onEditar = formulario::abrirEdicion,
        onMarcar = viewModel::marcar,
        enResumen = enResumen,
        pospuestas = pospuestas,
        alarmasExactas = alarmasExactas,
        onAlarmas = { Permisos.abrirAlarmas(context) },
        repetir = Funcion.REPETIR in funciones,
        categorias = if (Funcion.CATEGORIAS in funciones) categorias else emptyList(),
        onHistorial = if (Funcion.HISTORIAL in funciones) viewModel::verHistorial else null,
        busqueda = busqueda,
        onBusqueda = if (Funcion.BUSCADOR in funciones) viewModel::buscar else null,
        mensajes = mensajes,
        deshacibles = if (Funcion.DESHACER in funciones) deshacibles else emptyMap(),
        onDeshacerHecha = { viewModel.deshacerHecha(it.id) },
        vacia = when {
            !cargada || tareas.isNotEmpty() -> null
            lecturaFallida -> "No se pueden leer las tareas. Se vuelve a intentar solo."
            !busqueda.isNullOrBlank() -> "Ninguna tarea coincide con la búsqueda."
            filtro != FilterType.ALL || categoriaFiltrada != 0L -> "No hay tareas con este filtro."
            conHechas -> "Aún no tienes tareas."
            else -> "No tienes tareas pendientes. Pulsa + para añadir una."
        },
        filtroActivo = listOfNotNull(
            filtro.description.takeIf { filtro != FilterType.ALL },
            categorias.find { it.id == categoriaFiltrada }?.nombre,
        ).joinToString(", ").ifEmpty { null },
        onQuitarFiltro = {
            viewModel.filtrarPor(FilterType.ALL)
            viewModel.filtrarPorCategoria(0)
        },
    ) {
        MenuOpciones(
            tema = tema,
            filtro = filtro,
            onCerrar = { alcance.launch { menu.close() } },
            // Algunos gestores de archivos no reconocen .json como application/json.
            onImportar = {
                abrir(context, "Error al importar") {
                    importar.launch(arrayOf(TIPO_JSON, "application/octet-stream", "text/plain"))
                }
            },
            onExportar = {
                abrir(context, "Error al exportar") { exportar.launch("tareas_backup.json") }
            },
            onBuscarActualizacion = {
                alcance.launch { menu.close() }
                ControlActualizacion.buscarAhora(context)
            },
            buscarSolo = buscarSolo,
            onBuscarSolo = {
                buscarSolo = it
                marcas.buscarSolo = it
            },
            onVerGuia = onVerGuia,
            onTema = {
                alcance.launch {
                    try {
                        Preferencias.guardarTema(context, it)
                    } catch (e: IOException) {
                        Registro.error("No se ha podido guardar el tema", e)
                        Avisador.mostrar(context, "No se ha podido guardar el tema")
                    }
                }
            },
            onFiltro = viewModel::filtrarPor,
            funciones = funciones,
            onFuncion = { funcion, activa ->
                // La copia no se puede encender sin decir dónde.
                if (funcion == Funcion.COPIA && activa && marcas.carpetaCopia == null) {
                    elegirCarpeta()
                } else {
                    viewModel.cambiarFuncion(funcion, activa)
                }
            },
            estadoCopia = estadoCopia,
            sencillo = sencillo,
            onSencillo = viewModel::cambiarSencillo,
            onCarpeta = { elegirCarpeta() },
            categorias = categorias,
            categoriaFiltrada = categoriaFiltrada,
            onCategoriaFiltrada = viewModel::filtrarPorCategoria,
            onCategorias = {
                alcance.launch { menu.close() }
                verCategorias = true
            },
            onPapelera = {
                alcance.launch { menu.close() }
                verPapelera = true
            },
            onRegistro = {
                alcance.launch { menu.close() }
                verRegistro = true
            },
        )
    }

    BackHandler(enabled = busqueda != null) { viewModel.buscar(null) }

    // Después de la pantalla, para que tenga preferencia sobre lo que haya en ella.
    BackHandler(enabled = menu.isOpen || menu.targetValue == DrawerValue.Open) {
        alcance.launch { menu.close() }
    }

    idParaBorrar?.let { id ->
        DialogoBorrar(
            onConfirmar = {
                viewModel.borrar(id)
                idParaBorrar = null
            },
            onCancelar = { idParaBorrar = null },
        )
    }

    if (verCategorias) {
        DialogoCategorias(
            categorias,
            onGuardar = viewModel::guardarCategoria,
            onBorrar = viewModel::borrarCategoria,
            onCerrar = { verCategorias = false },
        )
    }

    if (verPapelera) {
        DialogoPapelera(
            papelera,
            onRestaurar = { viewModel.restaurar(it.id) },
            onBorrar = { viewModel.borrarDefinitivo(it.id) },
            onVaciar = viewModel::vaciarPapelera,
            onCerrar = { verPapelera = false },
        )
    }

    if (verRegistro) DialogoRegistro { verRegistro = false }

    fallo?.let { DialogoFallo(it, viewModel::falloVisto) }

    if (baseDanada) {
        DialogoBaseDanada(
            onImportar = {
                abrir(context, "Error al importar") {
                    importar.launch(arrayOf(TIPO_JSON, "application/octet-stream", "text/plain"))
                }
            },
            onEntendido = viewModel::baseDanadaVista,
        )
    }

    historial?.let { DialogoHistorial(it.titulo, it.veces, formato, viewModel::cerrarHistorial) }

    if (formulario.abierto) {
        DialogoTarea(
            formulario,
            formato,
            funciones = funciones,
            categorias = categorias,
            onGuardar = { guardar(context, formulario, viewModel, funciones) },
        )
    }

    // Una vez por apertura, y solo si hay algo de lo que avisar.
    if (!avisosActivos && !bloqueoAvisado && tareas.any { !it.done }) {
        DialogoAvisosBloqueados(
            onAjustes = {
                bloqueoAvisado = true
                Permisos.abrirNotificaciones(context)
            },
            onCerrar = { bloqueoAvisado = true },
        )
    }

    DialogosActualizacion(fase)
}

/** Aspecto de la pantalla principal: barra, lista de tareas y menú lateral. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaPrincipal(
    menu: DrawerState,
    tareas: List<Task>,
    ahora: Long,
    formato: SimpleDateFormat,
    avisosActivos: Boolean,
    conHechas: Boolean,
    onConHechas: (Boolean) -> Unit,
    onAbrirMenu: () -> Unit,
    onNueva: () -> Unit,
    onEliminar: (Task) -> Unit,
    onEditar: (Task) -> Unit,
    onMarcar: (Task) -> Unit,
    enResumen: Set<Long> = emptySet(),
    pospuestas: Map<Long, Long> = emptyMap(),
    alarmasExactas: Boolean = true,
    onAlarmas: () -> Unit = {},
    repetir: Boolean = true,
    categorias: List<Categoria> = emptyList(),
    onHistorial: ((Task) -> Unit)? = null,
    busqueda: String? = null,
    onBusqueda: ((String?) -> Unit)? = null,
    mensajes: SnackbarHostState? = null,
    deshacibles: Map<Long, Deshacible> = emptyMap(),
    onDeshacerHecha: (Task) -> Unit = {},
    vacia: String? = null,
    filtroActivo: String? = null,
    onQuitarFiltro: () -> Unit = {},
    contenidoMenu: @Composable () -> Unit,
) {
    val seguro = zonaSegura
    ModalNavigationDrawer(drawerState = menu, drawerContent = contenidoMenu) {
        Scaffold(
            contentWindowInsets = seguro,
            snackbarHost = { mensajes?.let { SnackbarHost(it) } },
            topBar = {
                TopAppBar(
                    title = {
                        if (busqueda != null && onBusqueda != null) {
                            CampoBusqueda(busqueda, onBusqueda)
                        } else {
                            TituloDeBarra("Gestor de Tareas")
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onAbrirMenu) {
                            Icon(Icons.Default.Menu, contentDescription = "Abrir menú")
                        }
                    },
                    actions = {
                        if (onBusqueda != null) {
                            IconButton(onClick = { onBusqueda(if (busqueda == null) "" else null) }) {
                                if (busqueda == null) {
                                    Icon(Icons.Default.Search, contentDescription = "Buscar")
                                } else {
                                    Icon(Icons.Default.Close, contentDescription = "Cerrar la búsqueda")
                                }
                            }
                        }
                        // Mientras se busca, el campo necesita el sitio de la casilla.
                        if (busqueda == null) Row(
                            modifier = Modifier
                                .toggleable(value = conHechas, role = Role.Checkbox, onValueChange = onConHechas)
                                .semantics { contentDescription = "Mostrar tareas hechas" }
                                .padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Con el margen ocupa los 48 dp de una casilla que se pulsa por sí sola.
                            Checkbox(
                                checked = conHechas,
                                onCheckedChange = null,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
                            )
                            Text("Hechas")
                        }
                    },
                    expandedHeight = altoDeBarra(),
                    windowInsets = seguro.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                    ),
                )
            },
            floatingActionButton = { BotonNuevaTarea(onNueva) },
        ) { margen ->
            Column(modifier = Modifier.padding(margen).padding(16.dp)) {
                LazyColumn {
                    if (!alarmasExactas) item(key = "alarmas") { AvisoAlarmas(onAlarmas) }
                    if (filtroActivo != null) {
                        item(key = "filtro") { FiltroActivo(filtroActivo, onQuitarFiltro) }
                    }
                    if (vacia != null) {
                        item(key = "vacia") {
                            Text(
                                vacia,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(tareas, key = { it.id }) { tarea ->
                        TarjetaTarea(
                            tarea = tarea,
                            ahora = ahora,
                            avisosActivos = avisosActivos,
                            formato = formato,
                            onEliminar = { onEliminar(tarea) },
                            onEditar = { onEditar(tarea) },
                            onMarcar = { onMarcar(tarea) },
                            enResumen = tarea.id in enResumen,
                            pospuestaHasta = pospuestas[tarea.id],
                            repetir = repetir,
                            categoria = categorias.find { it.id == tarea.categoria },
                            onHistorial = onHistorial
                                ?.takeIf { tarea.repeticion != 0 }
                                ?.let { { it(tarea) } },
                            // Solo mientras siga en la fecha a la que la llevó esa «Hecha».
                            onDeshacerHecha = deshacibles[tarea.id]
                                ?.takeIf {
                                    !tarea.done && tarea.repeticion != 0 && it.despues == tarea.dueDate &&
                                        it.ancla == tarea.ancla
                                }
                                ?.let { { onDeshacerHecha(tarea) } },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }
}

@Composable
private fun CampoBusqueda(texto: String, onCambio: (String) -> Unit) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    TextField(
        value = texto,
        onValueChange = onCambio,
        modifier = Modifier.fillMaxWidth().focusRequester(foco),
        placeholder = { Text("Buscar") },
        singleLine = true,
    )
}

/** Para que un filtro olvidado no parezca que faltan tareas. */
@Composable
private fun FiltroActivo(filtro: String, onQuitar: () -> Unit) = Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text("Filtro: $filtro", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    TextButton(onClick = onQuitar) { Text("Quitar filtro") }
}

/** Con letra grande, sitio para el título en dos líneas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun altoDeBarra(): Dp {
    val normal = TopAppBarDefaults.TopAppBarExpandedHeight
    if (!letraGrande()) return normal
    return with(LocalDensity.current) { MaterialTheme.typography.titleLarge.lineHeight.toDp() * 2 + 8.dp }
        .coerceAtLeast(normal)
}

/** Android 12 sin el permiso de alarmas exactas: hay avisos, pero pueden llegar tarde. */
@Composable
private fun AvisoAlarmas(onAjustes: () -> Unit) = Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        Text(
            "Los avisos pueden llegar tarde: falta el permiso de alarmas exactas.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = onAjustes, modifier = Modifier.align(Alignment.End)) { Text("Abrir ajustes") }
    }
}

@Composable
internal fun BotonNuevaTarea(onClick: () -> Unit) =
    FloatingActionButton(onClick = onClick, modifier = Modifier.padding(4.dp)) {
        Icon(Icons.Default.Add, contentDescription = "Añadir tarea")
    }

@Composable
internal fun DialogoAvisosBloqueados(onAjustes: () -> Unit, onCerrar: () -> Unit) = AlertDialog(
    onDismissRequest = onCerrar,
    confirmButton = { TextButton(onClick = onAjustes) { Text("Abrir ajustes") } },
    dismissButton = { TextButton(onClick = onCerrar) { Text("Ahora no") } },
    title = { Text("Avisos desactivados") },
    text = {
        Text(
            "Android tiene bloqueadas las notificaciones de Sticky Task. Tus tareas se guardan, pero no " +
                "recibirás ningún aviso hasta que las actives.",
        )
    },
)

private const val TIPO_JSON = "application/json"

private fun abrir(context: Context, error: String, lanzar: () -> Unit) = try {
    lanzar()
} catch (e: RuntimeException) {
    Registro.error(error, e)
    Avisador.mostrar(context, error)
}

private fun guardar(context: Context, formulario: Formulario, viewModel: TaskViewModel, funciones: Set<Funcion>) {
    val titulo = formulario.titulo.text
    if (titulo.isBlank()) {
        formulario.errorTitulo = "El título no puede estar vacío"
        Avisador.mostrar(context, "El título no puede estar vacío")
        return
    }
    val descripcion = formulario.descripcion.text
    val preaviso = preavisoEnMs(formulario.dias, formulario.horas, formulario.minutos)
    var repeticion = formulario.repeticion
    val cada = (formulario.cada.toIntOrNull() ?: 1).coerceIn(Repeticion.INTERVALOS)
    // Si los días no se ven, una fecha elegida a mano se respeta tal cual.
    val ocultos = Funcion.REPETIR !in funciones || Funcion.FLEXIBLE !in funciones
    val cambiada = formulario.vencimiento != formulario.vencimientoInicial
    val dias = if (ocultos && cambiada) 0 else formulario.diasSemana
    if (!formulario.sinFecha && !repeticion.admitePreaviso(preaviso, cada, dias)) {
        if (Funcion.REPETIR in funciones) {
            formulario.errorPreaviso = "El preaviso tiene que ser menor que la repetición"
            Avisador.mostrar(context, "El preaviso tiene que ser menor que la repetición")
            return
        }
        // Apagadas no se ve el selector: la repetición guardada ya no vale con este preaviso.
        repeticion = Repeticion.NINGUNA
    }
    val extra = Extra(formulario.categoria, formulario.sinFecha, formulario.fija, cada, dias)
    val id = formulario.editandoId
    if (id == null) {
        viewModel.crear(
            formulario.sesion, titulo, descripcion, formulario.vencimiento, preaviso, repeticion.valor, extra,
        )
    } else {
        viewModel.editar(
            formulario.sesion, id, titulo, descripcion, formulario.vencimiento, preaviso, repeticion.valor,
            formulario.vencimientoInicial, extra,
        )
    }
}

@Composable
internal fun DialogoBorrar(
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
    pregunta: String = "¿Estás seguro de que quieres eliminar esta tarea?",
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        confirmButton = {
            TextButton(
                onClick = onConfirmar,
                colors = ButtonDefaults.textButtonColors(
                    containerColor = Color(0xFFD32F2F),
                    contentColor = Color.White,
                ),
            ) { Text("Sí, eliminar") }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
        title = {
            Text(
                "Confirmar eliminación",
                color = coloresPropios.borrarTitulo,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                pregunta,
                color = coloresPropios.borrarTexto,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
    )
}
