// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import com.thewolf1724.stickytask.datos.Funcion
import android.app.AlarmManager
import android.app.Application
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.DialogInterface
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.TaskDatabase
import java.util.Calendar
import java.util.GregorianCalendar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast

/**
 * Recorrido completo con la pantalla: crear, editar, marcar y eliminar. El ancho es de 320 dp porque con más,
 * en Robolectric, un AlertDialog con un campo de texto no llega nunca al reposo.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-rES-w320dp-h852dp-xhdpi")
class CrearTareaTest {

    @get:Rule(order = 0)
    val base = BaseLimpia()

    @get:Rule(order = 1)
    val pantalla = createEmptyComposeRule()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val dao by lazy { TaskDatabase.dao(app) }
    private val alarmas get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms

    private fun hay(texto: String) = pantalla.onAllNodes(hasText(texto)).fetchSemanticsNodes().isNotEmpty()
    private fun pulsar(texto: String) = pantalla.onNodeWithText(texto).performClick()
    private fun esperar(condicion: () -> Boolean) = pantalla.waitUntil(10_000) {
        // Los mensajes y el cierre del formulario llegan por el hilo principal.
        shadowOf(Looper.getMainLooper()).idle()
        condicion()
    }

    private fun preparar() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        MarcasLocales(app).buscarSolo = false
        MarcasLocales(app).guiaVista = true
    }

    private fun guardada(vence: Long, hecha: Boolean = false) = runBlocking {
        dao.insertar(Task(title = "Comprar pan", description = null, dueDate = vence, notifyBefore = 0, done = hecha))
    }

    @Test
    fun `si la base de datos falla no se cierra ni se pierde lo escrito`() {
        preparar()
        ActivityScenario.launch(MainActivity::class.java).use {
            pantalla.onNodeWithContentDescription("Añadir tarea").performClick()
            pantalla.onNode(hasSetTextAction() and hasText("Título")).performTextInput("Comprar pan")
            base.romper()
            pulsar("Guardar")
            esperar { ShadowToast.getTextOfLatestToast() == "No se ha podido guardar la tarea" }
            pantalla.onNodeWithText("Nueva Tarea").assertIsDisplayed()
            assertTrue(hay("Comprar pan"))
            // Volver a la aplicación revisa los avisos, que también fallan.
            it.moveToState(Lifecycle.State.CREATED).moveToState(Lifecycle.State.RESUMED)
            esperar { ShadowToast.getTextOfLatestToast() == "No se han podido revisar los avisos" }
            assertTrue(hay("Comprar pan"))
        }
    }

    @Test
    fun `una tarea repetida no cierra el formulario`() {
        preparar()
        val id = guardada(System.currentTimeMillis() + 86_400_000L)
        runBlocking { dao.insertar(dao.porId(id)!!.copy(id = 0, title = "Otra")) }
        ActivityScenario.launch(MainActivity::class.java).use {
            esperar { hay("Otra") }
            pantalla.onAllNodesWithText("Editar")[1].performScrollTo().performClick()
            pantalla.onNode(hasSetTextAction() and hasText("Otra")).performTextReplacement("Comprar pan")
            pulsar("Actualizar")
            esperar { ShadowToast.getTextOfLatestToast() == "Ya existe una tarea idéntica" }
            pantalla.onNodeWithText("Editar Tarea").assertIsDisplayed()
        }
    }

    @Test
    fun `los selectores abren con la fecha de la tarea, sobreviven al giro y cancelar la hora no la pierde`() {
        preparar()
        val fecha = { dia: Int -> GregorianCalendar(2030, Calendar.MAY, dia, 17, 45).timeInMillis }
        val id = guardada(fecha(10))
        ActivityScenario.launch(MainActivity::class.java).use {
            esperar { hay("Editar") }
            pulsar("Editar")
            pantalla.onNodeWithText("Seleccionar fecha").performScrollTo().performClick()
            pantalla.waitForIdle()
            val primero = ShadowDialog.getLatestDialog() as DatePickerDialog
            assertEquals(listOf(2030, Calendar.MAY, 10), primero.datePicker.run { listOf(year, month, dayOfMonth) })

            primero.datePicker.updateDate(2030, Calendar.MAY, 20)
            it.recreate()
            pantalla.waitForIdle()
            val girado = ShadowDialog.getLatestDialog() as DatePickerDialog
            assertNotSame(primero, girado)
            assertFalse(primero.isShowing)
            assertTrue(girado.isShowing)
            assertEquals(20, girado.datePicker.dayOfMonth)
            girado.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            pantalla.waitForIdle()

            val hora = ShadowDialog.getLatestDialog() as TimePickerDialog
            assertEquals(17 to 45, hora.onSaveInstanceState().run { getInt("hour") to getInt("minute") })
            it.recreate()
            pantalla.waitForIdle()
            val horaGirada = ShadowDialog.getLatestDialog() as TimePickerDialog
            assertTrue(horaGirada.isShowing)
            horaGirada.cancel()
            pantalla.waitForIdle()
            assertTrue(hay("20/05/2030 17:45"))
            pulsar("Actualizar")
            esperar { runBlocking { dao.porId(id) }?.dueDate == fecha(20) }
        }
    }

    @Test
    fun `el formulario no deja pasar de los limites`() {
        preparar()
        ActivityScenario.launch(MainActivity::class.java).use {
            pantalla.onNodeWithContentDescription("Añadir tarea").performClick()
            val titulo = pantalla.onNode(hasSetTextAction() and hasText("Título"))
            titulo.performTextInput("a".repeat(501))
            esperar { ShadowToast.getTextOfLatestToast() == "El título admite 500 caracteres" }
            titulo.performTextInput("a".repeat(500))
            assertTrue(hay("a".repeat(500)))
        }
    }

    @Test
    fun `una tarea hecha lo dice en lugar de atrasada`() {
        preparar()
        guardada(System.currentTimeMillis() - 3_600_000L, hecha = true)
        ActivityScenario.launch(MainActivity::class.java).use {
            pantalla.onNode(isToggleable() and hasText("Hechas")).performClick()
            esperar { hay("Comprar pan") }
            pantalla.onNodeWithText("Hecha").assertIsDisplayed()
            assertFalse(hay("Aviso enviado"))
            assertTrue(pantalla.onAllNodes(hasText("Atrasada", substring = true)).fetchSemanticsNodes().isEmpty())
        }
    }

    @Test
    fun `una tarea se crea, se edita, se marca y se elimina con su alarma al dia`() {
        preparar()
        // Con la papelera encendida no hay pregunta: eso se prueba aparte.
        MarcasLocales(ApplicationProvider.getApplicationContext()).cambiar(Funcion.PAPELERA, false)
        // El «Deshacer» del mensaje se confundiría con el de la tarjeta.
        MarcasLocales(ApplicationProvider.getApplicationContext()).cambiar(Funcion.DESHACER, false)
        ActivityScenario.launch(MainActivity::class.java).use {
            pantalla.onNodeWithContentDescription("Añadir tarea").performClick()
            pulsar("Guardar")
            pantalla.onNodeWithText("Nueva Tarea").assertIsDisplayed()
            pantalla.onNode(hasSetTextAction() and hasText("Título")).performTextInput("Comprar pan")
            pulsar("Guardar")
            esperar { hay("Comprar pan") && !hay("Nueva Tarea") && alarmas.isNotEmpty() }
            val creada = runBlocking { dao.todas() }.single()
            assertEquals(creada.dueDate, alarmas.single().triggerAtMs)

            pulsar("Editar")
            pantalla.onNode(hasSetTextAction() and hasText("Horas")).performScrollTo().performTextReplacement("2")
            it.recreate()
            pantalla.onNodeWithText("Editar Tarea").assertIsDisplayed()
            pulsar("Actualizar")
            esperar { alarmas.singleOrNull()?.triggerAtMs == creada.dueDate - 2 * 3_600_000L }

            pulsar("Hecha")
            esperar { alarmas.isEmpty() && !hay("Comprar pan") }

            pantalla.onNode(isToggleable() and hasText("Hechas")).performClick()
            esperar { hay("Comprar pan") }
            pulsar("Deshacer")
            esperar { alarmas.size == 1 }

            pulsar("Eliminar")
            pulsar("Cancelar")
            assertTrue(hay("Comprar pan"))
            pulsar("Eliminar")
            pulsar("Sí, eliminar")
            esperar { alarmas.isEmpty() && !hay("Comprar pan") }
            assertTrue(runBlocking { dao.todas() }.isEmpty())
        }
    }
}
