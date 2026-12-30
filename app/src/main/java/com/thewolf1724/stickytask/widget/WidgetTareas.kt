// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.thewolf1724.stickytask.MainActivity
import com.thewolf1724.stickytask.R
import com.thewolf1724.stickytask.atajos.Borrador
import com.thewolf1724.stickytask.avisos.AccionesReceiver
import com.thewolf1724.stickytask.avisos.GestorAvisos
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Task
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Las próximas tareas en la pantalla de inicio. Solo enseña título y fecha, que no cambian con el paso del
 * tiempo: así no hace falta despertar el móvil para mantenerlo al día.
 */
class WidgetTareas : AppWidgetProvider() {

    override fun onUpdate(context: Context, gestor: AppWidgetManager, ids: IntArray) {
        val pendiente = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                GestorAvisos.pintarWidget(context)
            } catch (e: Exception) {
                Log.e("WidgetTareas", "No se ha podido actualizar", e)
            } finally {
                pendiente?.finish()
            }
        }
    }

    companion object {
        private val FILAS = intArrayOf(R.id.fila1, R.id.fila2, R.id.fila3, R.id.fila4, R.id.fila5)
        private val RENGLONES =
            intArrayOf(R.id.renglon1, R.id.renglon2, R.id.renglon3, R.id.renglon4, R.id.renglon5)
        private val BOTONES = intArrayOf(R.id.hecha1, R.id.hecha2, R.id.hecha3, R.id.hecha4, R.id.hecha5)

        /** [pendientes] viene ordenada por vencimiento. Un fallo aquí no puede estropear los avisos. */
        fun actualizar(context: Context, pendientes: List<Task>) {
            try {
                val gestor = AppWidgetManager.getInstance(context) ?: return
                val ids = gestor.getAppWidgetIds(ComponentName(context, WidgetTareas::class.java))
                if (ids.isEmpty()) return
                gestor.updateAppWidget(ids, vista(context, pendientes))
            } catch (e: RuntimeException) {
                Log.e("WidgetTareas", "No se ha podido actualizar", e)
            }
        }

        fun vista(context: Context, pendientes: List<Task>): RemoteViews {
            val vista = RemoteViews(context.packageName, R.layout.widget_tareas)
            val marcas = MarcasLocales(context)
            val activo = marcas.activa(Funcion.WIDGET)
            val completar = marcas.activa(Funcion.WIDGET_HECHA)
            val pedida = marcas.porConfirmar
                ?.takeIf { it.vigente(SystemClock.elapsedRealtime(), GestorAvisos.PLAZO_CONFIRMAR) }
            val formato = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
            FILAS.forEachIndexed { i, fila ->
                val tarea = pendientes.getOrNull(i)?.takeIf { activo }
                val visible = if (tarea == null) View.GONE else View.VISIBLE
                vista.setViewVisibility(RENGLONES[i], visible)
                vista.setViewVisibility(fila, visible)
                vista.setViewVisibility(BOTONES[i], if (tarea != null && completar) View.VISIBLE else View.GONE)
                if (tarea != null) {
                    val cuando = if (tarea.sinFecha) {
                        context.getString(R.string.widget_sin_fecha)
                    } else {
                        formato.format(Date(tarea.dueDate))
                    }
                    vista.setTextViewText(fila, cuando + "  " + tarea.title)
                    val boton = if (pedida?.id == tarea.id) R.string.widget_confirmar else R.string.widget_hecha
                    vista.setTextViewText(BOTONES[i], context.getString(boton))
                    if (completar) vista.setOnClickPendingIntent(BOTONES[i], hecha(context, tarea))
                }
            }
            val mensaje = when {
                !activo -> R.string.widget_desactivado
                pendientes.isEmpty() -> R.string.widget_vacio
                else -> 0
            }
            vista.setViewVisibility(R.id.widget_mensaje, if (mensaje == 0) View.GONE else View.VISIBLE)
            if (mensaje != 0) vista.setTextViewText(R.id.widget_mensaje, context.getString(mensaje))
            vista.setViewVisibility(R.id.widget_nueva, if (activo) View.VISIBLE else View.GONE)

            val banderas = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val abrir = PendingIntent.getActivity(context, 0, MainActivity.abrir(context), banderas)
            vista.setOnClickPendingIntent(R.id.widget_raiz, abrir)
            val nueva = PendingIntent.getActivity(context, 0, MainActivity.nueva(context, Borrador()), banderas)
            vista.setOnClickPendingIntent(R.id.widget_nueva, nueva)
            return vista
        }

        /** La dirección distingue los botones: dos tareas nunca comparten PendingIntent. */
        private fun hecha(context: Context, tarea: Task): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AccionesReceiver::class.java)
                .setAction(AccionesReceiver.WIDGET_HECHA)
                .setData(Uri.parse("stickytask://widget/${tarea.id}"))
                .putExtra(GestorAvisos.EXTRA_TASK_ID, tarea.id)
                .putExtra(GestorAvisos.EXTRA_TOKEN, tarea.dueDate),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
