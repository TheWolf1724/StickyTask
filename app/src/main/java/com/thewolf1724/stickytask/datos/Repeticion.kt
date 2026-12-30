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

    /** Para «cada 3 …». */
    val plural: String
        get() = when (this) {
            NINGUNA -> ""
            DIARIA -> "días"
            SEMANAL -> "semanas"
            MENSUAL -> "meses"
            ANUAL -> "años"
        }

    /**
     * Primera repetición posterior a [limite], contando siempre desde [ancla]: así, lo del día 31 vuelve al 31
     * después de pasar por un mes corto. [intervalo] es cada cuántos periodos y [dias], los días de la semana
     * de una semanal (bit 0 el lunes; 0 para el día del ancla).
     */
    fun siguiente(ancla: Long, limite: Long, intervalo: Int = 1, dias: Int = 0): Long {
        require(this != NINGUNA)
        val cada = intervalo.coerceIn(INTERVALOS)
        if (this == SEMANAL && dias and TODOS_LOS_DIAS != 0) return siguienteDia(ancla, limite, cada, dias)
        val fecha = Calendar.getInstance()
        // Se salta de golpe lo que seguro que queda atrás.
        var veces = ((limite - ancla) / (maximo * cada) - 1).coerceAtLeast(1).toInt()
        while (true) {
            fecha.timeInMillis = ancla
            fecha.add(campo, veces * paso * cada)
            if (fecha.timeInMillis > limite) return fecha.timeInMillis
            veces++
        }
    }

    /** Semanas de lunes a domingo, contadas desde la del ancla y a la hora de esta. */
    private fun siguienteDia(ancla: Long, limite: Long, cada: Int, dias: Int): Long {
        val fecha = Calendar.getInstance()
        var semana = ((limite - ancla) / (maximo * cada) - 1).coerceAtLeast(0).toInt() * cada
        while (true) {
            for (dia in 0..6) {
                if (dias and (1 shl dia) == 0) continue
                fecha.timeInMillis = ancla
                // En Calendar el domingo es el 1.
                val desdeElLunes = (fecha.get(Calendar.DAY_OF_WEEK) + 5) % 7
                fecha.add(Calendar.DAY_OF_MONTH, semana * 7 + dia - desdeElLunes)
                if (fecha.timeInMillis > limite && fecha.timeInMillis >= ancla) return fecha.timeInMillis
            }
            semana += cada
        }
    }

    /** false si el aviso de la siguiente saltaría nada más terminar la anterior. */
    fun admitePreaviso(preaviso: Long, intervalo: Int = 1, dias: Int = 0): Boolean {
        val cada = intervalo.coerceIn(INTERVALOS)
        return preaviso < when (this) {
            NINGUNA -> return true
            DIARIA -> cada * DIA
            SEMANAL -> huecoSemanal(cada, dias) * DIA
            MENSUAL -> cada * 28 * DIA
            ANUAL -> cada * 365 * DIA
        }
    }

    /** Los días que hay, como poco, entre una repetición semanal y la siguiente. */
    private fun huecoSemanal(cada: Int, dias: Int): Int {
        val elegidos = (0..6).filter { dias and (1 shl it) != 0 }
        if (elegidos.size < 2) return 7 * cada
        val dentro = elegidos.zipWithNext { a, b -> b - a }.min()
        return minOf(dentro, 7 * cada - (elegidos.last() - elegidos.first()))
    }

    companion object {
        val INTERVALOS = 1..99
        const val TODOS_LOS_DIAS = 0b1111111

        fun de(valor: Int): Repeticion = entries.find { it.valor == valor } ?: NINGUNA

        fun deCodigo(codigo: String?): Repeticion = entries.find { it.codigo == codigo } ?: NINGUNA
    }
}

/** La tarea en su siguiente fecha; null si no se repite o la fecha ya se saldría de lo admitido. */
fun Task.siguienteRepeticion(ahora: Long): Task? {
    val cada = Repeticion.de(repeticion)
    if (cada == Repeticion.NINGUNA || sinFecha) return null
    val origen = if (ancla != 0L) ancla else dueDate
    val vence = cada.siguiente(origen, maxOf(dueDate, ahora), this.cada, diasSemana)
    return if (vence in Limites.FECHAS) copy(dueDate = vence, ancla = origen) else null
}
