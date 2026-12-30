// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thewolf1724.stickytask.atajos.Borrador
import com.thewolf1724.stickytask.datos.Categoria
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.Limites
import com.thewolf1724.stickytask.datos.Repeticion
import com.thewolf1724.stickytask.datos.Task
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.random.Random

enum class Selector { FECHA, HORA }

/** Contenido del diálogo de crear o editar; se conserva al girar el móvil. */
class Formulario {
    var abierto by mutableStateOf(false)
    var editandoId by mutableStateOf<Long?>(null)
    var titulo by mutableStateOf(TextFieldValue())
    var descripcion by mutableStateOf(TextFieldValue())
    var vencimiento by mutableLongStateOf(0L)

    /** El que tenía al abrirse, para saber si se ha cambiado. */
    var vencimientoInicial = 0L
        private set
    var dias by mutableStateOf("0")
    var horas by mutableStateOf("0")
    var minutos by mutableStateOf("0")
    var repeticion by mutableStateOf(Repeticion.NINGUNA)

    /** Cada cuántos periodos, tal como se escribe. */
    var cada by mutableStateOf("1")
    var diasSemana by mutableIntStateOf(0)
    var categoria by mutableLongStateOf(0L)
    var sinFecha by mutableStateOf(false)
    var fija by mutableStateOf(false)

    /** Distingue cada vez que se abre, para saber cuál se ha guardado. */
    var sesion = 0L
        private set

    /** false en una tarea nueva hasta que se elige fecha: el selector se abre entonces por el día de hoy. */
    var conFecha = false
        private set

    var errorTitulo by mutableStateOf<String?>(null)
    var errorPreaviso by mutableStateOf<String?>(null)

    /** Cómo estaba al abrirse, para no perder lo escrito sin preguntar. */
    private var inicial = ""

    private fun contenido() = listOf(
        titulo.text, descripcion.text, vencimiento, dias, horas, minutos,
        repeticion.valor, cada, diasSemana, categoria, sinFecha, fija,
    ).joinToString("\u0000")

    val cambiado: Boolean get() = contenido() != inicial

    var selector by mutableStateOf<Selector?>(null)
    internal var dialogo: Dialog? = null
    internal var estadoSelector: Bundle? = null

