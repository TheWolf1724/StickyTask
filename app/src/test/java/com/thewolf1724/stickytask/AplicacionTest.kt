// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.thewolf1724.stickytask.PantallaSimulada.esperar
import com.thewolf1724.stickytask.avisos.BootReceiver
import com.thewolf1724.stickytask.avisos.GestorAvisos
import com.thewolf1724.stickytask.avisos.Motivo
import com.thewolf1724.stickytask.avisos.NotificationDismissedReceiver
import com.thewolf1724.stickytask.avisos.Notificaciones
import com.thewolf1724.stickytask.datos.MarcasLocales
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
import org.robolectric.shadows.ShadowAlarmManager

/** La aplicación de verdad sobre el Android simulado de Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-rES-w393dp-h852dp-xhdpi")
class AplicacionTest {

    @get:Rule
    val pantalla = createEmptyComposeRule()

    @get:Rule
    val base = BaseLimpia()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val dao by lazy { TaskDatabase.dao(app) }
    private val alarmas get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private val avisos get() = app.getSystemService(NotificationManager::class.java).activeNotifications.toList()
    private val hora = 3_600_000L

    @Before
    fun preparar() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        // Sin búsqueda automática: las pruebas no tocan la red.
        MarcasLocales(app).buscarSolo = false
    }

    private fun guardar(vence: Long, preaviso: Long = 0): Long =
        runBlocking { dao.insertar(Task(title = "Prueba", description = null, dueDate = vence, notifyBefore = preaviso)) }

    private fun revisar(id: Long, motivo: Motivo) = runBlocking { GestorAvisos.revisar(app, id, motivo) }

    @Test
    fun `la guia sale la primera vez y despues ya no`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            pantalla.onNodeWithText("Siguiente").performClick()
            pantalla.onNodeWithText("Notificaciones").assertIsDisplayed()
            pantalla.onNodeWithContentDescription("Página 2 de", substring = true).assertExists()
            it.recreate()
            pantalla.onNodeWithText("Notificaciones").assertIsDisplayed()
            it.onActivity { actividad -> actividad.onBackPressedDispatcher.onBackPressed() }
            pantalla.onNodeWithText("Sticky Task").assertIsDisplayed()
            pantalla.onNodeWithText("Saltar").performClick()
            pantalla.onNodeWithText("Gestor de Tareas").assertIsDisplayed()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            pantalla.onNodeWithText("Gestor de Tareas").assertIsDisplayed()
            pantalla.onNodeWithContentDescription("Abrir menú").performClick()
            pantalla.onNodeWithText("Ver guía").performClick()
            pantalla.onNodeWithText("Saltar").assertIsDisplayed()
            it.onActivity { actividad -> actividad.onBackPressedDispatcher.onBackPressed() }
            pantalla.onNodeWithText("Gestor de Tareas").assertIsDisplayed()
        }
    }

    @Test
    fun `atras cierra el menu antes que la aplicacion`() {
        MarcasLocales(app).guiaVista = true
        ActivityScenario.launch(MainActivity::class.java).use {
            pantalla.onNodeWithContentDescription("Abrir menú").performClick()
            pantalla.onNodeWithText("Opciones").assertIsDisplayed()
            it.onActivity { actividad -> actividad.onBackPressedDispatcher.onBackPressed() }
            pantalla.onNodeWithText("Opciones").assertIsNotDisplayed()
            it.onActivity { actividad -> assertFalse(actividad.isFinishing) }
        }
    }

    @Test
    fun `la casilla de hechas es un solo elemento con su papel`() {
        MarcasLocales(app).guiaVista = true
        ActivityScenario.launch(MainActivity::class.java).use {
            val casilla = pantalla.onNode(hasText("Hechas") and isToggleable())
            casilla.assertIsOff()
            assertEquals(Role.Checkbox, casilla.fetchSemanticsNode().config[SemanticsProperties.Role])
            casilla.performClick()
            casilla.assertIsOn()
        }
    }

    @Test
    @Config(sdk = [31])
    fun `sin alarmas exactas se avisa en la pantalla principal`() {
        MarcasLocales(app).guiaVista = true
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        ActivityScenario.launch(MainActivity::class.java).use {
            pantalla.onNodeWithText("Los avisos pueden llegar tarde", substring = true).assertIsDisplayed()
            ShadowAlarmManager.setCanScheduleExactAlarms(true)
            it.moveToState(Lifecycle.State.CREATED).moveToState(Lifecycle.State.RESUMED)
            pantalla.onNodeWithText("Los avisos pueden llegar tarde", substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun `la notificacion fija reaparece al borrarla mientras la tarea este pendiente`() {
        val id = guardar(System.currentTimeMillis() - hora)
        revisar(id, Motivo.ALARMA)
        val aviso = avisos.single()
        assertTrue(aviso.isOngoing)
        assertEquals("tarea", aviso.tag)

        Notificaciones.quitar(app, id.toInt())
        assertTrue(avisos.isEmpty())
        val borrada = Intent(app, NotificationDismissedReceiver::class.java).putExtra(GestorAvisos.EXTRA_TASK_ID, id)
        app.sendBroadcast(borrada)
        esperar { avisos.size == 1 }

        runBlocking { dao.marcar(id, true) }
        revisar(id, Motivo.GUARDADA)
        assertTrue(avisos.isEmpty())
    }

    @Test
    fun `una notificacion ajena con el mismo numero no se toca`() {
        val id = guardar(System.currentTimeMillis() + hora)
        val gestor = app.getSystemService(NotificationManager::class.java)
        val ajena = android.app.Notification.Builder(app, "actualizacion_progreso")
            .setSmallIcon(R.drawable.tarea_pendiente).build()
        gestor.notify(id.toInt(), ajena)
        runBlocking { GestorAvisos.revisarTodas(app, Motivo.APERTURA) }
        assertEquals(1, avisos.size)
        gestor.cancelAll()
    }

    @Test
    fun `al reiniciar o cambiar la hora se rehacen las alarmas`() {
        val id = guardar(System.currentTimeMillis() + 5 * hora, preaviso = hora)
        for (accion in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
            runBlocking { dao.marcar(id, true) }
            revisar(id, Motivo.GUARDADA)
            assertTrue(alarmas.isEmpty())
            runBlocking { dao.marcar(id, false) }
            app.sendBroadcast(Intent(accion).setClass(app, BootReceiver::class.java))
            esperar { alarmas.size == 1 }
        }
    }

    @Test
    fun `con las notificaciones bloqueadas se sabe y se avisa`() {
        assertTrue(Notificaciones.activas(app))
        val gestor = app.getSystemService(NotificationManager::class.java)
        shadowOf(gestor).setNotificationsEnabled(false)
        assertFalse(Notificaciones.activas(app))

        guardar(System.currentTimeMillis() - hora)
        MarcasLocales(app).guiaVista = true
        ActivityScenario.launch(MainActivity::class.java).use {
            pantalla.waitUntil(10_000) {
                pantalla.onAllNodes(hasText("Abrir ajustes")).fetchSemanticsNodes().isNotEmpty()
            }
            pantalla.onNodeWithText("Ahora no").performClick()
            pantalla.onNodeWithText("Avisos desactivados").assertIsDisplayed()
        }
    }

    @Test
    fun `las marcas locales no van a la copia de seguridad`() {
        MarcasLocales(app).guiaVista = true
        val fichero = java.io.File(app.dataDir, "shared_prefs/estado_local.xml")
        app.getSharedPreferences("estado_local", Context.MODE_PRIVATE).edit().commit()
        assertTrue(fichero.isFile)
        for (reglas in listOf(R.xml.backup_rules, R.xml.data_extraction_rules)) {
            val xml = app.resources.getXml(reglas)
            var excluidas = 0
            while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (xml.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && xml.name == "exclude") {
                    val ruta = xml.getAttributeValue(null, "path")
                    if (ruta.startsWith("errores")) continue
                    assertEquals(fichero.name, ruta)
                    excluidas++
                }
            }
            assertTrue(excluidas > 0)
        }
    }
}
