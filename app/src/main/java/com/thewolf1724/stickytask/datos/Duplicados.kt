// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

private const val MINUTO = 60_000L

private data class Clave(val titulo: String, val descripcion: String, val minuto: Long, val preaviso: Long)

private fun clave(tarea: Task) =
    Clave(tarea.title, tarea.description.orEmpty(), tarea.dueDate / MINUTO, tarea.notifyBefore)

/** Dos tareas son idénticas si coinciden título, descripción, minuto de vencimiento y preaviso. */
fun sonIdenticas(a: Task, b: Task): Boolean = clave(a) == clave(b)

/**
 * Tareas de [importadas] que no están ya en [existentes] ni repetidas dentro del propio fichero.
 * Una pendiente solo sobra si hay otra igual también pendiente: si la igual está hecha, se conserva.
 * Se les quita el id para que la base de datos asigne uno nuevo y no se pise ninguna tarea.
 */
fun tareasNuevas(existentes: List<Task>, importadas: List<Task>): List<Task> {
    val pendientes = existentes.filterNot { it.done }.mapTo(HashSet(), ::clave)
    val todas = (existentes + importadas.filterNot { it.done }).mapTo(HashSet(), ::clave)
    return importadas
        .filter { if (it.done) todas.add(clave(it)) else pendientes.add(clave(it)) }
        .map { it.copy(id = 0) }
}
