// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.avisos

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import com.thewolf1724.stickytask.MainActivity
import com.thewolf1724.stickytask.R
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Task
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Lo que se puede hacer con una tarea desde su notificación. */
enum class AccionTarea(val boton: String, val pregunta: String) {
    HECHA("Hecha", "¿Marcar como hecha?"),
    POSPONER("Posponer", "¿Posponer el aviso 1 hora?"),
}

/** [token]: el instante, en tiempo desde el arranque, hasta el que se puede confirmar. Distingue cada petición. */
class Confirmacion(val accion: AccionTarea, val token: Long)

object Notificaciones {

    private const val CANAL = "task_reminders_channel"

    // Distingue estas notificaciones de las del actualizador, que podrían coincidir en número.
    private const val ETIQUETA = "tarea"
    private const val EXTRA_CONFIRMACION = "confirmacion"
    private const val ETIQUETA_RESUMEN = "resumen"

    /** Ninguna tarea tiene este número: la base de datos empieza en 1. */
    private const val ID_RESUMEN = 0L

    /** false si el usuario ha desactivado las notificaciones de la aplicación o el canal de las tareas. */
    fun activas(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val canal = context.getSystemService(NotificationManager::class.java).getNotificationChannel(CANAL)
        return canal == null || canal.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun crearCanal(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(CANAL, "Recordatorios de tareas", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Notificaciones persistentes para tareas pendientes"
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    /**
     * Notificación fija (no se puede borrar donde Android lo respeta). En las versiones que sí dejan
     * deslizarla, el deleteIntent avisa a [NotificationDismissedReceiver], que la vuelve a enviar.
     *
     * Los botones se ven al desplegarla. Con [confirmar] pregunta antes de hacer lo que se ha pulsado; al
     * publicarla otra vez sin ello, por lo que sea, vuelven los normales.
     */
    @SuppressLint("MissingPermission") // Lo comprueba permitidas().
    fun mostrar(context: Context, task: Task, enSilencio: Boolean, confirmar: Confirmacion? = null) {
        if (!permitidas(context)) return
        val fecha = if (task.sinFecha) {
            "Sin fecha"
        } else {
            SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.forLanguageTag("es-ES")).format(Date(task.dueDate))
        }
        val descripcion = task.description?.takeUnless { it.isBlank() } ?: "No hay descripción"

        val elegir = confirmar?.accion == AccionTarea.POSPONER &&
            MarcasLocales(context).activa(Funcion.ELEGIR_POSPONER)
        val texto = if (elegir) "¿Cuánto posponer el aviso?" else confirmar?.accion?.pregunta ?: fecha
        val ampliado = if (confirmar == null) "$fecha\n\n$descripcion" else "$texto\n\n$fecha"
        val notificacion = base(context, task.id, task.title.ifBlank { "Sin Título" }, texto, ampliado)
            // Grupo propio: sin él, Android juntaría varias en una y se moverían de sitio al pulsar un botón.
            .setGroup("tarea_${task.id}")
            // Al actualizarla conserva su hora: con una nueva, cambiaría de sitio en el panel al pulsar un botón.
            .setWhen(visible(context, task.id)?.`when` ?: System.currentTimeMillis())
        // Sin setAuthenticationRequired: cierra el panel de notificaciones al pulsar, y no hace falta porque
        // la notificación no sale en la pantalla de bloqueo.
        if (confirmar == null) {
            for (accion in AccionTarea.entries) {
                notificacion.addAction(0, accion.boton, boton(context, AccionesReceiver.PEDIR + accion.name, task.id))
            }
        } else {
            val token = confirmar.token
            notificacion.addExtras(bundleOf(EXTRA_CONFIRMACION to token))
            if (elegir) {
                // Android solo enseña tres botones: elegir ya confirma y, si no se elige, vuelven los de antes.
                for (plazo in Plazo.entries) {
                    val intent = boton(context, AccionesReceiver.PLAZO + plazo.name, task.id, token)
                    notificacion.addAction(0, plazo.boton, intent)
                }
            } else {
                val si = boton(context, AccionesReceiver.CONFIRMAR + confirmar.accion.name, task.id, token)
                notificacion.addAction(0, "Confirmar", si)
                    .addAction(0, "Cancelar", boton(context, AccionesReceiver.CANCELAR, task.id, token))
            }
        }
        if (enSilencio) {
            notificacion.setSilent(true)
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            // Antes de Android 8 no hay canales: el sonido va en la propia notificación.
            notificacion.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
        }
        NotificationManagerCompat.from(context).notify(ETIQUETA, task.id.toInt(), notificacion.build())
    }

    /** La acción distingue el botón y el número, la tarea: ningún PendingIntent coincide con otro. */
    private fun boton(context: Context, accion: String, id: Long, token: Long = 0): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            id.toInt(),
            Intent(context, AccionesReceiver::class.java).setAction(accion)
                .putExtra(GestorAvisos.EXTRA_TASK_ID, id)
                .putExtra(GestorAvisos.EXTRA_TOKEN, token),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Para la alarma que repone los botones si no se contesta. */
    fun caducidad(context: Context, id: Long, token: Long): PendingIntent =
        boton(context, AccionesReceiver.CADUCAR, id, token)

    /** Para la alarma que quita del widget la confirmación sin contestar. */
    fun caducidadWidget(context: Context): PendingIntent = boton(context, AccionesReceiver.WIDGET_CADUCAR, 0)

    /**
     * Token de lo que pregunta ahora la notificación de la tarea; null si no pregunta nada. Lo guarda la propia
     * notificación, así que vale aunque el proceso haya muerto.
     */
    fun confirmacionVigente(context: Context, id: Long): Long? =
        visible(context, id)?.extras?.getLong(EXTRA_CONFIRMACION)?.takeIf { it != 0L }

    private fun visible(context: Context, id: Long): Notification? =
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .find { it.tag == ETIQUETA && it.id == id.toInt() }?.notification

    /** Una sola notificación, sin sonido, por las [cuantas] que no caben; con 0 se retira. */
    @SuppressLint("MissingPermission") // Lo comprueba permitidas().
    fun resumir(context: Context, cuantas: Int) {
        val gestor = NotificationManagerCompat.from(context)
        if (cuantas == 0) return gestor.cancel(ETIQUETA_RESUMEN, ID_RESUMEN.toInt())
        if (!permitidas(context)) return
        val titulo = if (cuantas == 1) "Y 1 tarea más con aviso" else "Y $cuantas tareas más con aviso"
        val texto = "Android limita las notificaciones a la vista. Toca para ver todas tus tareas."
        val notificacion = base(context, ID_RESUMEN, titulo, texto, texto)
            .setGroup(ETIQUETA_RESUMEN).setSilent(true).build()
        gestor.notify(ETIQUETA_RESUMEN, ID_RESUMEN.toInt(), notificacion)
    }

    private fun permitidas(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    private fun base(context: Context, id: Long, titulo: String, texto: String, ampliado: String): NotificationCompat.Builder {
        val codigo = id.toInt()
        val banderas = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val borrada = Intent(context, NotificationDismissedReceiver::class.java)
            .putExtra(GestorAvisos.EXTRA_TASK_ID, id)
        return NotificationCompat.Builder(context, CANAL)
            .setContentTitle(titulo)
            .setSmallIcon(R.drawable.tarea_pendiente)
            .setColor(ContextCompat.getColor(context, R.color.logo))
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(ampliado))
            .setContentIntent(PendingIntent.getActivity(context, codigo, MainActivity.abrir(context), banderas))
            .setDeleteIntent(PendingIntent.getBroadcast(context, codigo, borrada, banderas))
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            // No aparece en la pantalla de bloqueo.
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
    }

    fun quitar(context: Context, codigo: Int) = NotificationManagerCompat.from(context).cancel(ETIQUETA, codigo)

    fun resumenVisible(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.tag == ETIQUETA_RESUMEN }

    fun idsVisibles(context: Context): List<Int> =
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .filter { it.tag == ETIQUETA }.map { it.id }
}
