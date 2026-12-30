// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.atajos

import com.thewolf1724.stickytask.datos.Limites

/** Lo que se rellena en el formulario de una tarea nueva abierta desde fuera. */
data class Borrador(val titulo: String = "", val descripcion: String = "")

/** Lo que llega de fuera no puede pasar de lo que admite el formulario. */
fun Borrador.acotado() =
    Borrador(recortar(titulo, Limites.TITULO), recortar(descripcion, Limites.DESCRIPCION))

/** Con asunto, es el título; sin él, la primera línea. El texto entero va a la descripción si dice algo más. */
fun borradorCompartido(asunto: String?, texto: String?): Borrador {
    val cuerpo = texto.orEmpty().trim()
    val cabecera = asunto.orEmpty().trim().ifEmpty { cuerpo.lineSequence().firstOrNull().orEmpty().trim() }
    val titulo = recortar(cabecera.replace(Regex("\\s+"), " "), Limites.TITULO)
    return Borrador(titulo, if (cuerpo == titulo) "" else recortar(cuerpo, Limites.DESCRIPCION))
}

/** Sin partir por la mitad un carácter de dos unidades (emojis). */
private fun recortar(texto: String, maximo: Int): String = when {
    texto.length <= maximo -> texto
    texto[maximo - 1].isHighSurrogate() -> texto.take(maximo - 1)
    else -> texto.take(maximo)
}
