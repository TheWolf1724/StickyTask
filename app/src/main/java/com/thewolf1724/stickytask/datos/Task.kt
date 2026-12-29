// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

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
)
