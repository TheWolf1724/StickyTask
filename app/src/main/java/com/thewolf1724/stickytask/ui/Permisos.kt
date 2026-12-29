// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/** Estado de los permisos y las pantallas del sistema donde se conceden. */
object Permisos {

    fun alarmasExactas(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun sinRestriccionDeBateria(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    fun abrirNotificaciones(context: Context) = abrir(
        context,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            ficha(context)
        },
    )

    fun abrirAlarmas(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        abrir(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, paquete(context)))
    }

    @SuppressLint("BatteryLife") // La aplicación consiste en avisar a su hora.
    fun abrirBateria(context: Context) =
        abrir(context, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, paquete(context)))

    fun abrirInstalacion(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        abrir(context, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, paquete(context)))
    }

    /** Hay móviles sin alguna de estas pantallas: entonces se abre la ficha de la aplicación. */
    private fun abrir(context: Context, pantalla: Intent) {
        for (intent in listOf(pantalla, ficha(context))) {
            try {
                context.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                continue
            }
        }
        Avisador.mostrar(context, "Este móvil no ofrece esa pantalla de Ajustes")
    }

    private fun ficha(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, paquete(context))

    private fun paquete(context: Context) = Uri.fromParts("package", context.packageName, null)
}
