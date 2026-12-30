// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thewolf1724.stickytask.atajos.Borrador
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

    /** Distingue cada vez que se abre, para saber cuál se ha guardado. */
    var sesion = 0L
        private set

    /** false en una tarea nueva hasta que se elige fecha: el selector se abre entonces por el día de hoy. */
    var conFecha = false
        private set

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

    fun abrirNueva(borrador: Borrador = Borrador()) = abrir(
        null,
        borrador.titulo,
        borrador.descripcion,
        System.currentTimeMillis() + 24 * 60 * 60 * 1000L,
        0,
        Repeticion.NINGUNA,
    )

    fun abrirEdicion(tarea: Task) = abrir(
        tarea.id,
        tarea.title,
        tarea.description.orEmpty(),
        tarea.dueDate,
        tarea.notifyBefore,
        Repeticion.de(tarea.repeticion),
    )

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
                }
            },
        )
    }
}

@Composable
fun DialogoTarea(
    formulario: Formulario,
    formato: SimpleDateFormat,
    repetir: Boolean = true,
    selectoresOscuros: Boolean = true,
    onGuardar: () -> Unit,
) {
    val editando = formulario.editandoId != null
    AlertDialog(
        onDismissRequest = { formulario.abierto = false },
        confirmButton = {
            TextButton(onClick = onGuardar) { Text(if (editando) "Actualizar" else "Guardar") }
        },
        dismissButton = {
            TextButton(onClick = { formulario.abierto = false }) { Text("Cancelar") }
        },
        title = { Text(if (editando) "Editar Tarea" else "Nueva Tarea") },
        text = { CamposTarea(formulario, formato, repetir, selectoresOscuros) },
    )
}

@Composable
private fun CamposTarea(
    formulario: Formulario,
    formato: SimpleDateFormat,
    repetir: Boolean,
    selectoresOscuros: Boolean,
) {
    val context = LocalContext.current
    val apilado = letraGrande()
    SelectorAbierto(formulario, selectoresOscuros)
    // El desplazamiento solo se nota si el diálogo no cabe (pantalla pequeña, apaisada o con teclado).
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(
            value = formulario.titulo,
            onValueChange = { nuevo ->
                val actual = formulario.titulo.text
                val saltos = nuevo.text.count { it == '\n' }
                if (!Limites.cabe(nuevo.text, actual, Limites.TITULO)) {
                    Avisador.mostrar(context, "El título admite ${Limites.TITULO} caracteres")
                } else if (saltos < 2 || saltos <= actual.count { it == '\n' }) {
                    formulario.titulo = nuevo
                }
            },
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 56.dp, max = 112.dp),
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
        if (repetir) {
            Desplegable(
                "Repetición",
                formulario.repeticion.nombre,
                Repeticion.entries,
                { it.nombre },
                { formulario.repeticion = it },
                modifier = Modifier.padding(top = 16.dp),
                campo = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Encabezado(texto: String, modifier: Modifier) = Text(
    text = texto,
    modifier = modifier,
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
