// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui.guia

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.thewolf1724.stickytask.actualizacion.InstaladorApk
import com.thewolf1724.stickytask.avisos.Notificaciones
import com.thewolf1724.stickytask.ui.Permisos
import kotlinx.coroutines.launch

/**
 * Guía del primer arranque. [repetida]: se ha abierto desde el menú y Atrás la cierra;
 * la primera vez, Atrás en la primera página sale de la aplicación.
 */
@Composable
fun GuiaScreen(repetida: Boolean, onNotificaciones: () -> Unit, onTerminar: () -> Unit) {
    val context = LocalContext.current
    val actividad = LocalActivity.current
    val alcance = rememberCoroutineScope()
    // Se decide una vez: conceder un permiso no debe quitar la página que se está viendo.
    val nombres = rememberSaveable {
        ArrayList(
            paginasGuia(Build.VERSION.SDK_INT, !Permisos.alarmasExactas(context), conActualizador = true)
                .map { it.name },
        )
    }
    val paginas = remember(nombres) { nombres.map(PaginaGuia::valueOf) }
    val pager = rememberPagerState { paginas.size }

    var concedidos by remember { mutableStateOf(permisosConcedidos(context)) }
    // Con el permiso ya dado, lo que esté bloqueado (la aplicación o el canal) solo se abre en Ajustes.
    var permisoDado by remember { mutableStateOf(permisoNotificaciones(context)) }
    LifecycleResumeEffect(Unit) {
        concedidos = permisosConcedidos(context)
        permisoDado = permisoNotificaciones(context)
        onPauseOrDispose { }
    }

    // Tras dos negativas Android ya no vuelve a preguntar: solo queda Ajustes.
    var sinPregunta by rememberSaveable { mutableStateOf(false) }
    val pedirNotificaciones = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si ->
        concedidos = permisosConcedidos(context)
        permisoDado = si
        if (si) onNotificaciones()
        sinPregunta = !si && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            actividad?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == false
    }

    BackHandler(enabled = repetida || pager.currentPage > 0) {
        if (pager.currentPage > 0) {
            alcance.launch { pager.animateScrollToPage(pager.currentPage - 1) }
        } else {
            onTerminar()
        }
    }

    PantallaGuia(
        paginas = paginas,
        pager = pager,
        concedidos = concedidos,
        notificacionesEnAjustes = sinPregunta || permisoDado ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU,
        onConceder = { pagina ->
            when (pagina) {
                PaginaGuia.NOTIFICACIONES ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !sinPregunta &&
                        !permisoNotificaciones(context)
                    ) {
                        pedirNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        Permisos.abrirNotificaciones(context)
                    }
                PaginaGuia.ALARMAS -> Permisos.abrirAlarmas(context)
                PaginaGuia.BATERIA -> Permisos.abrirBateria(context)
                PaginaGuia.INSTALAR -> Permisos.abrirInstalacion(context)
                else -> Unit
            }
        },
        onIrA = { alcance.launch { pager.animateScrollToPage(it) } },
        onTerminar = onTerminar,
    )
}

private fun permisoNotificaciones(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun permisosConcedidos(context: Context): Set<PaginaGuia> = buildSet {
    if (Notificaciones.activas(context)) add(PaginaGuia.NOTIFICACIONES)
    if (Permisos.alarmasExactas(context)) add(PaginaGuia.ALARMAS)
    if (Permisos.sinRestriccionDeBateria(context)) add(PaginaGuia.BATERIA)
    if (InstaladorApk.puedeInstalar(context)) add(PaginaGuia.INSTALAR)
}
