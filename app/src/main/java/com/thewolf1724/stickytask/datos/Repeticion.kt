// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import java.util.Calendar

private const val HORA = 60 * 60 * 1000L
private const val DIA = 24 * HORA

/** Cada cuánto vuelve una tarea. [valor] es lo que se guarda en la base y [codigo], en la copia JSON. */
enum class Repeticion(
    val valor: Int,
    val codigo: String,
    val nombre: String,
    private val campo: Int,
    private val paso: Int,
    /** Lo más que puede durar un periodo, contando el cambio de hora. */
    private val maximo: Long,
) {
    NINGUNA(0, "", "No se repite", 0, 0, 0),
    DIARIA(1, "daily", "Cada día", Calendar.DAY_OF_MONTH, 1, DIA + HORA),
    SEMANAL(2, "weekly", "Cada semana", Calendar.DAY_OF_MONTH, 7, 7 * DIA + HORA),
    MENSUAL(3, "monthly", "Cada mes", Calendar.MONTH, 1, 31 * DIA + HORA),
    ANUAL(4, "yearly", "Cada año", Calendar.YEAR, 1, 366 * DIA + HORA);

    /**
     * Primera repetición posterior a [limite], contando siempre desde [ancla]: así, lo del día 31 vuelve al 31
     * después de pasar por un mes corto.
     */
    fun siguiente(ancla: Long, limite: Long): Long {
        require(this != NINGUNA)
        val fecha = Calendar.getInstance()
        // Se salta de golpe lo que seguro que queda atrás.
        var veces = ((limite - ancla) / maximo - 1).coerceAtLeast(1).toInt()
        while (true) {
            fecha.timeInMillis = ancla
            fecha.add(campo, veces * paso)
            if (fecha.timeInMillis > limite) return fecha.timeInMillis
            veces++
        }
    }

    /** false si el aviso de la siguiente saltaría nada más terminar la anterior. */
    fun admitePreaviso(preaviso: Long): Boolean = when (this) {
        NINGUNA -> true
        DIARIA -> preaviso < DIA
        SEMANAL -> preaviso < 7 * DIA
        MENSUAL -> preaviso < 28 * DIA
        ANUAL -> preaviso < 365 * DIA
    }

    companion object {
        fun de(valor: Int): Repeticion = entries.find { it.valor == valor } ?: NINGUNA

        fun deCodigo(codigo: String?): Repeticion = entries.find { it.codigo == codigo } ?: NINGUNA
    }
}

/** La tarea en su siguiente fecha; null si no se repite o la fecha ya se saldría de lo admitido. */
fun Task.siguienteRepeticion(ahora: Long): Task? {
    val cada = Repeticion.de(repeticion)
    if (cada == Repeticion.NINGUNA) return null
    val origen = if (ancla != 0L) ancla else dueDate
    val vence = cada.siguiente(origen, maxOf(dueDate, ahora))
    return if (vence in Limites.FECHAS) copy(dueDate = vence, ancla = origen) else null
}
