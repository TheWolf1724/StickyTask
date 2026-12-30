// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import com.thewolf1724.stickytask.datos.Registro
import android.app.Application
import android.util.Log
import com.thewolf1724.stickytask.actualizacion.AvisosActualizacion
import com.thewolf1724.stickytask.atajos.aplicarComponente
import com.thewolf1724.stickytask.avisos.Notificaciones
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.MarcasLocales

class StickyTaskApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Registro.iniciar(this)
        BANNER.lines().forEach { Log.i("StickyTask", it) }
        // Si algún fabricante rechaza un paso, los demás y los avisos tienen que seguir.
        paso("Canal de avisos") { Notificaciones.crearCanal(this) }
        paso("Canales de actualización") { AvisosActualizacion.crearCanales(this) }
        // Al borrar los datos vuelven los ajustes de fábrica, pero Android recuerda lo desactivado.
        paso("Funciones de fuera de la aplicación") {
            val marcas = MarcasLocales(this)
            Funcion.entries.forEach { aplicarComponente(this, it, marcas.activa(it)) }
        }
    }

    private fun paso(donde: String, accion: () -> Unit) {
        try {
            accion()
        } catch (e: RuntimeException) {
            Registro.error(donde, e)
        }
    }

    private companion object {
        val BANNER = """
            ╔══════════════════════════════════════════════════════╗
            ║                                                      ║
            ║                S T I C K Y   T A S K                 ║
            ║                    by TheWolf1724                    ║
            ║                                                      ║
            ╚══════════════════════════════════════════════════════╝
        """.trimIndent()
    }
}
