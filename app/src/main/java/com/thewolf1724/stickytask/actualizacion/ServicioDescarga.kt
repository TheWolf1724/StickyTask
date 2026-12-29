// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Descarga en primer plano, para que no se corte al salir de la aplicación. */
class ServicioDescarga : Service() {

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACCION_CANCELAR) {
            ControlActualizacion.descargaCancelada()
            alcance.coroutineContext.cancelChildren()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val descarga = ControlActualizacion.fase.value as? Fase.Descargando
        val nueva = descarga?.nueva
        try {
            // Android exige pasar a primer plano aunque ya no haya nada que descargar.
            ServiceCompat.startForeground(
                this,
                AvisosActualizacion.ID_PROGRESO,
                AvisosActualizacion.progreso(this, nueva?.version, 0),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } catch (e: RuntimeException) {
            Log.w(REGISTRO, "Android no deja descargar en primer plano", e)
            ControlActualizacion.fallo(this, ErrorActualizacion.INSTALACION, descarga?.intento)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (descarga == null) stopSelf(startId) else descargar(descarga.nueva, descarga.intento, startId)
        return START_NOT_STICKY
    }

    private fun descargar(nueva: ResultadoActualizacion.HayNueva, intento: Int, startId: Int) = alcance.launch {
        try {
            atender(this@ServicioDescarga, intento) {
                val cliente = Actualizador.cliente()
                val gestor = GestorDescarga(GestorDescarga.carpeta(cacheDir), cliente)
                // Una descarga recién cancelada puede tardar unos segundos en soltar el fichero.
                val apk = unaSola.withLock {
                    gestor.descargar(nueva.apk, { ensureActive() }, avisarProgreso(nueva, intento))
                }
                VerificacionApk.comprobar(this@ServicioDescarga, apk)?.let { error ->
                    apk.delete()
                    throw FalloActualizacion(error)
                }
                ensureActive()
                if (ControlActualizacion.pasarAInstalar(intento)) {
                    InstaladorApk.instalar(this@ServicioDescarga, apk) { ensureActive() }
                }
            }
        } finally {
            stopSelf(startId)
        }
    }

    /** La pantalla se refresca cuatro veces por segundo y la notificación, una. */
    private fun avisarProgreso(nueva: ResultadoActualizacion.HayNueva, intento: Int): (Long) -> Unit {
        var pantalla = 0L
        var notificacion = 0L
        return { bytes ->
            val ahora = SystemClock.elapsedRealtime()
            if (ahora - pantalla >= 250) {
                pantalla = ahora
                ControlActualizacion.progreso(intento, bytes)
            }
            if (ahora - notificacion >= 1_000) {
                notificacion = ahora
                val porcentaje = (bytes * 100 / nueva.apk.tamano).toInt()
                AvisosActualizacion.actualizarProgreso(
                    this, AvisosActualizacion.progreso(this, nueva.version, porcentaje),
                )
            }
        }
    }

    /** Android 15 limita el tiempo de este tipo de servicio: lo descargado se conserva. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        (ControlActualizacion.fase.value as? Fase.Descargando)?.let {
            ControlActualizacion.fallo(this, ErrorActualizacion.TIEMPO, it.intento)
        }
        alcance.coroutineContext.cancelChildren()
        stopSelf()
    }

    override fun onDestroy() {
        alcance.cancel()
        super.onDestroy()
    }

    companion object {
        private const val REGISTRO = "ServicioDescarga"
        private const val ACCION_CANCELAR = "com.thewolf1724.stickytask.CANCELAR_DESCARGA"
        private val unaSola = Mutex()

        /**
         * Ejecuta [trabajo] y traduce sus fallos. Cancelado, lo que falle después (una lectura que vence
         * con la red parada) no es un error: solo se deshace la fase.
         */
        internal suspend fun atender(context: Context, intento: Int, trabajo: suspend CoroutineScope.() -> Unit) {
            try {
                coroutineScope(trabajo)
            } catch (e: Exception) {
                if (e is CancellationException || !currentCoroutineContext().isActive) {
                    ControlActualizacion.abortada(intento)
                    currentCoroutineContext().ensureActive()
                    throw e
                }
                if (e !is FalloActualizacion) Log.w(REGISTRO, "No se pudo instalar", e)
                val error = (e as? FalloActualizacion)?.error ?: ErrorActualizacion.INSTALACION
                ControlActualizacion.fallo(context, error, intento)
            }
        }

        fun cancelacion(context: Context): Intent =
            Intent(context, ServicioDescarga::class.java).setAction(ACCION_CANCELAR)
    }
}
