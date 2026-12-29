// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

private const val HORA = 60 * 60 * 1000L
private const val INTERVALO = 24 * HORA
private const val REINTENTO = 2 * HORA

/** Búsqueda automática: cada 24 h, o a las 2 h si la última falló. Si el reloj retrocede, se repite. */
fun tocaBuscar(ahora: Long, ultima: Long, fallo: Boolean): Boolean =
    ultima == 0L || ahora < ultima || ahora - ultima >= if (fallo) REINTENTO else INTERVALO

/** Los errores que no se arreglan solos: hay que cambiar el token o el repositorio. */
fun esDeAcceso(resultado: ResultadoActualizacion): Boolean = resultado is ResultadoActualizacion.Fallo &&
    (resultado.error == ErrorActualizacion.TOKEN || resultado.error == ErrorActualizacion.NO_ENCONTRADA)

/**
 * Búsquedas seguidas sin acceso, contando [resultado]. Quedarse sin red o sin cupo no dice nada del acceso,
 * así que ni suma ni pone a cero.
 */
fun fallosDeAcceso(anteriores: Int, resultado: ResultadoActualizacion): Int = when {
    esDeAcceso(resultado) -> anteriores + 1
    resultado is ResultadoActualizacion.Fallo &&
        (resultado.error == ErrorActualizacion.RED || resultado.error == ErrorActualizacion.LIMITE) -> anteriores
    else -> 0
}

/** La búsqueda automática lo dice al tercer fallo seguido, y solo entonces: ni por uno suelto ni en cada apertura. */
fun tocaAvisarDelAcceso(fallos: Int): Boolean = fallos == 3

/** "Omitir" silencia durante 24 h esa versión y ninguna otra. */
fun estaOmitida(version: Version, omitida: String?, desde: Long, ahora: Long): Boolean =
    version.toString() == omitida && ahora >= desde && ahora - desde < INTERVALO
