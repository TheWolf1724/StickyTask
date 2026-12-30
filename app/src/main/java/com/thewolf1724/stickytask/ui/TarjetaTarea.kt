// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.thewolf1724.stickytask.avisos.momentoDelAviso
import com.thewolf1724.stickytask.datos.Categoria
import com.thewolf1724.stickytask.datos.Repeticion
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.ui.tema.coloresPropios
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TarjetaTarea(
    tarea: Task,
    ahora: Long,
    avisosActivos: Boolean,
    formato: SimpleDateFormat,
    onEliminar: () -> Unit,
    onEditar: () -> Unit,
    onMarcar: () -> Unit,
    enResumen: Boolean = false,
    pospuestaHasta: Long? = null,
    repetir: Boolean = true,
    categoria: Categoria? = null,
    onHistorial: (() -> Unit)? = null,
    onDeshacerHecha: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            if (letraGrande()) {
                // En columnas, los avisos dejarían el título sin sitio.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Fecha(tarea, formato)
                    Estado(tarea, ahora, avisosActivos, enResumen, pospuestaHasta)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Contenido(tarea, repetir, categoria, onHistorial, onDeshacerHecha)
            } else {
                Row {
                    Column(modifier = Modifier.weight(1f)) {
                        Fecha(tarea, formato)
                        Contenido(tarea, repetir, categoria, onHistorial, onDeshacerHecha)
                    }
                    Column(
                        modifier = Modifier.padding(start = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.End,
                    ) { Estado(tarea, ahora, avisosActivos, enResumen, pospuestaHasta) }
                }
            }
            // Con pantalla estrecha o letra grande, el botón que no cabe pasa a la línea siguiente.
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(
                    onClick = onEliminar,
                    modifier = Modifier.padding(start = 8.dp).diceSobre("Eliminar", tarea.title),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD51212),
                        contentColor = Color.White,
                    ),
                ) { Text("Eliminar") }
                Button(
                    onClick = onEditar,
                    modifier = Modifier.padding(start = 8.dp).diceSobre("Editar", tarea.title),
                ) { Text("Editar") }
                Button(
                    onClick = onMarcar,
                    modifier = Modifier.padding(start = 8.dp)
                        .diceSobre(if (tarea.done) "Deshacer" else "Hecha", tarea.title),
                    colors = if (tarea.done) {
                        ButtonDefaults.buttonColors(containerColor = coloresPropios.deshacer)
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                ) { Text(if (tarea.done) "Deshacer" else "Hecha") }
            }
        }
    }
}

/** Con TalkBack, los botones repetidos en cada tarjeta dicen sobre cuál actúan. */
internal fun Modifier.diceSobre(accion: String, tarea: String) =
    semantics { contentDescription = "$accion: $tarea" }

@Composable
private fun Fecha(tarea: Task, formato: SimpleDateFormat) = Text(
    text = if (tarea.sinFecha) "Sin fecha" else formato.format(Date(tarea.dueDate)),
    modifier = Modifier.etiqueta(MaterialTheme.colorScheme.primary),
    style = MaterialTheme.typography.bodySmall,
)

@Composable
private fun Contenido(
    tarea: Task,
    repetir: Boolean,
    categoria: Categoria?,
    onHistorial: (() -> Unit)?,
    onDeshacerHecha: (() -> Unit)?,
) {
    val letra = MaterialTheme.typography
    if (categoria != null) MarcaDeCategoria(categoria, Modifier.padding(top = 4.dp))
    Text(tarea.title, style = letra.titleMedium, modifier = Modifier.semantics { heading() })
    Spacer(modifier = Modifier.height(4.dp))
    tarea.description?.let { Text(it, style = letra.bodySmall) }
    val repeticion = textoRepeticion(Repeticion.de(tarea.repeticion), tarea.cada, tarea.diasSemana)
    if (repetir && repeticion != null) {
        Text(repeticion, color = MaterialTheme.colorScheme.primary, style = letra.bodySmall)
    }
    if (onHistorial != null) {
        TextButton(
            onClick = onHistorial,
            modifier = Modifier.diceSobre("Historial", tarea.title),
            contentPadding = PaddingValues(0.dp),
        ) { Text("Historial") }
    }
    if (onDeshacerHecha != null) {
        TextButton(
            onClick = onDeshacerHecha,
            modifier = Modifier.diceSobre("Deshacer «Hecha»", tarea.title),
            contentPadding = PaddingValues(0.dp),
        ) { Text("Deshacer «Hecha»") }
    }
    Spacer(modifier = Modifier.height(4.dp))
}

/** Las etiquetas de la derecha: lo que falta para el vencimiento y para el aviso, o que ya está hecha. */
@Composable
private fun Estado(
    tarea: Task,
    ahora: Long,
    avisosActivos: Boolean,
    enResumen: Boolean,
    pospuestaHasta: Long?,
) {
    val colores = MaterialTheme.colorScheme
    if (tarea.done) return Etiqueta("Hecha", Color.Green)
    if (tarea.sinFecha) {
        if (!tarea.fija) return
        return when {
            !avisosActivos -> Etiqueta("Avisos desactivados", colores.error, colores.error)
            pospuestaHasta != null -> Etiqueta(textoPospuesta(pospuestaHasta), colores.secondary)
            else -> Etiqueta("Notificación fija", colores.secondary)
        }
    }
    val restante = tarea.dueDate - ahora
    if (restante < 0) {
        Etiqueta(textoRestante(restante), Color.Red, coloresPropios.atrasada)
    } else {
        Etiqueta(textoRestante(restante), colores.secondary)
    }
    val hastaAviso = momentoDelAviso(tarea) - ahora
    when {
        !avisosActivos -> Etiqueta("Avisos desactivados", colores.error, colores.error)
        pospuestaHasta != null -> Etiqueta(textoPospuesta(pospuestaHasta), colores.secondary)
        hastaAviso >= 0 -> Etiqueta(textoAviso(hastaAviso), colores.secondary)
        enResumen -> Etiqueta(AVISO_EN_RESUMEN, colores.secondary)
        else -> Etiqueta(textoAviso(hastaAviso), Color.Green)
    }
}

@Composable
private fun Etiqueta(texto: String, fondo: Color, letra: Color = MaterialTheme.colorScheme.onSurface) = Text(
    text = texto,
    modifier = Modifier.etiqueta(fondo),
    style = MaterialTheme.typography.bodySmall.copy(color = letra),
)

@Composable
private fun Modifier.etiqueta(color: Color): Modifier =
    background(color.copy(alpha = 0.1f), MaterialTheme.shapes.small).padding(horizontal = 6.dp, vertical = 2.dp)
