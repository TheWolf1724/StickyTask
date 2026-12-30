// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** [Task.dueDate] de una tarea sin fecha: así queda la última al ordenar por vencimiento. */
const val SIN_FECHA = Long.MAX_VALUE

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
    /** [Categoria.id]; 0 si no tiene. */
    @ColumnInfo(defaultValue = "0") val categoria: Long = 0,
    /** Cuándo se ha mandado a la papelera; 0 si no está en ella. */
    @ColumnInfo(defaultValue = "0") val borrada: Long = 0,
    /** Sin fecha, pero con su notificación a la vista. */
    @ColumnInfo(defaultValue = "0") val fija: Boolean = false,
    /** Cada cuántos días, semanas, meses o años se repite. */
    @ColumnInfo(defaultValue = "1") val cada: Int = 1,
    /** Días de la semana de una repetición semanal: bit 0 el lunes; 0 si es el de la fecha. */
    @ColumnInfo(defaultValue = "0") val diasSemana: Int = 0,
) {
    val sinFecha: Boolean get() = dueDate == SIN_FECHA
}
