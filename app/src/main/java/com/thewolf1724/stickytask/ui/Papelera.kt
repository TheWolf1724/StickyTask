// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thewolf1724.stickytask.datos.Task

/** Lo que se ha eliminado. Borrar del todo, una o todas, se pregunta antes. */
@Composable
fun DialogoPapelera(
    tareas: List<Task>,
    onRestaurar: (Task) -> Unit,
    onBorrar: (Task) -> Unit,
    onVaciar: () -> Unit,
    onCerrar: () -> Unit,
) {
    // null: sin preguntar; 0: vaciar; otro: el id de la que se va a borrar.
    var porBorrar by rememberSaveable { mutableStateOf<Long?>(null) }
    AlertDialog(
        onDismissRequest = onCerrar,
        confirmButton = { TextButton(onClick = onCerrar) { Text("Cerrar") } },
        dismissButton = {
            if (tareas.isNotEmpty()) TextButton(onClick = { porBorrar = 0 }) { Text("Vaciar") }
        },
        title = { Text("Papelera") },
        text = {
            Column {
                Text(
                    if (tareas.isEmpty()) "No hay nada." else "Se borran solas a los 30 días.",
                    style = MaterialTheme.typography.bodySmall,
                )
                LazyColumn {
                    items(tareas, key = { it.id }) { tarea ->
                        Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Text(tarea.title, style = MaterialTheme.typography.titleSmall)
                            Row(modifier = Modifier.align(Alignment.End)) {
                                TextButton(
                                    onClick = { onRestaurar(tarea) },
                                    modifier = Modifier.diceSobre("Recuperar", tarea.title),
                                ) { Text("Recuperar") }
                                TextButton(
                                    onClick = { porBorrar = tarea.id },
                                    modifier = Modifier.diceSobre("Borrar", tarea.title),
                                ) { Text("Borrar") }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
    )
    porBorrar?.let { id ->
        DialogoBorrar(
            onConfirmar = {
                if (id == 0L) onVaciar() else tareas.find { it.id == id }?.let(onBorrar)
                porBorrar = null
            },
            onCancelar = { porBorrar = null },
            pregunta = if (id == 0L) {
                "¿Borrar para siempre todo lo que hay en la papelera?"
            } else {
                "¿Borrar esta tarea para siempre?"
            },
        )
    }
}
