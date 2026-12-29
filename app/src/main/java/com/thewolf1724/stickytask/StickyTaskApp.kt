// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import android.app.Application
import android.util.Log
import com.thewolf1724.stickytask.actualizacion.AvisosActualizacion
import com.thewolf1724.stickytask.avisos.Notificaciones

class StickyTaskApp : Application() {
    override fun onCreate() {
        super.onCreate()
        BANNER.lines().forEach { Log.i("StickyTask", it) }
        Notificaciones.crearCanal(this)
        AvisosActualizacion.crearCanales(this)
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
