// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Task::class, Categoria::class, Hecho::class], version = 3)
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

        /** 1.5.0: categorías, papelera, tareas sin fecha, repetición flexible e historial. Solo añade. */
        val MIGRACION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN categoria INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tasks ADD COLUMN borrada INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tasks ADD COLUMN fija INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tasks ADD COLUMN cada INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE tasks ADD COLUMN diasSemana INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `categorias` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`nombre` TEXT NOT NULL, `color` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `historial` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`tarea` INTEGER NOT NULL, `instante` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_historial_tarea` ON `historial` (`tarea`)")
                crearFijas(db)
            }
        }

        private fun crearFijas(db: SupportSQLiteDatabase) {
            for (categoria in Categoria.FIJAS) {
                db.execSQL(
                    "INSERT OR IGNORE INTO categorias (id, nombre, color) VALUES (?, ?, ?)",
                    arrayOf<Any>(categoria.id, categoria.nombre, categoria.color),
                )
            }
        }

        /** En una instalación nueva no hay migración que las cree. */
        val AL_CREAR = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = crearFijas(db)
        }

        fun dao(context: Context): TaskDao = obtener(context).taskDao()

        private fun obtener(context: Context): TaskDatabase = instancia ?: synchronized(this) {
            instancia ?: Room.databaseBuilder(
                context.applicationContext,
                TaskDatabase::class.java,
                "tasks_db",
            ).addMigrations(MIGRACION_1_2, MIGRACION_2_3).addCallback(AL_CREAR)
                .openHelperFactory(GuardarSiSeDana(context.applicationContext)).build().also { instancia = it }
        }
    }
}
