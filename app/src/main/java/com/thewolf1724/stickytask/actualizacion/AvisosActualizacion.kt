// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.thewolf1724.stickytask.MainActivity
import com.thewolf1724.stickytask.R

/** Notificaciones del actualizador, en canales propios y sin mezclarse con las de las tareas. */
object AvisosActualizacion {

    const val ID_PROGRESO = 1
    private const val ID_AVISO = 2
    private const val ETIQUETA = "actualizacion"
    private const val CANAL_PROGRESO = "actualizacion_progreso"
    private const val CANAL_AVISOS = "actualizacion_avisos"

    fun crearCanales(context: Context) = NotificationManagerCompat.from(context).createNotificationChannelsCompat(
        listOf(
            NotificationChannelCompat.Builder(CANAL_PROGRESO, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName("Descarga de actualizaciones").setShowBadge(false).build(),
            NotificationChannelCompat.Builder(CANAL_AVISOS, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName("Avisos de actualización").setShowBadge(false).build(),
        ),
    )

    fun progreso(context: Context, version: Version?, porcentaje: Int): Notification {
        val cancelar = PendingIntent.getService(
            context, 0, ServicioDescarga.cancelacion(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return base(context, CANAL_PROGRESO)
            .setContentTitle(if (version == null) "Descargando actualización" else "Descargando la versión $version")
            .setContentText("$porcentaje %")
            .setProgress(100, porcentaje, false)
            .setContentIntent(abrirApp(context))
            .addAction(0, "Cancelar", cancelar)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    fun confirmar(context: Context, confirmacion: Intent) = avisar(
        context, "Actualización lista", "Toca para confirmar la instalación",
        PendingIntent.getActivity(
            context, 1, confirmacion, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ),
    )

    fun error(context: Context, error: ErrorActualizacion) =
        avisar(context, "No se ha podido actualizar", error.mensaje, abrirApp(context))

    fun retirar(context: Context) = NotificationManagerCompat.from(context).cancel(ETIQUETA, ID_AVISO)

    @SuppressLint("MissingPermission") // Sin el permiso, Android descarta la notificación sin más.
    fun actualizarProgreso(context: Context, notificacion: Notification) =
        NotificationManagerCompat.from(context).notify(ID_PROGRESO, notificacion)

    @SuppressLint("MissingPermission")
    private fun avisar(context: Context, titulo: String, texto: String, alTocar: PendingIntent) {
        val notificacion = base(context, CANAL_AVISOS)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setContentIntent(alTocar)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(context).notify(ETIQUETA, ID_AVISO, notificacion)
    }

    private fun base(context: Context, canal: String) = NotificationCompat.Builder(context, canal)
        .setSmallIcon(R.drawable.tarea_pendiente)
        .setColor(ContextCompat.getColor(context, R.color.logo))
        .setOnlyAlertOnce(true)
        .setVisibility(NotificationCompat.VISIBILITY_SECRET)

    private fun abrirApp(context: Context) = PendingIntent.getActivity(
        context, 0,
        MainActivity.abrir(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
