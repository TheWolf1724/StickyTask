// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String?,
    val dueDate: Long,
    val notifyBefore: Long,
    val done: Boolean = false,
    /** [Repeticion.valor]. */
    @ColumnInfo(defaultValue = "0") val repeticion: Int = 0,
    /** Fecha desde la que se cuentan las repeticiones; 0 si no se repite. */
    @ColumnInfo(defaultValue = "0") val ancla: Long = 0,
)
