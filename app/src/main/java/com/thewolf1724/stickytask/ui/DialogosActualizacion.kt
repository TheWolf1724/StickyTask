// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thewolf1724.stickytask.actualizacion.Actualizador
import com.thewolf1724.stickytask.actualizacion.ControlActualizacion
import com.thewolf1724.stickytask.actualizacion.Fase

/** Diálogo que corresponde a cada fase de la actualización; ninguno si no hay nada que enseñar. */
@Composable
fun DialogosActualizacion(fase: Fase) {
    val context = LocalContext.current
    DialogosActualizacion(
        fase = fase,
        redDePago = remember(fase is Fase.Disponible) { redDePago(context) },
        onInstalar = { ControlActualizacion.instalar(context) },
        onOmitir = { ControlActualizacion.omitir(context) },
        onAjustes = {
            ControlActualizacion.volverAOfrecer()
            Permisos.abrirInstalacion(context)
        },
        onCancelar = { ControlActualizacion.cancelar(context) },
        onOcultar = ControlActualizacion::ocultar,
        onConfirmar = { ControlActualizacion.confirmar(context) },
        onDesistir = { ControlActualizacion.cancelarInstalacion(context) },
        onCerrar = { ControlActualizacion.cerrar(context) },
    )
}

@Composable
fun DialogosActualizacion(
    fase: Fase,
    redDePago: Boolean,
    onInstalar: () -> Unit = {},
    onOmitir: () -> Unit = {},
    onAjustes: () -> Unit = {},
    onCancelar: () -> Unit = {},
    onOcultar: () -> Unit = {},
    onConfirmar: () -> Unit = {},
    onDesistir: () -> Unit = {},
    onCerrar: () -> Unit = {},
) {
    val context = LocalContext.current
    when (fase) {
        Fase.Inactiva, is Fase.Buscando -> Unit

        is Fase.Disponible -> Dialogo(
            titulo = "Versión ${fase.nueva.version} disponible",
            aceptar = "Instalar" to onInstalar,
            rechazar = "Omitir" to onOmitir,
            onCerrar = onCerrar,
        ) {
            Text(fase.nueva.notas.ifBlank { "Esta versión no trae notas." })
            Text("Descarga: ${tamano(context, fase.nueva.apk.tamano)}", modifier = Modifier.padding(top = 16.dp))
            if (redDePago) {
                Text(
                    "Estás usando una conexión de uso medido: la descarga puede gastar tus datos.",
                    modifier = Modifier.padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        is Fase.FaltaPermiso -> Dialogo(
            titulo = "Falta un permiso",
            aceptar = "Abrir ajustes" to onAjustes,
            rechazar = "Cancelar" to onCerrar,
            onCerrar = onCerrar,
        ) {
            Text("Para instalar la versión ${fase.nueva.version}, permite que Sticky Task instale aplicaciones y vuelve aquí.")
        }

        is Fase.Descargando -> if (!fase.oculta) {
            val total = fase.nueva.apk.tamano
            Dialogo(
                titulo = "Descargando la versión ${fase.nueva.version}",
                aceptar = "Ocultar" to onOcultar,
                rechazar = "Cancelar" to onCancelar,
                onCerrar = onOcultar,
            ) {
                LinearProgressIndicator(
                    progress = { fase.bytes.toFloat() / total },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                Text("${tamano(context, fase.bytes)} de ${tamano(context, total)}")
            }
        }

        is Fase.Instalando -> if (!fase.oculta) {
            val falta = fase.confirmacion != null
            Dialogo(
                titulo = "Instalando la versión ${fase.version}",
                aceptar = if (falta) "Confirmar" to onConfirmar else "Cerrar" to onOcultar,
                rechazar = if (falta) "Cancelar" to onDesistir else null,
                onCerrar = onOcultar,
            ) {
                Text("Android te pedirá que confirmes. La aplicación se cerrará al terminar; tus tareas se conservan.")
                if (falta) {
                    Text("Si no ves la petición, pulsa «Confirmar».", modifier = Modifier.padding(top = 8.dp))
                }
                // Play Protect puede detener la instalación sin que Android llegue a responder.
                Text("Si no termina, instálala a mano desde la página de descargas.", modifier = Modifier.padding(top = 8.dp))
                TextButton(onClick = { abrirDescargas(context) }) { Text("Abrir descargas") }
            }
        }

        is Fase.Error -> Dialogo(
            titulo = "No se ha podido actualizar",
            aceptar = "Cerrar" to onCerrar,
            onCerrar = onCerrar,
        ) {
            Text(fase.error.mensaje + ".")
        }
    }
}

@Composable
private fun Dialogo(
    titulo: String,
    aceptar: Pair<String, () -> Unit>,
    rechazar: Pair<String, () -> Unit>? = null,
    onCerrar: () -> Unit,
    contenido: @Composable () -> Unit,
) = AlertDialog(
    onDismissRequest = onCerrar,
    confirmButton = { TextButton(onClick = aceptar.second) { Text(aceptar.first) } },
    dismissButton = rechazar?.let { { TextButton(onClick = it.second) { Text(it.first) } } },
    title = { Text(titulo) },
    text = { Column(modifier = Modifier.verticalScroll(rememberScrollState())) { contenido() } },
)

private fun abrirDescargas(context: Context) {
    val pagina = Uri.parse("https://github.com/${Actualizador.REPO}/releases/latest")
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, pagina).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Avisador.mostrar(context, "No hay ningún navegador")
    }
}

private fun tamano(context: Context, bytes: Long): String = Formatter.formatShortFileSize(context, bytes)

private fun redDePago(context: Context): Boolean =
    context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
