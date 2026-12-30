// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.thewolf1724.stickytask.datos.Registro

@Composable
fun DialogoFallo(mensaje: String, onCerrar: () -> Unit) = AlertDialog(
    onDismissRequest = onCerrar,
    confirmButton = { TextButton(onClick = onCerrar) { Text("Entendido") } },
    title = { Text("No se ha podido completar") },
    text = { Text(mensaje, modifier = Modifier.verticalScroll(rememberScrollState())) },
)

@Composable
fun DialogoBaseDanada(onImportar: () -> Unit, onEntendido: () -> Unit) = AlertDialog(
    // Solo se cierra con un botón: hasta entonces la copia automática está en pausa.
    onDismissRequest = {},
    confirmButton = { TextButton(onClick = onImportar) { Text("Importar una copia") } },
    dismissButton = { TextButton(onClick = onEntendido) { Text("Entendido") } },
    title = { Text("Las tareas estaban dañadas") },
    text = {
        Text(
            "No se han podido recuperar y la lista empieza de cero. Importa tu última copia para volver a " +
                "tenerlas. La copia automática queda en pausa hasta que cierres este aviso.",
            modifier = Modifier.verticalScroll(rememberScrollState()),
        )
    },
)

/** Lo apuntado, para verlo, mandarlo o borrarlo. */
@Composable
fun DialogoRegistro(onCerrar: () -> Unit) {
    val context = LocalContext.current
    var texto by remember { mutableStateOf(Registro.leer().takeLast(MAXIMO)) }
    AlertDialog(
        onDismissRequest = onCerrar,
        confirmButton = { TextButton(onClick = onCerrar) { Text("Cerrar") } },
        dismissButton = {
            if (texto.isNotEmpty()) {
                Column {
                    TextButton(onClick = { compartir(context, texto) }) { Text("Compartir") }
                    TextButton(onClick = {
                        Registro.borrar()
                        texto = ""
                    }) { Text("Vaciar registro") }
                }
            }
        },
        title = { Text("Registro de errores") },
        text = {
            Text(
                texto.ifEmpty { "No se ha apuntado ningún error." },
                modifier = Modifier.verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodySmall,
            )
        },
    )
}

private fun compartir(context: Context, texto: String) {
    val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
    try {
        context.startActivity(Intent.createChooser(envio, "Compartir el registro"))
    } catch (e: RuntimeException) {
        Registro.error("No se pudo compartir el registro", e)
        Avisador.mostrar(context, "No hay con qué compartirlo")
    }
}

/** Android no deja pasar textos grandes de una aplicación a otra. */
private const val MAXIMO = 60_000
