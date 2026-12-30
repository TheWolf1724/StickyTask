// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import android.content.ActivityNotFoundException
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thewolf1724.stickytask.actualizacion.ControlActualizacion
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
        onEliminar = { idParaBorrar = it.id },
        onEditar = formulario::abrirEdicion,
        onMarcar = viewModel::marcar,
        enResumen = enResumen,
        pospuestas = pospuestas,
        alarmasExactas = alarmasExactas,
        onAlarmas = { Permisos.abrirAlarmas(context) },
        repetir = Funcion.REPETIR in funciones,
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
            onTema = { alcance.launch { Preferencias.guardarTema(context, it) } },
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
            onCarpeta = { elegirCarpeta() },
        )
    }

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

    if (formulario.abierto) {
        DialogoTarea(
            formulario,
            formato,
            onGuardar = { guardar(context, formulario, viewModel, Funcion.REPETIR in funciones) },
            repetir = Funcion.REPETIR in funciones,
            selectoresOscuros = Funcion.SELECTORES_OSCUROS in funciones,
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
    contenidoMenu: @Composable () -> Unit,
) {
    val seguro = zonaSegura
    ModalNavigationDrawer(drawerState = menu, drawerContent = contenidoMenu) {
        Scaffold(
            contentWindowInsets = seguro,
            topBar = {
                TopAppBar(
                    title = { TituloDeBarra("Gestor de Tareas") },
                    navigationIcon = {
                        IconButton(onClick = onAbrirMenu) {
                            Icon(Icons.Default.Menu, contentDescription = "Abrir menú")
                        }
                    },
                    actions = {
                        Row(
                            modifier = Modifier
                                .toggleable(value = conHechas, role = Role.Checkbox, onValueChange = onConHechas)
                                .padding(end = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Con el margen ocupa los 48 dp de una casilla que se pulsa por sí sola.
                            Checkbox(checked = conHechas, onCheckedChange = null, modifier = Modifier.padding(12.dp))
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
                        )
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }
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
} catch (_: ActivityNotFoundException) {
    Avisador.mostrar(context, error)
}

private fun guardar(context: Context, formulario: Formulario, viewModel: TaskViewModel, repetir: Boolean) {
    val titulo = formulario.titulo.text
    if (titulo.isBlank()) {
        Avisador.mostrar(context, "El título no puede estar vacío")
        return
    }
    val descripcion = formulario.descripcion.text
    val preaviso = preavisoEnMs(formulario.dias, formulario.horas, formulario.minutos)
    var repeticion = formulario.repeticion
    if (!repeticion.admitePreaviso(preaviso)) {
        if (repetir) {
            Avisador.mostrar(context, "El preaviso tiene que ser menor que la repetición")
            return
        }
        // Apagadas no se ve el selector: la repetición guardada ya no vale con este preaviso.
        repeticion = Repeticion.NINGUNA
    }
    val id = formulario.editandoId
    if (id == null) {
        viewModel.crear(
            formulario.sesion, titulo, descripcion, formulario.vencimiento, preaviso, repeticion.valor,
        )
    } else {
        viewModel.editar(
            formulario.sesion, id, titulo, descripcion, formulario.vencimiento, preaviso, repeticion.valor,
            formulario.vencimientoInicial,
        )
    }
}

@Composable
internal fun DialogoBorrar(onConfirmar: () -> Unit, onCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancelar,
        confirmButton = {
            TextButton(
                onClick = onConfirmar,
                colors = ButtonDefaults.textButtonColors(
                    containerColor = Color(0xFFD32F2F),
                    contentColor = Color.White,
                ),
            ) { Text("Sí") }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("No") } },
        title = {
            Text(
                "Confirmar eliminación",
                color = coloresPropios.borrarTitulo,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                "⚠️ ¿Estás seguro de que quieres eliminar esta tarea?",
                color = coloresPropios.borrarTexto,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
    )
}
