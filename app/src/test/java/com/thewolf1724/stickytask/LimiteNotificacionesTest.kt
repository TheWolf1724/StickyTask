// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.thewolf1724.stickytask.PantallaSimulada.esperar
import com.thewolf1724.stickytask.avisos.GestorAvisos
import com.thewolf1724.stickytask.avisos.maxNotificaciones
import com.thewolf1724.stickytask.avisos.Motivo
import com.thewolf1724.stickytask.avisos.NotificationDismissedReceiver
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.TaskDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Más avisos de los que Android deja tener a la vista, y su recuperación tras bloquearlos. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LimiteNotificacionesTest {

    @get:Rule
    val base = BaseLimpia()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val dao by lazy { TaskDatabase.dao(app) }
    private val gestor get() = app.getSystemService(NotificationManager::class.java)
    private val hora = 3_600_000L

    @Before
    fun preparar() = shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

    private fun visibles() = gestor.activeNotifications.filter { it.tag == "tarea" }.map { it.id.toLong() }.toSet()
    private fun resumen() = gestor.activeNotifications.singleOrNull { it.tag == "resumen" }
        ?.notification?.extras?.getString("android.title")

    /** [cuantas] vencidas; la primera es la más reciente. */
    private fun vencidas(cuantas: Int): List<Long> = runBlocking {
        val ahora = System.currentTimeMillis()
        (1..cuantas).map { dao.insertar(Task(title = "T$it", description = null, dueDate = ahora - it * hora, notifyBefore = 0)) }
    }

    private fun revisar(id: Long, motivo: Motivo = Motivo.GUARDADA) = runBlocking { GestorAvisos.revisar(app, id, motivo) }

    @Test
    fun `solo se ven las mas recientes y al terminar o borrar entra la siguiente`() = runBlocking {
        val ids = vencidas(maxNotificaciones() + 2)
        GestorAvisos.revisarTodas(app, Motivo.REINICIO)
        assertEquals(ids.take(maxNotificaciones()).toSet(), visibles())
        assertEquals("Y 2 tareas más con aviso", resumen())

        dao.marcar(ids[0], true)
        revisar(ids[0])
        assertEquals(ids.subList(1, maxNotificaciones() + 1).toSet(), visibles())
        assertEquals("Y 1 tarea más con aviso", resumen())

        dao.borrar(ids[1])
        revisar(ids[1])
        assertEquals(ids.drop(2).toSet(), visibles())
        assertEquals(null, resumen())
    }

    @Test
    @Config(sdk = [29])
    fun `en Android 10 el tope es menor y el resumen cuenta el resto`() {
        val ids = vencidas(23)
        runBlocking { GestorAvisos.revisarTodas(app, Motivo.REINICIO) }
        assertEquals(ids.take(20).toSet(), visibles())
        assertEquals("Y 3 tareas más con aviso", resumen())
    }

    @Test
    fun `con todas recien avisadas, terminar una deja entrar a la que faltaba`() = runBlocking {
        val ahora = System.currentTimeMillis()
        val ids = (1..maxNotificaciones() + 1).map {
            dao.insertar(Task(title = "T$it", description = null, dueDate = ahora - it * 1_000L, notifyBefore = 0))
        }
        GestorAvisos.revisarTodas(app, Motivo.REINICIO)
        dao.marcar(ids[0], true)
        revisar(ids[0])
        assertEquals(ids.drop(1).toSet(), visibles())
        assertEquals(null, resumen())
    }

    @Test
    fun `un aviso nuevo echa al mas antiguo, y aplazar una deja su hueco`() = runBlocking {
        val ids = vencidas(maxNotificaciones())
        GestorAvisos.revisarTodas(app, Motivo.REINICIO)
        assertEquals(null, resumen())

        val nueva = dao.insertar(Task(title = "nueva", description = null, dueDate = System.currentTimeMillis(), notifyBefore = 0))
        revisar(nueva, Motivo.ALARMA)
        assertTrue(nueva in visibles())
        assertFalse(ids.last() in visibles())
        assertEquals(maxNotificaciones(), visibles().size)

        dao.actualizar(dao.porId(nueva)!!.copy(dueDate = System.currentTimeMillis() + hora))
        revisar(nueva)
        assertEquals(ids.toSet(), visibles())
        assertEquals(null, resumen())
    }

    @Test
    fun `el resumen reaparece si se descarta`() {
        vencidas(maxNotificaciones() + 1)
        runBlocking { GestorAvisos.revisarTodas(app, Motivo.REINICIO) }
        val aviso = gestor.activeNotifications.single { it.tag == "resumen" }
        gestor.cancel(aviso.tag, aviso.id)
        app.sendBroadcast(shadowOf(aviso.notification.deleteIntent).savedIntent)
        esperar { resumen() != null }
        assertEquals(
            NotificationDismissedReceiver::class.java.name,
            shadowOf(aviso.notification.deleteIntent).savedIntent.component?.className,
        )
    }

    @Test
    fun `al volver a permitir las notificaciones se envian otra vez`() {
        val id = vencidas(1).single()
        val acciones = listOf(
            NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED,
            NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED,
        )
        for (accion in acciones) {
            gestor.cancelAll()
            // Sin componente: comprueba también que el manifiesto lo declara.
            app.sendBroadcast(
                Intent(accion).setPackage(app.packageName).putExtra(NotificationManager.EXTRA_BLOCKED_STATE, false),
            )
            esperar { visibles() == setOf(id) }
        }
    }

    @Test
    fun `tocar un aviso trae la aplicacion como estaba`() {
        val id = vencidas(1).single()
        revisar(id)
        val intent = shadowOf(gestor.activeNotifications.single().notification.contentIntent).savedIntent
        assertEquals(0, intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK)
        // Igual que el del lanzador: si no, Android abriría otra pantalla encima.
        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertEquals(setOf(Intent.CATEGORY_LAUNCHER), intent.categories)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
    }
}
