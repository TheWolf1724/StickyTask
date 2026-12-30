// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.avisos

import com.thewolf1724.stickytask.ui.Avisador
import android.os.SystemClock
import android.app.PendingIntent
import com.thewolf1724.stickytask.datos.Registro
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.thewolf1724.stickytask.actualizacion.GestorDescarga
import com.thewolf1724.stickytask.datos.CopiaAutomatica
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Llega la hora del aviso de una tarea. */
class TaskReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = revisarTarea(context, intent, Motivo.ALARMA)
}

/** El usuario ha borrado la notificación: si la tarea sigue pendiente, se envía otra. */
class NotificationDismissedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = revisarTarea(context, intent, Motivo.DESCARTADA)
}

/** Botones de la notificación de una tarea: primero se piden y después se confirman. */
class AccionesReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(GestorAvisos.EXTRA_TASK_ID, -1L)
        val token = intent.getLongExtra(GestorAvisos.EXTRA_TOKEN, 0)
        val accion = intent.action ?: return
        if (id == -1L) return
        if (accion == WIDGET_CADUCAR) return enSegundoPlano(context) { GestorAvisos.caducarWidget(context) }
        if (accion == WIDGET_HECHA) {
            // Aquí el «token» es la fecha que enseñaba la fila.
            return enSegundoPlano(context, pulsado = true) {
                var hecha = false
                try {
                    hecha = GestorAvisos.hechaEnWidget(context, id, token)
                } finally {
                    if (hecha) CopiaAutomatica.tras(context)
                }
            }
        }
        val tarea = AccionTarea.entries.find { accion == PEDIR + it.name || accion == CONFIRMAR + it.name }
        val plazo = Plazo.entries.find { accion == PLAZO + it.name }
        // La caducidad de los botones llega sola: si falla, no se le dice nada a nadie.
        enSegundoPlano(context, pulsado = accion != CADUCAR) {
            when {
                plazo != null -> GestorAvisos.confirmar(context, id, AccionTarea.POSPONER, token, plazo)
                tarea == null -> GestorAvisos.descartarConfirmacion(context, id, token)
                accion.startsWith(PEDIR) -> GestorAvisos.pedirConfirmacion(context, id, tarea)
                else -> {
                    try {
                        GestorAvisos.confirmar(context, id, tarea, token)
                    } finally {
                        // Aunque falle el aviso, el cambio puede haberse guardado ya.
                        if (tarea == AccionTarea.HECHA) CopiaAutomatica.tras(context)
                    }
                }
            }
        }
    }

    companion object {
        const val PEDIR = "com.thewolf1724.stickytask.PEDIR_"
        const val CONFIRMAR = "com.thewolf1724.stickytask.CONFIRMAR_"
        const val PLAZO = "com.thewolf1724.stickytask.PLAZO_"
        const val CANCELAR = "com.thewolf1724.stickytask.CANCELAR"
        const val CADUCAR = "com.thewolf1724.stickytask.CADUCAR"
        const val WIDGET_HECHA = "com.thewolf1724.stickytask.WIDGET_HECHA"
        const val WIDGET_CADUCAR = "com.thewolf1724.stickytask.WIDGET_CADUCAR"
    }
}

/**
 * Android pierde las alarmas o las notificaciones al reiniciar, actualizar o cambiar el permiso de alarmas.
 * Al cambiar la hora o la zona, algún aviso puede quedar vencido o dejar de estarlo. Y al bloquear las
 * notificaciones las retira: cuando el usuario las vuelve a permitir, hay que enviarlas otra vez.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val intento = intent.getIntExtra(EXTRA_INTENTO, 0)
        val motivo = when (intent.action) {
            // Suena: el aviso que falló no llegó a sonar, y lo que ya está a la vista no repite.
            REINTENTAR -> Motivo.REINICIO
            // Las notificaciones que ya estén a la vista no vuelven a sonar (setOnlyAlertOnce).
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> Motivo.REINICIO
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> Motivo.APERTURA
            NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED,
            NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED -> {
                if (intent.getBooleanExtra(NotificationManager.EXTRA_BLOCKED_STATE, false)) return
                Motivo.APERTURA
            }
            else -> return
        }
        enSegundoPlano(context, intento) {
            // Recién actualizada, el APK descargado ya no hace falta.
            if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                GestorDescarga.carpeta(context.cacheDir).deleteRecursively()
            }
            GestorAvisos.revisarTodas(context, motivo)
        }
    }

    companion object {
        const val REINTENTAR = "com.thewolf1724.stickytask.REINTENTAR"
        const val EXTRA_INTENTO = "intento"
    }
}

private fun BroadcastReceiver.revisarTarea(context: Context, intent: Intent, motivo: Motivo) {
    val id = intent.getLongExtra(GestorAvisos.EXTRA_TASK_ID, -1L)
    if (id != -1L) enSegundoPlano(context) { GestorAvisos.revisar(context, id, motivo) }
}

/** goAsync mantiene vivo el proceso hasta que termina el trabajo. */
private fun BroadcastReceiver.enSegundoPlano(
    context: Context,
    intento: Int = 0,
    pulsado: Boolean = false,
    trabajo: suspend () -> Unit,
) {
    val pendiente = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            withTimeout(9_000) { trabajo() }
        } catch (e: Exception) {
            Registro.error("No se pudo revisar el aviso", e)
            if (pulsado) Avisador.mostrar(context, "Algo ha fallado. Abre Sticky Task y comprueba la tarea")
            reintentar(context, intento + 1)
        } finally {
            pendiente.finish()
        }
    }
}

/** Sin esto, un fallo al reiniciar dejaría sin alarmas hasta abrir la aplicación. Tres intentos y no más. */
internal fun reintentar(context: Context, intento: Int) {
    val espera = ESPERAS.getOrNull(intento - 1) ?: return
    try {
        val pedido = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, BootReceiver::class.java)
                .setAction(BootReceiver.REINTENTAR)
                .putExtra(BootReceiver.EXTRA_INTENTO, intento),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + espera, pedido)
    } catch (e: RuntimeException) {
        Registro.error("No se pudo programar el reintento", e)
    }
}

private val ESPERAS = listOf(60_000L, 5 * 60_000L, 15 * 60_000L)
