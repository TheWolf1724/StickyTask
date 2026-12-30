// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.atajos

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.thewolf1724.stickytask.datos.Funcion

/** Las funciones que viven fuera de la aplicación desaparecen de Android al apagarlas. */
fun aplicarComponente(context: Context, funcion: Funcion, activa: Boolean) {
    val clase = when (funcion) {
        Funcion.COMPARTIR -> CompartirActivity::class.java
        Funcion.BOTON_RAPIDO -> BotonRapidoService::class.java
        else -> return
    }
    val gestor = context.packageManager
    val componente = ComponentName(context, clase)
    val estado = if (activa) {
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    } else {
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }
    if (gestor.getComponentEnabledSetting(componente) == estado) return
    gestor.setComponentEnabledSetting(componente, estado, PackageManager.DONT_KILL_APP)
}
