// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Lo que ha pasado al pulsar «Hecha». */
sealed interface Completado {
    data object Nada : Completado
    data object Hecha : Completado
    data class Repetida(val vence: Long) : Completado
}

@Dao
interface TaskDao {

    @Query("SELECT * FROM tasks ORDER BY dueDate ASC")
    fun observarTodas(): Flow<List<Task>>

    @Query("SELECT * FROM tasks")
    suspend fun todas(): List<Task>

    @Query("SELECT * FROM tasks WHERE done = 0 ORDER BY dueDate ASC")
    suspend fun pendientes(): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun porId(id: Long): Task?

    @Insert
    suspend fun insertar(task: Task): Long

    @Update
    suspend fun actualizar(task: Task)

    @Query("UPDATE tasks SET done = :hecha WHERE id = :id")
    suspend fun marcar(id: Long, hecha: Boolean)

    /**
     * «Hecha»: la que se repite pasa a su siguiente fecha y las demás quedan terminadas. No hace nada si ya no
     * vence en [vence], para que dos pulsaciones no salten dos veces.
     */
    @Transaction
    suspend fun completar(id: Long, vence: Long, repetir: Boolean, ahora: Long): Completado {
        val tarea = porId(id)
        if (tarea == null || tarea.done || tarea.dueDate != vence) return Completado.Nada
        val siguiente = if (repetir) tarea.siguienteRepeticion(ahora) else null
        if (siguiente == null) {
            marcar(id, true)
            return Completado.Hecha
        }
        actualizar(siguiente)
        return Completado.Repetida(siguiente.dueDate)
    }

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun borrar(id: Long)

    /** Comprobar e insertar van en la misma transacción para que no se cuelen duplicados. */
    @Transaction
    suspend fun insertarNuevas(tareas: List<Task>): List<Long> =
        tareasNuevas(todas(), tareas).map { insertar(it) }

    /** Devuelve null, sin guardar nada, si ya existe una tarea idéntica, aunque esté hecha. */
    @Transaction
    suspend fun insertarSiEsUnica(task: Task): Long? =
        if (todas().any { sonIdenticas(it, task) }) null else insertar(task)

    /** Devuelve false, sin tocar nada, si ya existe otra tarea idéntica. */
    @Transaction
    suspend fun actualizarSiEsUnica(task: Task): Boolean {
        if (todas().any { it.id != task.id && sonIdenticas(it, task) }) return false
        actualizar(task)
        return true
    }
}
