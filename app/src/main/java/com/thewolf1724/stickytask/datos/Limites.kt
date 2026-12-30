// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

/** Límites de lo que se puede escribir en el formulario y de lo que se acepta al importar. */
object Limites {
    const val TITULO = 500
    const val DESCRIPCION = 10_000
    const val TAREAS = 5_000
    const val BYTES = 5 * 1024 * 1024
    const val CATEGORIAS = 20
    const val NOMBRE_CATEGORIA = 30

    /** Las veces que se guardan de cada tarea repetitiva. */
    const val HISTORIAL = 100

    /** Los años que deja elegir el selector de Android, de 1900 a 2100, con un día de margen por la zona horaria. */
    val FECHAS = -2_209_075_200_000L..4_134_067_200_000L

    /** Lo máximo que admite el formulario: unos cien años en cada uno de sus tres campos. */
    const val PREAVISO = 3 * 36_500 * 86_400_000L

    /** Un texto que ya pasara del límite se puede acortar, pero no alargar. */
    fun cabe(nuevo: String, actual: String, maximo: Int): Boolean =
        nuevo.length <= maximo || nuevo.length <= actual.length
}
