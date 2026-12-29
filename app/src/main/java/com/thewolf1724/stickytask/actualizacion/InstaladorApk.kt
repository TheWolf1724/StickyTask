// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import com.thewolf1724.stickytask.datos.MarcasLocales
import java.io.File
import java.io.IOException

/** Entrega el APK, ya comprobado, al instalador de Android, que pide la confirmación al usuario. */
object InstaladorApk {

    const val EXTRA_SESION = "sesion"

    fun puedeInstalar(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun instalar(context: Context, apk: File, comprobar: () -> Unit) {
        abandonarSesiones(context)
        val instalador = context.packageManager.packageInstaller
        val parametros = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            // Igual que en WolfReader: se pide actualizar sin confirmación. Si Android la exige, la pide él.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = try {
            instalador.createSession(parametros)
        } catch (_: IOException) {
            throw FalloActualizacion(ErrorActualizacion.ESPACIO)
        }
        try {
            instalador.openSession(id).use { sesion ->
                sesion.openWrite("base.apk", 0, apk.length()).use { salida ->
                    apk.inputStream().use { it.copyTo(salida) }
                    sesion.fsync(salida)
                }
                comprobar()
                MarcasLocales(context).sesionInstalacion = id
                sesion.commit(avisoDeResultado(context, id).intentSender)
            }
        } catch (e: Exception) {
            runCatching { instalador.abandonSession(id) }
            throw if (e is IOException) FalloActualizacion(ErrorActualizacion.ESPACIO) else e
        }
    }

    /** Sesiones propias que quedaron a medias: ocupan espacio y ya no llevan a nada. */
    fun abandonarSesiones(context: Context) {
        // Antes de abandonar: Android responde «cancelada» a las que esperaban confirmación.
        MarcasLocales(context).sesionInstalacion = -1
        val instalador = context.packageManager.packageInstaller
        instalador.mySessions.forEach { runCatching { instalador.abandonSession(it.sessionId) } }
    }

    /** Mutable porque Android añade el resultado al Intent; va dirigido a un receptor propio y no exportado. */
    private fun avisoDeResultado(context: Context, id: Int): PendingIntent {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            context,
            id,
            Intent(context, InstalacionReceiver::class.java).putExtra(EXTRA_SESION, id),
            PendingIntent.FLAG_UPDATE_CURRENT or mutable,
        )
    }

    /** null si no es un fallo que haya que explicar (el usuario ha dicho que no). */
    fun errorDe(estado: Int): ErrorActualizacion? = when (estado) {
        PackageInstaller.STATUS_FAILURE_ABORTED -> null
        PackageInstaller.STATUS_FAILURE_CONFLICT -> ErrorActualizacion.FIRMA
        PackageInstaller.STATUS_FAILURE_STORAGE -> ErrorActualizacion.ESPACIO
        PackageInstaller.STATUS_FAILURE_INVALID -> ErrorActualizacion.VERIFICACION
        else -> ErrorActualizacion.INSTALACION
    }
}
