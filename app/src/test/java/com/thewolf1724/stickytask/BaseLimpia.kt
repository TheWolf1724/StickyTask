// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.TaskDatabase
import org.junit.rules.ExternalResource

/**
 * Cada prueba estrena base de datos en memoria. Se deja puesta de antemano, en vez de vaciar la instancia
 * única, porque una corrutina rezagada de la prueba anterior podría volver a crearla con su aplicación.
 */
class BaseLimpia : ExternalResource() {
    private lateinit var base: TaskDatabase

    /** A partir de aquí falla cualquier lectura o escritura de tareas. */
    fun romper() = base.openHelper.writableDatabase.execSQL("DROP TABLE tasks")

    override fun before() {
        val app: Application = ApplicationProvider.getApplicationContext()
        // Las pruebas no salen a la red al abrir la aplicación.
        MarcasLocales(app).buscarSolo = false
        base = Room.inMemoryDatabaseBuilder(app, TaskDatabase::class.java)
            .addCallback(TaskDatabase.AL_CREAR).build()
        TaskDatabase::class.java.getDeclaredField("instancia").apply { isAccessible = true }
            .set(null, base)
        // La fábrica de ViewModel es única y se queda con la aplicación de la primera prueba.
        ViewModelProvider.AndroidViewModelFactory::class.java.getDeclaredField("_instance")
            .apply { isAccessible = true }.set(null, null)
    }
}
