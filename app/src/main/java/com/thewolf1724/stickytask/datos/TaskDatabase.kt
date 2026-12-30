// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Task::class], version = 2)
abstract class TaskDatabase : RoomDatabase() {

    abstract fun taskDao(): TaskDao

    companion object {
        @Volatile
        private var instancia: TaskDatabase? = null

        /** 1.4.0: repetición. Solo añade columnas; las tareas no se tocan. */
        val MIGRACION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN repeticion INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tasks ADD COLUMN ancla INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun dao(context: Context): TaskDao = obtener(context).taskDao()

        private fun obtener(context: Context): TaskDatabase = instancia ?: synchronized(this) {
            instancia ?: Room.databaseBuilder(
                context.applicationContext,
                TaskDatabase::class.java,
                "tasks_db",
            ).addMigrations(MIGRACION_1_2).build().also { instancia = it }
        }
    }
}
