// Sticky Task · Autor: TheWolf1724
@file:Suppress("DEPRECATION") // ScheduledAlarm.operation, de Robolectric.

package com.thewolf1724.stickytask

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import android.os.SystemClock
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.thewolf1724.stickytask.PantallaSimulada.esperar
import com.thewolf1724.stickytask.avisos.AccionesReceiver
import com.thewolf1724.stickytask.avisos.BootReceiver
import com.thewolf1724.stickytask.avisos.GestorAvisos
import com.thewolf1724.stickytask.avisos.Motivo
import com.thewolf1724.stickytask.avisos.POSPONER
import com.thewolf1724.stickytask.avisos.maxNotificaciones
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Pospuesta
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.TaskDatabase
import com.thewolf1724.stickytask.ui.textoPospuesta
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/** «Hecha» y «Posponer» desde la notificación, siempre con confirmación. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-rES-w393dp-h852dp-xhdpi")
class BotonesNotificacionTest {

    @get:Rule(order = 0)
    val base = BaseLimpia()

    @get:Rule(order = 1)
    val pantalla = createEmptyComposeRule()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val dao by lazy { TaskDatabase.dao(app) }
    private val marcas = MarcasLocales(app)
    private val gestor get() = app.getSystemService(NotificationManager::class.java)
    private val hora = 3_600_000L

    @Before
    fun preparar() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        marcas.buscarSolo = false
        marcas.guiaVista = true
        // Estas pruebas son del posponer de una hora; elegir el plazo se prueba en FuncionesTest.
        marcas.cambiar(Funcion.ELEGIR_POSPONER, false)
    }

    private fun aviso(id: Long): Notification? =
        gestor.activeNotifications.find { it.tag == "tarea" && it.id == id.toInt() }?.notification
    private fun botones(id: Long) = aviso(id)?.actions.orEmpty().map { it.title.toString() }
    private fun texto(id: Long) = aviso(id)?.extras?.getCharSequence(Notification.EXTRA_TEXT).toString()
    private fun suena(id: Long) = aviso(id)!!.groupAlertBehavior == Notification.GROUP_ALERT_ALL
    private fun tarea(id: Long) = runBlocking { dao.porId(id) }
    private fun revisar(id: Long, motivo: Motivo) = runBlocking { GestorAvisos.revisar(app, id, motivo) }
    private fun revisarTodas(motivo: Motivo) = runBlocking { GestorAvisos.revisarTodas(app, motivo) }
    private fun alarma(id: Long) = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .filter { shadowOf(it.operation).savedIntent.run { action == null && getLongExtra(GestorAvisos.EXTRA_TASK_ID, 0) == id } }
        .map { it.triggerAtMs }.singleOrNull()

    private fun avisada(titulo: String = "Comprar pan"): Long {
        val id = runBlocking {
            dao.insertar(Task(title = titulo, description = "secreto", dueDate = System.currentTimeMillis() - 2 * hora, notifyBefore = 0))
        }
        revisar(id, Motivo.ALARMA)
        return id
    }

    private fun boton(id: Long, titulo: String): PendingIntent =
        aviso(id)!!.actions.single { it.title == titulo }.actionIntent

    private fun pulsar(id: Long, titulo: String) {
        // Nadie confirma al instante; antes de ESPERA_CONFIRMAR no vale.
        if (titulo == "Confirmar") shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        boton(id, titulo).send()
    }

    private fun posponer(id: Long) {
        pulsar(id, "Posponer")
        esperar { "Confirmar" in botones(id) }
        pulsar(id, "Confirmar")
        esperar { aviso(id) == null && alarma(id) != null }
    }

    /** Lo que tarda en ejecutarse una pulsación que no debe hacer nada. */
    private fun dejarPasar() = repeat(10) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(30)
    }

    @Test
    fun `hecha pide confirmacion en silencio y despues marca la tarea y quita el aviso`() {
        val id = avisada()
        assertEquals(listOf("Hecha", "Posponer"), botones(id))
        assertTrue(suena(id))
        pulsar(id, "Hecha")
        esperar { botones(id) == listOf("Confirmar", "Cancelar") }
        assertEquals("¿Marcar como hecha?", texto(id))
        // Puede asomar como aviso emergente, pero no vuelve a sonar.
        assertTrue(aviso(id)!!.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        assertFalse(tarea(id)!!.done)
        pulsar(id, "Confirmar")
        esperar { aviso(id) == null }
        assertTrue(tarea(id)!!.done)
        assertNull(alarma(id))
    }

    @Test
    fun `los botones no exigen autenticacion y con el movil bloqueado no hacen nada`() {
        val id = avisada()
        assertTrue(aviso(id)!!.actions.none { it.isAuthenticationRequired })
        val bloqueo = shadowOf(app.getSystemService(KeyguardManager::class.java))
        bloqueo.setIsDeviceLocked(true)
        pulsar(id, "Hecha")
        dejarPasar()
        assertEquals(listOf("Hecha", "Posponer"), botones(id))
        bloqueo.setIsDeviceLocked(false)
        pulsar(id, "Hecha")
        esperar { "Confirmar" in botones(id) }
    }

    @Test
    fun `pedir confirmacion no cambia la hora de la notificacion`() {
        val id = avisada()
        val hora = aviso(id)!!.`when`
        pulsar(id, "Hecha")
        esperar { "Confirmar" in botones(id) }
        assertEquals(hora, aviso(id)!!.`when`)
    }

    @Test
    fun `un doble toque rapido no confirma`() {
        val id = avisada()
        pulsar(id, "Hecha")
        esperar { "Confirmar" in botones(id) }
        boton(id, "Confirmar").send()
        dejarPasar()
        assertFalse(tarea(id)!!.done)
        assertEquals(listOf("Confirmar", "Cancelar"), botones(id))
        pulsar(id, "Confirmar")
        esperar { aviso(id) == null }
        assertTrue(tarea(id)!!.done)
    }

    @Test
    fun `cancelar o no contestar en diez segundos repone los botones sin hacer nada`() {
        val id = avisada()
        pulsar(id, "Hecha")
        esperar { "Cancelar" in botones(id) }
        pulsar(id, "Cancelar")
        esperar { "Hecha" in botones(id) }

        pulsar(id, "Posponer")
        esperar { "Confirmar" in botones(id) }
        assertEquals("¿Posponer el aviso 1 hora?", texto(id))
        // Queda programado en Android, así que llega aunque el proceso haya muerto.
        assertTrue(
            shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
                .any { shadowOf(it.operation).savedIntent.action == AccionesReceiver.CADUCAR },
        )
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11))
        esperar { "Hecha" in botones(id) }
        assertFalse(tarea(id)!!.done)
        assertTrue(marcas.pospuestas().isEmpty())
    }

    @Test
    @Config(sdk = [31])
    fun `sin alarmas exactas una confirmacion caducada tampoco hace nada`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val id = avisada()
        pulsar(id, "Hecha")
        esperar { "Confirmar" in botones(id) }
        val confirmar = boton(id, "Confirmar")
        SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + 10_001)
        confirmar.send()
        esperar { "Hecha" in botones(id) }
        assertFalse(tarea(id)!!.done)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    @Test
    fun `una confirmacion de una notificacion ya sustituida no vale`() {
        val id = avisada()
        pulsar(id, "Hecha")
        esperar { "Confirmar" in botones(id) }
        val vieja = boton(id, "Confirmar")
        revisarTodas(Motivo.APERTURA)
        assertEquals(listOf("Hecha", "Posponer"), botones(id))
        vieja.send()
        dejarPasar()
        assertFalse(tarea(id)!!.done)
        assertNotNull(aviso(id))
    }

    @Test
    fun `los botones de una tarea que ya no existe no hacen nada`() {
        val id = avisada()
        val otra = avisada("Otra")
        val pedir = boton(id, "Posponer")
        runBlocking { dao.borrar(id) }
        pedir.send()
        esperar { aviso(id) == null }
        assertTrue(marcas.pospuestas().isEmpty())
        assertEquals(listOf("Hecha", "Posponer"), botones(otra))
    }

    @Test
    fun `posponer calla una hora pase lo que pase y vuelve sonando`() {
        val id = avisada()
        val antes = System.currentTimeMillis()
        val vence = tarea(id)!!.dueDate
        posponer(id)
        val hasta = marcas.pospuestas().getValue(id).hasta
        assertTrue(hasta - antes in POSPONER..POSPONER + 60_000)
        assertEquals(vence, tarea(id)!!.dueDate)

        for (motivo in listOf(Motivo.APERTURA, Motivo.DESCARTADA, Motivo.REINICIO)) {
            revisar(id, motivo)
            revisarTodas(motivo)
            assertNull(aviso(id))
            assertEquals(hasta, alarma(id))
        }
        app.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED).setClass(app, BootReceiver::class.java))
        dejarPasar()
        assertNull(aviso(id))

        // Pasa la hora. Aunque lo traiga abrir la aplicación, suena; la siguiente vez, ya no.
        marcas.cambiarPospuestas(mapOf(id to Pospuesta(System.currentTimeMillis() - 1)))
        revisarTodas(Motivo.APERTURA)
        assertTrue(suena(id))
        assertEquals(listOf("Hecha", "Posponer"), botones(id))
        revisarTodas(Motivo.APERTURA)
        assertFalse(suena(id))
        posponer(id)
    }

    @Test
    fun `si se atrasa el reloj no se espera mas de una hora`() {
        val id = avisada()
        marcas.cambiarPospuestas(mapOf(id to Pospuesta(System.currentTimeMillis() + 30 * hora)))
        revisarTodas(Motivo.REINICIO)
        assertTrue(alarma(id)!! <= System.currentTimeMillis() + POSPONER)
    }

    @Test
    fun `editar, terminar o borrar anula lo pospuesto`() {
        val cambios = listOf<suspend (Long) -> Unit>(
            { dao.actualizar(dao.porId(it)!!.copy(title = "Otro título")) },
            { dao.marcar(it, true) },
            { dao.borrar(it) },
        )
        for (cambiar in cambios) {
            val id = avisada()
            posponer(id)
            runBlocking { cambiar(id) }
            revisar(id, Motivo.GUARDADA)
            assertTrue(marcas.pospuestas().isEmpty())
            assertNull(alarma(id))
        }
    }

    @Test
    fun `una pospuesta deja su sitio y no cuenta en el resumen, que no lleva botones`() {
        val ids = (0..maxNotificaciones()).map { avisada("T$it") }
        val resumen = { gestor.activeNotifications.find { it.tag == "resumen" }?.notification }
        assertTrue(resumen()!!.actions.isNullOrEmpty())
        posponer(ids.last())
        esperar { resumen() == null }
        assertNull(resumen())
        assertEquals(ids.dropLast(1).toSet(), ids.filter { aviso(it) != null }.toSet())
    }

    @Test
    fun `los botones son inmutables, distintos por tarea y accion, y no van en la version publica`() {
        val ids = listOf(avisada("A"), avisada("B"))
        val intents = ids.flatMap { id -> aviso(id)!!.actions.map { it.actionIntent } }
        assertEquals(4, intents.toSet().size)
        assertTrue(intents.all { it.isImmutable })
        val receptor = app.packageManager.getReceiverInfo(ComponentName(app, AccionesReceiver::class.java), 0)
        assertFalse(receptor.exported)
        // No sale en la pantalla de bloqueo.
        assertEquals(Notification.VISIBILITY_SECRET, aviso(ids[0])!!.visibility)
        assertNull(aviso(ids[0])!!.publicVersion)
    }

    @Test
    fun `la tarjeta dice hasta cuando esta pospuesta`() {
        val id = avisada()
        ActivityScenario.launch(MainActivity::class.java).use {
            fun hay(texto: String) = pantalla.onAllNodes(hasText(texto)).fetchSemanticsNodes().isNotEmpty()
            pantalla.waitUntil(10_000) { hay("Aviso enviado") }
            val hasta = System.currentTimeMillis() + POSPONER - 1_000
            marcas.cambiarPospuestas(mapOf(id to Pospuesta(hasta)))
            pantalla.waitUntil(10_000) { hay(textoPospuesta(hasta)) }
            assertTrue(textoPospuesta(hasta).matches(Regex("Pospuesta hasta \\d\\d:\\d\\d")))
        }
    }
}
