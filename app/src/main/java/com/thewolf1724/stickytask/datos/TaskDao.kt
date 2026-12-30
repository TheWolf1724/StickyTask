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

/** Las consultas sin «papelera» en el nombre no ven las tareas que están en ella. */
@Dao
interface TaskDao {

    @Query("SELECT * FROM tasks WHERE borrada = 0 ORDER BY dueDate ASC")
    fun observarTodas(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE borrada = 0")
    suspend fun todas(): List<Task>

    @Query("SELECT * FROM tasks WHERE done = 0 AND borrada = 0 ORDER BY dueDate ASC")
    suspend fun pendientes(): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id AND borrada = 0 LIMIT 1")
    suspend fun porId(id: Long): Task?

    @Insert
    suspend fun insertar(task: Task): Long

    @Update
    suspend fun actualizar(task: Task)

    @Query("UPDATE tasks SET done = :hecha WHERE id = :id")
    suspend fun marcar(id: Long, hecha: Boolean)

    /**
     * «Hecha»: la que se repite pasa a su siguiente fecha, apuntándolo si se pide, y las demás quedan
     * terminadas. No hace nada si ya no vence en [vence], para que dos pulsaciones no salten dos veces.
     */
    @Transaction
    suspend fun completar(id: Long, vence: Long, repetir: Boolean, ahora: Long, apuntar: Boolean = false): Completado {
        val tarea = porId(id)
        if (tarea == null || tarea.done || tarea.dueDate != vence) return Completado.Nada
        val siguiente = if (repetir) tarea.siguienteRepeticion(ahora) else null
        if (siguiente == null) {
            marcar(id, true)
            return Completado.Hecha
        }
        actualizar(siguiente)
        if (apuntar) {
            insertarHecho(Hecho(tarea = id, instante = ahora))
            recortarHistorial(id, Limites.HISTORIAL)
        }
        return Completado.Repetida(siguiente.dueDate)
    }

    @Query("DELETE FROM historial WHERE tarea = :tarea AND instante = :instante")
    suspend fun borrarHecho(tarea: Long, instante: Long)

    /**
     * Devuelve una repetitiva a la fecha que tenía antes de la última «Hecha» y quita su apunte. false, sin
     * tocar nada, si desde entonces ha cambiado de fecha.
     */
    @Transaction
    suspend fun deshacerHecha(id: Long, despues: Long, antes: Long, ancla: Long, instante: Long): Boolean {
        val tarea = porId(id)
        if (tarea == null || tarea.done || tarea.dueDate != despues) return false
        // Si se ha cambiado la repetición desde entonces, la fecha anterior ya no le corresponde.
        if (tarea.repeticion == 0 || tarea.ancla != ancla) return false
        actualizar(tarea.copy(dueDate = antes, ancla = ancla))
        borrarHecho(id, instante)
        return true
    }

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun borrarFila(id: Long)

    /** Borra del todo, con su historial. */
    @Transaction
    suspend fun borrar(id: Long) {
        borrarHistorial(id)
        borrarFila(id)
    }

    // Papelera

    @Query("SELECT * FROM tasks WHERE borrada > 0 ORDER BY borrada DESC")
    fun observarPapelera(): Flow<List<Task>>

    @Query("UPDATE tasks SET borrada = :instante WHERE id = :id")
    suspend fun aPapelera(id: Long, instante: Long)

    @Query("UPDATE tasks SET borrada = 0 WHERE id = :id")
    suspend fun restaurar(id: Long): Int

    @Query("DELETE FROM historial WHERE tarea IN (SELECT id FROM tasks WHERE borrada > 0 AND borrada < :limite)")
    suspend fun purgarHistorial(limite: Long)

    @Query("DELETE FROM tasks WHERE borrada > 0 AND borrada < :limite")
    suspend fun purgarFilas(limite: Long)

    /** Borra del todo lo que se mandó a la papelera antes de [limite]. */
    @Transaction
    suspend fun purgar(limite: Long) {
        purgarHistorial(limite)
        purgarFilas(limite)
    }

    // Historial

    @Insert
    suspend fun insertarHecho(hecho: Hecho)

    @Query("SELECT * FROM historial WHERE tarea = :tarea ORDER BY instante DESC")
    suspend fun historial(tarea: Long): List<Hecho>

    @Query("SELECT * FROM historial ORDER BY instante DESC")
    suspend fun todoElHistorial(): List<Hecho>

    @Query("DELETE FROM historial WHERE tarea = :tarea")
    suspend fun borrarHistorial(tarea: Long)

    @Query(
        "DELETE FROM historial WHERE tarea = :tarea AND id NOT IN " +
            "(SELECT id FROM historial WHERE tarea = :tarea ORDER BY instante DESC, id DESC LIMIT :cuantos)",
    )
    suspend fun recortarHistorial(tarea: Long, cuantos: Int)

    // Categorías

    @Query("SELECT * FROM categorias ORDER BY id")
    fun observarCategorias(): Flow<List<Categoria>>

    @Query("SELECT * FROM categorias ORDER BY id")
    suspend fun categorias(): List<Categoria>

    @Insert
    suspend fun insertarCategoria(categoria: Categoria): Long

    @Update
    suspend fun actualizarCategoria(categoria: Categoria)

    @Query("DELETE FROM categorias WHERE id = :id")
    suspend fun borrarFilaCategoria(id: Long)

    @Query("UPDATE tasks SET categoria = 0 WHERE categoria = :id")
    suspend fun quitarCategoria(id: Long)

    /**
     * Crea o cambia una categoría. false, sin tocar nada, si el nombre ya está cogido, si es una de las fijas
     * o si no caben más.
     */
    @Transaction
    suspend fun guardarCategoria(categoria: Categoria): Boolean {
        val hay = categorias()
        if (categoria.fija || categoria.nombre.isBlank()) return false
        if (hay.any { it.id != categoria.id && it.nombre.equals(categoria.nombre, ignoreCase = true) }) return false
        if (categoria.id != 0L) {
            actualizarCategoria(categoria)
        } else {
            if (hay.size >= Limites.CATEGORIAS) return false
            insertarCategoria(categoria)
        }
        return true
    }

    /** Sus tareas se quedan sin categoría. Las fijas no se borran. */
    @Transaction
    suspend fun borrarCategoria(categoria: Categoria) {
        if (categoria.fija) return
        quitarCategoria(categoria.id)
        borrarFilaCategoria(categoria.id)
    }

    // Altas

    /** Comprobar e insertar van en la misma transacción para que no se cuelen duplicados. */
    @Transaction
    suspend fun insertarNuevas(tareas: List<Task>): List<Long> =
        tareasNuevas(todas(), tareas).map { insertar(it) }

    /** Como [insertarNuevas], con sus categorías, que se crean si faltan, y su historial. */
    @Transaction
    suspend fun importar(copiadas: List<Copiada>): List<Long> {
        val categorias = categorias().toMutableList()
        val ids = posicionesNuevas(todas(), copiadas.map { it.tarea }).map { posicion ->
            val copiada = copiadas[posicion]
            val categoria = copiada.categoria?.let { categoriaDe(it, copiada.color, categorias) } ?: 0
            val id = insertar(copiada.tarea.copy(id = 0, categoria = categoria, borrada = 0))
            copiada.historial.forEach { insertarHecho(Hecho(tarea = id, instante = it)) }
            id
        }
        // Las que no usa ninguna tarea, al final: no pueden quitar el sitio a las que sí.
        copiadas.flatMap { it.otras }.forEach { categoriaDe(it.nombre, it.color, categorias) }
        return ids
    }

    /** El id de la categoría con ese nombre, creándola si falta; 0 si ya no caben más. */
    private suspend fun categoriaDe(nombre: String, color: Int, hay: MutableList<Categoria>): Long {
        hay.find { it.nombre.equals(nombre, ignoreCase = true) }?.let { return it.id }
        if (hay.size >= Limites.CATEGORIAS) return 0
        val nueva = Categoria(nombre = nombre, color = color)
        val id = insertarCategoria(nueva)
        hay += nueva.copy(id = id)
        return id
    }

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