    fun cambiarVencimiento(cambio: Calendar.() -> Unit) {
        vencimiento = Calendar.getInstance().apply {
            timeInMillis = vencimiento
            cambio()
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        conFecha = true
    }

    private fun manana() = System.currentTimeMillis() + 24 * 60 * 60 * 1000L

    fun abrirNueva(borrador: Borrador = Borrador()) {
        abrir(null, borrador.titulo, borrador.descripcion, manana(), 0, Repeticion.NINGUNA)
        // Lo que llega compartido de otra aplicación también se perdería al cerrar.
        if (borrador.titulo.isNotEmpty() || borrador.descripcion.isNotEmpty()) inicial = ""
    }

    fun abrirEdicion(tarea: Task) {
        abrir(
            tarea.id,
            tarea.title,
            tarea.description.orEmpty(),
            // Sin fecha, la que se propondría si se le pone una.
            if (tarea.sinFecha) manana() else tarea.dueDate,
            tarea.notifyBefore,
            Repeticion.de(tarea.repeticion),
        )
        cada = tarea.cada.toString()
        diasSemana = tarea.diasSemana
        categoria = tarea.categoria
        sinFecha = tarea.sinFecha
        fija = tarea.fija
        conFecha = !tarea.sinFecha
        inicial = contenido()
    }

    private fun abrir(
        id: Long?,
        titulo: String,
        descripcion: String,
        vencimiento: Long,
        preaviso: Long,
        repeticion: Repeticion,
    ) {
        sesion = Random.nextLong()
        editandoId = id
        conFecha = id != null
        selector = null
        estadoSelector = null
        this.titulo = TextFieldValue(titulo)
        this.descripcion = TextFieldValue(descripcion)
        this.vencimiento = vencimiento
        vencimientoInicial = vencimiento
        val (d, h, m) = desglosarPreaviso(preaviso)
        dias = d.toString()
        horas = h.toString()
        minutos = m.toString()
        this.repeticion = repeticion
        cada = "1"
        diasSemana = 0
        categoria = 0
        sinFecha = false
        fija = false
        errorTitulo = null
        errorPreaviso = null
        inicial = contenido()
        abierto = true
    }

    companion object {
        val Saver = listSaver<Formulario, Any?>(
            save = {
                listOf(
                    it.abierto, it.editandoId, it.titulo.text, it.descripcion.text,
                    it.vencimiento, it.dias, it.horas, it.minutos,
                    it.sesion, it.conFecha, it.selector?.name, it.dialogo?.onSaveInstanceState() ?: it.estadoSelector,
                    it.repeticion.valor, it.vencimientoInicial,
                    it.cada, it.diasSemana, it.categoria, it.sinFecha, it.fija,
                    it.inicial, it.errorTitulo, it.errorPreaviso,
                )
            },
            restore = { valores ->
                Formulario().apply {
                    abierto = valores[0] as Boolean
                    editandoId = valores[1] as Long?
                    titulo = TextFieldValue(valores[2] as String)
                    descripcion = TextFieldValue(valores[3] as String)
                    vencimiento = valores[4] as Long
                    dias = valores[5] as String
                    horas = valores[6] as String
                    minutos = valores[7] as String
                    sesion = valores[8] as Long
                    conFecha = valores[9] as Boolean
                    selector = (valores[10] as String?)?.let(Selector::valueOf)
                    estadoSelector = valores[11] as Bundle?
                    repeticion = Repeticion.de(valores[12] as Int)
                    vencimientoInicial = valores[13] as Long
                    cada = valores[14] as String
                    diasSemana = valores[15] as Int
                    categoria = valores[16] as Long
                    sinFecha = valores[17] as Boolean
                    fija = valores[18] as Boolean
                    inicial = valores[19] as String
                    errorTitulo = valores[20] as String?
                    errorPreaviso = valores[21] as String?
                }
            },
        )
    }
}

@Composable
fun DialogoTarea(
    formulario: Formulario,
    formato: SimpleDateFormat,
    funciones: Set<Funcion> = Funcion.entries.filter { it.deFabrica }.toSet(),
    categorias: List<Categoria> = emptyList(),
    onGuardar: () -> Unit,
) {
    val editando = formulario.editandoId != null
    var preguntando by rememberSaveable(formulario.sesion) { mutableStateOf(false) }
    val cerrar = { if (formulario.cambiado) preguntando = true else formulario.abierto = false }
    AlertDialog(
        onDismissRequest = cerrar,
        confirmButton = {
            TextButton(onClick = onGuardar) { Text(if (editando) "Actualizar" else "Guardar") }
        },
        dismissButton = {
            TextButton(onClick = cerrar) { Text("Cancelar") }
        },
        title = { Text(if (editando) "Editar Tarea" else "Nueva Tarea") },
        text = { CamposTarea(formulario, formato, funciones, categorias) },
    )
    if (preguntando) {
        AlertDialog(
            onDismissRequest = { preguntando = false },
            confirmButton = { TextButton(onClick = { formulario.abierto = false }) { Text("Descartar") } },
            dismissButton = { TextButton(onClick = { preguntando = false }) { Text("Seguir editando") } },
            title = { Text("¿Descartar los cambios?") },
            text = { Text("Lo que has escrito se perderá.") },
        )
    }
}

@Composable
private fun CamposTarea(
    formulario: Formulario,
    formato: SimpleDateFormat,
    funciones: Set<Funcion>,
    categorias: List<Categoria>,
) {
    val context = LocalContext.current
    val apilado = letraGrande()
    SelectorAbierto(formulario, Funcion.SELECTORES_OSCUROS in funciones)
    // Con las tareas sin fecha apagadas, la casilla sigue en las que ya lo son, para poder ponerles una.
    var eraSinFecha by rememberSaveable(formulario.sesion) { mutableStateOf(formulario.sinFecha) }
    // El desplazamiento solo se nota si el diálogo no cabe (pantalla pequeña, apaisada o con teclado).
    val focoTitulo = remember { FocusRequester() }
    LaunchedEffect(formulario.errorTitulo) { if (formulario.errorTitulo != null) focoTitulo.requestFocus() }
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(
            value = formulario.titulo,
            onValueChange = { nuevo ->
                val actual = formulario.titulo.text
                val saltos = nuevo.text.count { it == '\n' }
                if (!Limites.cabe(nuevo.text, actual, Limites.TITULO)) {
                    Avisador.mostrar(context, "El título admite ${Limites.TITULO} caracteres")
                } else if (saltos < 2 || saltos <= actual.count { it == '\n' }) {
                    if (nuevo.text != actual) formulario.errorTitulo = null
                    formulario.titulo = nuevo
                }
            },
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 56.dp, max = 132.dp)
                .focusRequester(focoTitulo),
            isError = formulario.errorTitulo != null,
            supportingText = formulario.errorTitulo?.let { { Text(it) } },
            label = { Text("Título") },
            singleLine = false,
            maxLines = 2,
        )
        OutlinedTextField(
            value = formulario.descripcion,
            onValueChange = { nuevo ->
                if (Limites.cabe(nuevo.text, formulario.descripcion.text, Limites.DESCRIPCION)) {
                    formulario.descripcion = nuevo
                } else {
                    Avisador.mostrar(context, "La descripción admite ${Limites.DESCRIPCION} caracteres")
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .heightIn(min = 168.dp, max = 336.dp)
                .verticalScroll(rememberScrollState()),
            label = { Text("Descripción") },
            singleLine = false,
            maxLines = 6,
        )
        if (Funcion.CATEGORIAS in funciones && categorias.isNotEmpty()) {
            Desplegable(
                "Categoría",
                categorias.find { it.id == formulario.categoria }?.nombre ?: SIN_CATEGORIA,
                listOf<Categoria?>(null) + categorias,
                { it?.nombre ?: SIN_CATEGORIA },
                { formulario.categoria = it?.id ?: 0 },
                modifier = Modifier.padding(top = 8.dp),
                campo = Modifier.fillMaxWidth(),
            )
        }
        if (Funcion.SIN_FECHA in funciones || eraSinFecha) {
            Casilla("Sin fecha", formulario.sinFecha) { formulario.sinFecha = it }
        }
        if (formulario.sinFecha) {
            Casilla("Dejar como notificación fija", formulario.fija) { formulario.fija = it }
            return@Column
        }
        Encabezado("Fecha de la tarea", Modifier.padding(top = 16.dp, bottom = 8.dp))
        val boton = @Composable {
            Button(onClick = { formulario.selector = Selector.FECHA }) { Text("Seleccionar fecha") }
        }
        val elegida = @Composable {
            Text(formato.format(Date(formulario.vencimiento)), style = MaterialTheme.typography.bodyMedium)
        }
        if (apilado) {
            boton()
            elegida()
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                boton()
                Spacer(modifier = Modifier.width(12.dp))
                elegida()
            }
        }
        if (formulario.vencimiento < System.currentTimeMillis()) {
            Text(
                "Esta fecha ya ha pasado",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Encabezado("Tiempo de Pre-aviso", Modifier.padding(top = 20.dp, bottom = 8.dp))
        val campos = @Composable { modifier: Modifier ->
            CampoNumero(formulario.dias, "Días", modifier) { formulario.dias = it }
            CampoNumero(formulario.horas, "Horas", modifier) { formulario.horas = it }
            CampoNumero(formulario.minutos, "Minutos", modifier) { formulario.minutos = it }
        }
        if (apilado) {
            campos(Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { campos(Modifier.weight(1f)) }
        }
        formulario.errorPreaviso?.let {
            Text(
                it,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        // Cualquier cambio en lo que lo provoca quita el aviso.
        LaunchedEffect(Unit) {
            snapshotFlow {
                listOf(formulario.dias, formulario.horas, formulario.minutos, formulario.repeticion, formulario.cada,
                    formulario.diasSemana)
            }.drop(1).collect { formulario.errorPreaviso = null }
        }
        if (Funcion.REPETIR in funciones) {
            Desplegable(
                "Repetición",
                formulario.repeticion.nombre,
                Repeticion.entries,
                { it.nombre },
                {
                    if (it != formulario.repeticion) {
                        formulario.cada = "1"
                        formulario.diasSemana = 0
                    }
                    formulario.repeticion = it
                },
                modifier = Modifier.padding(top = 16.dp),
                campo = Modifier.fillMaxWidth(),
            )
            if (Funcion.FLEXIBLE in funciones && formulario.repeticion != Repeticion.NINGUNA) {
                CamposFlexibles(formulario)
            }
        }
    }
}

private const val SIN_CATEGORIA = "Sin categoría"

@Composable
private fun Casilla(texto: String, marcada: Boolean, onCambio: (Boolean) -> Unit) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .toggleable(value = marcada, role = Role.Checkbox, onValueChange = onCambio)
        .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Checkbox(checked = marcada, onCheckedChange = null, modifier = Modifier.padding(12.dp))
    Text(texto)
}

/** Cada cuántos periodos y, en las semanales, qué días. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CamposFlexibles(formulario: Formulario) {
    CampoNumero(
        formulario.cada,
        "Cada cuántos (${formulario.repeticion.plural})",
        Modifier.fillMaxWidth().padding(top = 8.dp),
    ) { formulario.cada = it.take(2) }
    if (formulario.repeticion == Repeticion.SEMANAL) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
            INICIALES.forEachIndexed { i, inicial ->
                val bit = 1 shl i
                FilterChip(
                    selected = formulario.diasSemana and bit != 0,
                    onClick = { formulario.diasSemana = formulario.diasSemana xor bit },
                    label = { Text(inicial) },
                    modifier = Modifier.semantics { contentDescription = NOMBRES_DE_DIA[i] },
                )
            }
        }
    }
}

private val INICIALES = listOf("L", "M", "X", "J", "V", "S", "D")
private val NOMBRES_DE_DIA = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

@Composable
private fun Encabezado(texto: String, modifier: Modifier) = Text(
    text = texto,
    modifier = modifier.semantics { heading() },
    style = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 20.sp,
    ),
)

@Composable
private fun CampoNumero(
    valor: String,
    etiqueta: String,
    modifier: Modifier,
    onCambio: (String) -> Unit,
) = OutlinedTextField(
    value = valor,
    onValueChange = { onCambio(it.filter(Char::isDigit)) },
    modifier = modifier,
    // Con el campo vacío la etiqueta es más grande: antes que partirse, que ocupe el margen.
    label = { Text(etiqueta, softWrap = false, overflow = TextOverflow.Visible) },
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    singleLine = true,
)

/** Selector de Android que toque, si hay alguno abierto. Al girar el móvil se vuelve a abrir como estaba. */
@Composable
private fun SelectorAbierto(formulario: Formulario, seguirTema: Boolean) {
    val context = LocalContext.current
    // Con 0 sale el del tema de la actividad, que es claro.
    val estilo = if (seguirTema && MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
        android.R.style.Theme_Material_Dialog_Alert
    } else {
        0
    }
    val selector = formulario.selector ?: return
    DisposableEffect(selector) {
        val dialogo = when (selector) {
            Selector.FECHA -> selectorDeFecha(context, estilo, formulario)
            Selector.HORA -> selectorDeHora(context, estilo, formulario)
        }
        // Aceptar la fecha ya ha pasado al selector de la hora: entonces no hay que cerrar nada.
        dialogo.setOnDismissListener { if (formulario.selector == selector) formulario.selector = null }
        dialogo.show()
        formulario.estadoSelector?.let(dialogo::onRestoreInstanceState)
        formulario.estadoSelector = null
        formulario.dialogo = dialogo
        onDispose {
            if (formulario.dialogo === dialogo) formulario.dialogo = null
            dialogo.setOnDismissListener(null)
            dialogo.dismiss()
        }
    }
}

private fun selectorDeFecha(context: Context, estilo: Int, formulario: Formulario): Dialog {
    val inicial = Calendar.getInstance()
    if (formulario.conFecha) inicial.timeInMillis = formulario.vencimiento
    return DatePickerDialog(context, estilo, { _, anio, mes, dia ->
        // La fecha vale desde ya, con la hora que hubiera, aunque después se cancele la hora.
        formulario.cambiarVencimiento { set(anio, mes, dia) }
        formulario.selector = Selector.HORA
    }, inicial.get(Calendar.YEAR), inicial.get(Calendar.MONTH), inicial.get(Calendar.DAY_OF_MONTH))
}

private fun selectorDeHora(context: Context, estilo: Int, formulario: Formulario): Dialog {
    val inicial = Calendar.getInstance().apply { timeInMillis = formulario.vencimiento }
    return TimePickerDialog(context, estilo, { _, hora, minuto ->
        formulario.cambiarVencimiento {
            set(Calendar.HOUR_OF_DAY, hora)
            set(Calendar.MINUTE, minuto)
        }
    }, inicial.get(Calendar.HOUR_OF_DAY), inicial.get(Calendar.MINUTE), true)
}
