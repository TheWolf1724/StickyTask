// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.atajos

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.thewolf1724.stickytask.MainActivity
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.MarcasLocales

/**
 * Recibe el texto compartido desde otra aplicación y abre el formulario ya relleno. Nunca guarda nada: lo que
 * llega de fuera lo tiene que aceptar el usuario.
 */
class CompartirActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val deRecientes = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!deRecientes && intent.action == Intent.ACTION_SEND && MarcasLocales(this).activa(Funcion.COMPARTIR)) {
            val borrador = borradorCompartido(
                intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString(),
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            )
            startActivity(MainActivity.nueva(this, borrador))
        }
        finish()
    }
}
