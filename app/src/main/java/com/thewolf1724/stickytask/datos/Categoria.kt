// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** [color] es una posición de la paleta de la interfaz. */
@Entity(tableName = "categorias")
data class Categoria(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val color: Int,
) {
    /** Casa y Trabajo vienen creadas y no se pueden cambiar ni borrar. */
    val fija: Boolean get() = id in 1L..FIJAS.size

    companion object {
        /** Colores que hay en la paleta. */
        const val COLORES = 8

        /** En este orden ocupan los id 1 y 2. */
        val FIJAS = listOf(Categoria(1, "Casa", 0), Categoria(2, "Trabajo", 1))
    }
}

/** Una vez que se ha hecho una tarea repetitiva. */
@Entity(tableName = "historial", indices = [Index("tarea")])
data class Hecho(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tarea: Long,
    val instante: Long,
)
