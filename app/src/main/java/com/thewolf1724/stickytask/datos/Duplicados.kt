// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

private const val MINUTO = 60_000L

private data class Clave(
    val titulo: String,
    val descripcion: String,
    val minuto: Long,
    val preaviso: Long,
    val repeticion: Int,
    val cada: Int,
    val diasSemana: Int,
    val fija: Boolean,
)

private fun clave(tarea: Task): Clave {
    // Una serie avanza de fecha: se reconoce por aquella desde la que se cuenta.
    val cuando = if (tarea.repeticion != 0 && tarea.ancla != 0L) tarea.ancla else tarea.dueDate
    return Clave(
        tarea.title, tarea.description.orEmpty(), cuando / MINUTO, tarea.notifyBefore, tarea.repeticion,
        tarea.cada, tarea.diasSemana, tarea.fija,
    )
}

/** Dos tareas son idénticas si coinciden título, descripción, minuto de vencimiento, preaviso y repetición. */
fun sonIdenticas(a: Task, b: Task): Boolean = clave(a) == clave(b)

/**
 * Posiciones de las tareas de [importadas] que no están ya en [existentes] ni repetidas dentro del propio
 * fichero. Una pendiente solo sobra si hay otra igual también pendiente: si la igual está hecha, se conserva.
 */
fun posicionesNuevas(existentes: List<Task>, importadas: List<Task>): List<Int> {
    val pendientes = existentes.filterNot { it.done }.mapTo(HashSet(), ::clave)
    val todas = (existentes + importadas.filterNot { it.done }).mapTo(HashSet(), ::clave)
    return importadas.indices.filter {
        val tarea = importadas[it]
        if (tarea.done) todas.add(clave(tarea)) else pendientes.add(clave(tarea))
    }
}

/** Las de [posicionesNuevas], sin id para que la base de datos asigne uno nuevo y no se pise ninguna tarea. */
fun tareasNuevas(existentes: List<Task>, importadas: List<Task>): List<Task> =
    posicionesNuevas(existentes, importadas).map { importadas[it].copy(id = 0) }
