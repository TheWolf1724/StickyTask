// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import com.thewolf1724.stickytask.datos.MarcasLocales

/** Resultado que da Android a la instalación. No exportado: solo lo invoca el sistema con nuestro PendingIntent. */
class InstalacionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Las sesiones abandonadas o sustituidas siguen respondiendo: no pueden tocar la actual.
        val sesion = intent.getIntExtra(InstaladorApk.EXTRA_SESION, -1)
        val marcas = MarcasLocales(context)
        if (sesion == -1 || sesion != marcas.sesionInstalacion) return
        when (val estado = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmar = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirmar == null) {
                    ControlActualizacion.fallo(context, ErrorActualizacion.INSTALACION)
                } else {
                    ControlActualizacion.pedirConfirmacion(context, confirmar)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                marcas.sesionInstalacion = -1
                ControlActualizacion.cerrar(context)
            }
            else -> {
                marcas.sesionInstalacion = -1
                ControlActualizacion.instalacionFallida(context, InstaladorApk.errorDe(estado))
            }
        }
    }
}
