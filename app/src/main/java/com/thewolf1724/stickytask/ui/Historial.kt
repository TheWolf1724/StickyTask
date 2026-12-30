// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date

/** Las veces que se ha hecho una tarea repetitiva, de la última a la primera. */
@Composable
fun DialogoHistorial(titulo: String, veces: List<Long>, formato: SimpleDateFormat, onCerrar: () -> Unit) =
    AlertDialog(
        onDismissRequest = onCerrar,
        confirmButton = { TextButton(onClick = onCerrar) { Text("Cerrar") } },
        title = { Text("Historial de «$titulo»") },
        text = {
            if (veces.isEmpty()) {
                Text("Aún no se ha marcado como hecha.")
            } else {
                LazyColumn {
                    items(veces) { Text("Hecha el " + formato.format(Date(it)), Modifier.padding(vertical = 4.dp)) }
                }
            }
        },
    )
