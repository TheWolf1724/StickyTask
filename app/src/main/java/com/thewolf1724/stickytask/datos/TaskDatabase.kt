// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [Task::class], version = 1)
abstract class TaskDatabase : RoomDatabase() {

    abstract fun taskDao(): TaskDao

    companion object {
        @Volatile
        private var instancia: TaskDatabase? = null

        fun dao(context: Context): TaskDao = obtener(context).taskDao()

        private fun obtener(context: Context): TaskDatabase = instancia ?: synchronized(this) {
            instancia ?: Room.databaseBuilder(
                context.applicationContext,
                TaskDatabase::class.java,
                "tasks_db",
            ).build().also { instancia = it }
        }
    }
}
