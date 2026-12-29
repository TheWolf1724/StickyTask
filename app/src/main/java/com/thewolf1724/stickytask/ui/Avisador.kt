// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/** Muestra un mensaje breve y retira el anterior. Se puede llamar desde cualquier hilo. */
object Avisador {
    private val principal = Handler(Looper.getMainLooper())
    private var actual: Toast? = null

    fun mostrar(context: Context, mensaje: String) {
        val app = context.applicationContext
        principal.post {
            actual?.cancel()
            actual = Toast.makeText(app, mensaje, if (mensaje.length > 40) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).also { it.show() }
        }
    }
}
